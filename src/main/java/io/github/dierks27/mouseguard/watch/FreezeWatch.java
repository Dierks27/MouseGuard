package io.github.dierks27.mouseguard.watch;

import com.sun.management.OperatingSystemMXBean;
import io.github.dierks27.mouseguard.MouseGuard;
import io.github.dierks27.mouseguard.MouseGuardConfig;
import java.io.IOException;
import java.lang.management.GarbageCollectorMXBean;
import java.lang.management.ManagementFactory;
import java.lang.management.ThreadMXBean;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;

/**
 * A small thread of its own that looks four times a second whether pictures still arrive, and whether Windows still holds
 * the window for alive. What it finds goes into {@code logs/freeze-watch.txt}. The file holds no names, chat, addresses,
 * file paths or window titles.
 * <p>
 * It also sends the once-a-second empty message of {@code stayResponsive}, from this thread, so the game does no extra work.
 */
public final class FreezeWatch implements Runnable {
	private static final int MAX_FILE_BYTES = 1_000_000;
	private static final long LOOK_EVERY_MS = 250;
	private static final long SECOND_MS = 1000;
	private static final long LATE_MS = 1000;
	private static final int MAX_STACKS = 10;
	private static final int STACK_FRAMES = 40;
	/** After its first ten seconds a long freeze gets a line only this often. */
	private static final long SLOW_LINE_MS = 30_000;
	/** From this many freezes in one session on, only the one-line summaries are written. */
	private static final int MAX_FULL_REPORTS = 40;
	private static final long QUIET_REPORT_MS = 5 * 60_000;
	private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss", Locale.ROOT);

	private static boolean started;

	private final boolean write;
	private final boolean nudging;
	private final boolean ghostingOff;
	private final WindowsDesktop windows;
	private final BoundedLog log;
	private final FreezeDetector detector = new FreezeDetector();

	private final ThreadMXBean threads = ManagementFactory.getThreadMXBean();
	private final List<GarbageCollectorMXBean> collectors = ManagementFactory.getGarbageCollectorMXBeans();

	private boolean headerWritten;
	private boolean handleAsked;
	private boolean writeFailed;
	private long nudges;
	private int freezes;

	// The freeze being watched.
	private Counters before;
	private long ticksAtStart;
	private long framesAtStart;
	private long ticksSoFar;
	private long framesSoFar;
	private long nextLineMs;
	private int stacks;
	private String lastStack = "";
	private long notRespondingMs;
	private boolean sawGhost;

	// Counters of the last two quiet seconds, so a freeze is compared with the time just before it.
	private Counters secondAgo;
	private Counters twoSecondsAgo;

	// The quiet report.
	private Counters atQuietStart;
	private long longestGapMs;
	private long longestTickGapMs;
	private long lastTicks;
	private long lastTickChangeMs;
	private long looks;
	private long focusedLooks;

	private record Counters(long atMs, long pictures, long gcCount, long gcMs, long swapFailures, long cpuMs) {
	}

	private FreezeWatch(MouseGuardConfig config, WindowsDesktop windows, boolean ghostingOff, Path file) {
		this.write = config.freezeWatch();
		this.nudging = config.stayResponsive() && windows != null;
		this.ghostingOff = ghostingOff;
		this.windows = windows;
		this.log = new BoundedLog(file, MAX_FILE_BYTES);
	}

	/** Called once at start-up. */
	public static synchronized void start(MouseGuardConfig config) {
		if (started || !config.enabled()) {
			return;
		}
		started = true;
		WindowsDesktop windows = WindowsDesktop.open();
		boolean ghostingOff = false;
		if (windows != null && config.noGhostWindow()) {
			try {
				ghostingOff = windows.disableGhosting();
			} catch (Throwable t) {
				MouseGuard.LOGGER.warn("Could not switch off Windows' ghost windows: {}", t.toString());
			}
			MouseGuard.LOGGER.info("Windows' ghost windows for this game: {}", ghostingOff ? "switched off" : "could not be switched off");
		}
		if (!config.freezeWatch() && !(config.stayResponsive() && windows != null)) {
			return;
		}
		Path file = FabricLoader.getInstance().getGameDir().resolve("logs").resolve("freeze-watch.txt");
		Thread thread = new Thread(new FreezeWatch(config, windows, ghostingOff, file), "Mouse Guard freeze watch");
		thread.setDaemon(true);
		// When the PC is busy this thread should still get its few microseconds, or it can't tell what was busy.
		thread.setPriority(Thread.NORM_PRIORITY + 1);
		thread.start();
	}

	// ---------------------------------------------------------------- the loop

	@Override
	public void run() {
		long last = GamePulse.nowMs();
		long nextSecond = last;
		while (true) {
			try {
				Thread.sleep(LOOK_EVERY_MS);
			} catch (InterruptedException e) {
				return;
			}
			long now = GamePulse.nowMs();
			long late = now - last - LOOK_EVERY_MS;
			last = now;
			boolean newSecond = now >= nextSecond;
			if (newSecond) {
				nextSecond = now + SECOND_MS;
			}
			try {
				look(now, late, newSecond);
			} catch (Throwable t) {
				// Never let the watcher trouble the game.
				MouseGuard.LOGGER.warn("The freeze watch stopped because of an error", t);
				return;
			}
		}
	}

	private void look(long now, long late, boolean newSecond) {
		if (windows != null && !handleAsked && GamePulse.windowHandle > 0) {
			handleAsked = true;
			windows.setWindow(GamePulse.windowHandle);
		}
		if (newSecond && nudging && isFetchingEvents(now) && windows.nudge()) {
			nudges++;
		}
		if (!write) {
			return;
		}

		GamePulse.Snapshot state = GamePulse.snapshot;
		boolean watching = state.inWorld() && !state.loading() && !state.minimised() && stillInWorld()
				&& !(windows != null && Boolean.TRUE.equals(windows.isMinimised()));
		if (!headerWritten && watching) {
			headerWritten = true;
			writeHeader();
		}
		boolean notResponding = watching && windows != null && Boolean.TRUE.equals(windows.isNotResponding());

		if (watching && late >= LATE_MS) {
			write(stamp() + "  The watcher itself was stopped for " + Words.seconds(late)
					+ ": the whole game stood still, not only its picture (memory clean-up, a PC short of memory, or the PC slept).\n"
					+ memoryLine());
		}

		if (newSecond && !detector.isActive()) {
			twoSecondsAgo = secondAgo;
			secondAgo = count(now);
		}
		FreezeDetector.Change change = detector.update(
				new FreezeDetector.Sample(now, GamePulse.lastPictureMs, watching, notResponding));
		switch (change) {
			case STARTED -> freezeStarted(now, state);
			case GOING_ON -> freezeGoesOn(now, late, notResponding);
			case ENDED, GAVE_UP -> freezeEnded(now, change);
			case NOTHING -> {
			}
		}
		if (detector.isActive() && !detector.isCalmingDown()) {
			// Not counted any further once the picture is back: the game then catches up on missed ticks.
			ticksSoFar = GamePulse.ticks - ticksAtStart;
			framesSoFar = GamePulse.frames - framesAtStart;
		}
		if (watching && !detector.isActive()) {
			quietLook(now, state);
		} else if (!watching) {
			atQuietStart = null;
		}
	}

	/** So that no messages pile up while the game really stands still. */
	private static boolean isFetchingEvents(long now) {
		return now - GamePulse.lastEventPollMs < 2 * SECOND_MS;
	}

	private static boolean stillInWorld() {
		// Only looks at two fields; the snapshot may be old if the render thread is stuck while leaving a world.
		Minecraft minecraft = Minecraft.getInstance();
		return minecraft != null && minecraft.isRunning() && minecraft.level != null;
	}

	// ---------------------------------------------------------------- one freeze

	private void freezeStarted(long now, GamePulse.Snapshot state) {
		freezes++;
		before = twoSecondsAgo != null ? twoSecondsAgo : secondAgo != null ? secondAgo : count(now);
		ticksAtStart = detector.sawNoPicture() ? GamePulse.ticksAtLastPicture : GamePulse.ticks;
		framesAtStart = detector.sawNoPicture() ? GamePulse.framesAtLastPicture : GamePulse.frames;
		stacks = 0;
		lastStack = "";
		sawGhost = false;
		notRespondingMs = 0;
		nextLineMs = now + SECOND_MS;
		if (freezes == MAX_FULL_REPORTS + 1) {
			write("(" + MAX_FULL_REPORTS + " freezes described; from here on only one line each until the game restarts)\n");
		}
		if (freezes > MAX_FULL_REPORTS) {
			return;
		}
		StringBuilder out = new StringBuilder();
		out.append("\n=== ").append(stamp()).append("  FREEZE ").append(freezes).append(" begins: ")
				.append(detector.sawNoPicture() ? "no new picture for " + Words.seconds(now - detector.startMs()) : "")
				.append(detector.sawNoPicture() && detector.sawNotResponding() ? ", and " : "")
				.append(detector.sawNotResponding() ? "Windows calls the window \"not responding\"" : "")
				.append(" ===\n");
		out.append("  game says:    ").append(state.gameFocused() ? "focus" : "no focus")
				.append(state.gameThinksMinimised() ? ", minimised" : "").append("; window: ")
				.append(WindowFacts.describeFlags(state.windowFlags())).append("; screen: ").append(state.screen()).append('\n');
		out.append("  Windows says: ").append(windowsLine()).append('\n');
		out.append("  frame limit:  ").append(state.frameLimit()).append(" (").append(state.limitReason()).append(")")
				.append("; picture surface ").append(state.surfaceInvalid() ? "INVALID" : "fine").append('\n');
		out.append("  controllers:  ").append(GamePulse.controllers).append(" connected\n");
		out.append("  before it:    ").append(joinOrNone(GamePulse.EVENTS.describe(now))).append('\n');
		out.append(memoryLine());
		write(out.toString() + progress(now));
	}

	private void freezeGoesOn(long now, long late, boolean notResponding) {
		if (notResponding) {
			notRespondingMs += LOOK_EVERY_MS + late;
			// What a click would do as well: give the game's next look for events something to fetch.
			if (nudging && isFetchingEvents(now) && windows.nudge()) {
				nudges++;
			}
		}
		if (now < nextLineMs || detector.isCalmingDown()) {
			return;
		}
		boolean slow = now - detector.startMs() > MAX_STACKS * SECOND_MS;
		nextLineMs = now + (slow ? SLOW_LINE_MS : SECOND_MS);
		if (freezes <= MAX_FULL_REPORTS) {
			write(progress(now));
		}
	}

	/** One line about now, and what the render thread is doing if that is something new. */
	private String progress(long now) {
		StringBuilder out = new StringBuilder("  +").append(Words.seconds(now - detector.startMs())).append(": ");
		out.append(GamePulse.ticks - ticksAtStart).append(" ticks and ")
				.append(GamePulse.frames - framesAtStart).append(" frames since; last picture ")
				.append(Words.seconds(now - GamePulse.lastPictureMs)).append(" ago; now ")
				.append(GamePulse.step.words).append(" for ").append(Words.seconds(now - GamePulse.stepSinceMs));
		if (windows != null) {
			Boolean ghost = windows.isCoveredByGhost();
			sawGhost |= Boolean.TRUE.equals(ghost);
			out.append("; not responding: ").append(Words.yesNo(windows.isNotResponding()))
					.append(", ghost window over it: ").append(Words.yesNo(ghost));
		}
		out.append('\n');

		Thread thread = GamePulse.renderThread;
		if (thread != null && stacks < MAX_STACKS) {
			stacks++;
			String stack = StackText.of(threads.getThreadInfo(thread.threadId(), STACK_FRAMES + 1), STACK_FRAMES);
			out.append(stack.equals(lastStack) ? "    (stack as before)\n" : stack);
			lastStack = stack;
		}
		return out.toString();
	}

	private void freezeEnded(long now, FreezeDetector.Change change) {
		Counters end = count(now);
		long duration = detector.durationMs(now);
		StringBuilder out = new StringBuilder();
		out.append("=== ").append(stamp()).append("  FREEZE ").append(freezes)
				.append(change == FreezeDetector.Change.ENDED ? " over" : " no longer watched (left the world, loading or minimised)")
				.append(": ").append(Words.seconds(duration)).append(", ")
				.append(verdict(detector.sawNoPicture(), detector.sawNotResponding(), ticksSoFar, duration))
				.append(" ===\n");
		out.append("  meanwhile: ").append(ticksSoFar).append(" ticks, ").append(framesSoFar).append(" frames")
				.append("; memory clean-ups ").append(end.gcCount - before.gcCount).append(" taking ").append(end.gcMs - before.gcMs).append(" ms")
				.append("; render thread computed for ").append(Words.seconds(end.cpuMs - before.cpuMs)).append('\n');
		out.append("  longest: wait for the graphics card ").append(GamePulse.longestSubmitMs).append(" ms, showing a picture ")
				.append(GamePulse.longestSwapMs).append(" ms; pictures refused: ").append(end.swapFailures - before.swapFailures)
				.append(end.swapFailures > before.swapFailures ? " (" + GamePulse.lastSwapError + ")" : "").append('\n');
		if (windows != null) {
			out.append("  not responding for about ").append(Words.seconds(notRespondingMs)).append("; ghost window seen: ")
					.append(sawGhost ? "yes" : "no").append("; empty messages sent this session: ").append(nudges).append('\n');
		}
		out.append("  last events: ").append(joinOrNone(GamePulse.EVENTS.describe(now))).append('\n');
		out.append(memoryLine()).append('\n');
		if (freezes <= MAX_FULL_REPORTS) {
			write(out.toString());
		} else {
			write(out.substring(0, out.indexOf("\n") + 1));
		}
		MouseGuard.LOGGER.info("The picture stood still for {}. Details are in logs/freeze-watch.txt", Words.seconds(duration));
		GamePulse.resetLongest();
		atQuietStart = null;
	}

	/** One sentence a person can use. */
	static String verdict(boolean noPicture, boolean notResponding, long ticks, long durationMs) {
		boolean gameRan = ticks >= Math.max(2, durationMs / 1000 * 10);
		if (!noPicture) {
			return notResponding ? "the game kept drawing, but Windows held the window for dead" : "unclear";
		}
		return gameRan
				? "the game ran on, but no new picture was shown"
				: "the whole game stood still" + (notResponding ? " (so Windows held it for dead too)" : "");
	}

	// ---------------------------------------------------------------- when all is well

	/** Every five minutes one line, so a freeze nobody could measure shows as "the game thought all was well". */
	private void quietLook(long now, GamePulse.Snapshot state) {
		if (atQuietStart == null) {
			atQuietStart = count(now);
			longestGapMs = 0;
			longestTickGapMs = 0;
			lastTicks = GamePulse.ticks;
			lastTickChangeMs = now;
			looks = 0;
			focusedLooks = 0;
			GamePulse.resetLongest();
			return;
		}
		looks++;
		if (state.gameFocused()) {
			focusedLooks++;
		}
		longestGapMs = Math.max(longestGapMs, now - GamePulse.lastPictureMs);
		if (GamePulse.ticks != lastTicks) {
			lastTicks = GamePulse.ticks;
			lastTickChangeMs = now;
		}
		longestTickGapMs = Math.max(longestTickGapMs, now - lastTickChangeMs);
		if (now - atQuietStart.atMs < QUIET_REPORT_MS) {
			return;
		}
		Counters end = count(now);
		long ms = end.atMs - atQuietStart.atMs;
		write(stamp() + "  all well for " + (ms / 60_000) + " min: "
				+ (end.pictures - atQuietStart.pictures) * 1000 / ms + " pictures/s, longest gap about " + longestGapMs
				+ " ms, longest pause between ticks about " + longestTickGapMs + " ms, graphics card wait up to " + GamePulse.longestSubmitMs
				+ " ms, swap up to " + GamePulse.longestSwapMs + " ms, refused " + (end.swapFailures - atQuietStart.swapFailures)
				+ ", focus " + focusedLooks * 100 / Math.max(1, looks) + " %, limit " + state.frameLimit() + " (" + state.limitReason()
				+ "), controllers " + GamePulse.controllers + ", clean-ups " + (end.gcMs - atQuietStart.gcMs) + " ms\n");
		atQuietStart = null;
	}

	// ---------------------------------------------------------------- pieces

	private Counters count(long now) {
		long gcCount = 0;
		long gcMs = 0;
		for (GarbageCollectorMXBean gc : collectors) {
			gcCount += Math.max(0, gc.getCollectionCount());
			gcMs += Math.max(0, gc.getCollectionTime());
		}
		Thread thread = GamePulse.renderThread;
		long cpu = -1;
		if (thread != null && threads.isThreadCpuTimeSupported()) {
			cpu = threads.getThreadCpuTime(thread.threadId()) / 1_000_000L;
		}
		return new Counters(now, GamePulse.pictures, gcCount, gcMs, GamePulse.swapFailures, cpu);
	}

	private String windowsLine() {
		if (windows == null) {
			return "(not Windows)";
		}
		return "in front: " + Words.yesNo(windows.isInFront()) + ", visible: " + Words.yesNo(windows.isVisible())
				+ ", minimised: " + Words.yesNo(windows.isMinimised()) + ", not responding: " + Words.yesNo(windows.isNotResponding());
	}

	private static String memoryLine() {
		Runtime runtime = Runtime.getRuntime();
		String line = "  memory:       game uses " + Words.megabytes(runtime.totalMemory() - runtime.freeMemory()) + " of at most "
				+ Words.megabytes(runtime.maxMemory());
		if (ManagementFactory.getOperatingSystemMXBean() instanceof OperatingSystemMXBean os) {
			line += "; PC has " + Words.megabytes(os.getFreeMemorySize()) + " of " + Words.megabytes(os.getTotalMemorySize())
					+ " free; PC busy " + percent(os.getCpuLoad()) + ", this game " + percent(os.getProcessCpuLoad());
		}
		return line + "\n";
	}

	private static String percent(double load) {
		return load < 0 || Double.isNaN(load) ? "?" : Math.round(load * 100) + " %";
	}

	private static String joinOrNone(List<String> list) {
		return list.isEmpty() ? "nothing" : String.join("; ", list);
	}

	private void writeHeader() {
		String mods = FabricLoader.getInstance().getAllMods().stream()
				.filter(mod -> mod.getContainingMod().isEmpty())
				.map(mod -> mod.getMetadata().getId() + " " + mod.getMetadata().getVersion().getFriendlyString())
				.sorted()
				.collect(Collectors.joining(", "));
		write("\n######## " + stamp() + "  game started, freeze watch on ########\n"
				+ "  system:   " + System.getProperty("os.name") + " " + System.getProperty("os.version")
				+ ", Java " + System.getProperty("java.version") + ", " + Runtime.getRuntime().availableProcessors() + " processors\n"
				+ "  graphics: " + GamePulse.graphics + "\n"
				+ "  switches: " + MouseGuard.config().switches() + "\n"
				+ "  Windows functions: " + (windows == null ? "none (not Windows)"
						: "ghost windows " + (ghostingOff ? "off" : "left on") + ", empty message every second " + (nudging ? "on" : "off"))
				+ "\n  mods:     " + mods + "\n" + memoryLine());
	}

	private static String stamp() {
		return LocalDateTime.now().format(TIME);
	}

	private void write(String text) {
		try {
			log.append(text);
		} catch (IOException e) {
			if (!writeFailed) {
				writeFailed = true;
				MouseGuard.LOGGER.warn("Could not write the freeze watch file: {}", e.toString());
			}
		}
	}
}
