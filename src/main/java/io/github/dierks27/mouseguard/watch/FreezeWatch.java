package io.github.dierks27.mouseguard.watch;

import io.github.dierks27.mouseguard.MouseGuard;
import io.github.dierks27.mouseguard.MouseGuardConfig;
import java.lang.management.GarbageCollectorMXBean;
import java.lang.management.ManagementFactory;
import java.lang.management.ThreadMXBean;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;

/**
 * A small thread of its own that looks four times a second whether pictures still arrive, and whether Windows still holds
 * the window for alive. What it finds goes into {@code logs/freeze-watch.txt}. The file holds no names, addresses,
 * file paths or window titles, and of the chat only that somebody wrote "freeze" or "back" ({@link ChatFlags}).
 * <p>
 * It also sends the empty messages of {@code stayResponsive}, so the game does no extra work. It never touches a file
 * itself ({@link ReportWriter} does), so a slow disk stops neither the messages nor the watch.
 * <p>
 * The two signs are kept apart, each with its own entries: <em>FREEZE</em> means no new picture came, <em>NOT
 * RESPONDING</em> means the game went on drawing but Windows held its window for dead.
 */
public final class FreezeWatch implements Runnable {
	private static final int MAX_FILE_BYTES = 1_000_000;
	private static final long LOOK_EVERY_MS = 250;
	private static final long SECOND_MS = 1000;
	private static final long LATE_MS = 1000;
	private static final int STACK_FRAMES = 40;
	/** After its first ten seconds a long freeze gets a line only this often. */
	private static final long FAST_LINES_MS = 10 * SECOND_MS;
	private static final long SLOW_LINE_MS = 30_000;
	private static final int MAX_STACKS = 30;
	/** So many freezes get a full report, whatever their length; after that only long ones do, again so many. */
	private static final int MAX_FULL_REPORTS = 40;
	private static final long LONG_FREEZE_MS = 5 * SECOND_MS;
	/** "Not responding" can flicker every few seconds: the first ones and the longer ones get an entry of their own. */
	private static final int FIRST_HUNG_REPORTS = 3;
	private static final int MAX_HUNG_REPORTS = 40;
	private static final long LONG_HUNG_MS = 3 * SECOND_MS;
	private static final long MINUTE_MS = 60_000;
	private static final long QUIET_REPORT_MS = 5 * MINUTE_MS;
	private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss", Locale.ROOT);

	private static boolean started;

	private final boolean write;
	private final boolean nudging;
	private final Desktop windows;
	private final Report report;
	private final Supplier<String> heading;
	private final BooleanSupplier inWorld;
	private final ChatFlags flags;
	private final FreezeDetector freeze = new FreezeDetector();
	private final NotRespondingDetector hung = new NotRespondingDetector();

	private final ThreadMXBean threads = ManagementFactory.getThreadMXBean();
	private final List<GarbageCollectorMXBean> collectors = ManagementFactory.getGarbageCollectorMXBeans();

	private boolean headerWritten;
	private boolean handleAsked;
	private long nextNudgeMs;
	private long nudges;
	private long lastLookMs;
	private long inWorldUnseenMs;

	// The freeze being watched.
	private int freezes;
	private int longReports;
	private boolean fullReport;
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

	// The stretch of "not responding" being watched, and the running minute of them.
	private int hungSpells;
	private int hungReports;
	private boolean hungReport;
	private boolean wasNotResponding;
	private Minute minute;

	// Counters of the last two quiet seconds, so a freeze is compared with the time just before it.
	private long nextCountMs;
	private Counters secondAgo;
	private Counters twoSecondsAgo;

	// What somebody else has flagged by chat.
	private Flagged flagged;

	// The quiet report.
	private Counters atQuietStart;
	private long longestGapMs;
	private long longestTickGapMs;
	private long lastTicks;
	private long lastTickChangeMs;
	private long looks;
	private long focusedLooks;

	private record Counters(long atMs, long pictures, long gcCount, long gcMs, long swapFailures, long cpuMs, long ticks) {
	}

	/** The time since somebody flagged that the picture stands still, until they say it is back. */
	private static final class Flagged {
		private final long sinceMs;
		private final long picturesBefore = GamePulse.pictures;
		private final long ticksBefore = GamePulse.ticks;
		private long longestGapMs;
		private boolean notResponding;

		private Flagged(long sinceMs) {
			this.sinceMs = sinceMs;
		}
	}

	/** Adds up the "not responding" stretches, so a flickering one costs a line a minute and not a report each. */
	private static final class Minute {
		private final long startMs;
		private final long picturesAtStart = GamePulse.pictures;
		private int spells;
		private long hungMs;
		private long longestMs;
		private long looks;
		private long focusedLooks;
		private boolean sawGhost;
		private boolean untold;

		private Minute(long startMs) {
			this.startMs = startMs;
		}
	}

	FreezeWatch(boolean write, boolean nudging, Desktop windows, Report report, Supplier<String> heading, BooleanSupplier inWorld,
			ChatFlags flags) {
		this.write = write;
		this.nudging = nudging && windows != null;
		this.windows = windows;
		this.report = report;
		this.heading = heading;
		this.inWorld = inWorld;
		this.flags = flags;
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
		BoundedLog log = new BoundedLog(file, MAX_FILE_BYTES);
		ReportWriter writer = new ReportWriter(log::append);
		boolean ghosts = !ghostingOff;
		boolean nudging = config.stayResponsive();
		ChatFlags flags = new ChatFlags();
		FreezeWatch watch = new FreezeWatch(config.freezeWatch(), nudging, windows, writer, () -> {
			String heading = heading(windows, ghosts, nudging);
			log.setHeading(heading);
			return heading;
		}, FreezeWatch::stillInWorld, flags);
		Thread thread = new Thread(watch, "Mouse Guard freeze watch");
		thread.setDaemon(true);
		// When the PC is busy this thread should still get its few microseconds, or it can't tell what was busy.
		thread.setPriority(Thread.NORM_PRIORITY + 1);
		writer.start();
		thread.start();
		if (config.freezeWatch() && config.chatFlags()) {
			ChatSide.flags = flags;
		}
	}

	// ---------------------------------------------------------------- the loop

	@Override
	public void run() {
		lastLookMs = GamePulse.nowMs();
		while (true) {
			long ticksBefore = GamePulse.ticks;
			long asleepSince = GamePulse.nowMs();
			try {
				Thread.sleep(LOOK_EVERY_MS);
			} catch (InterruptedException e) {
				return;
			}
			long now = GamePulse.nowMs();
			// Only the sleep itself: how long our own work took says nothing about the game.
			long late = now - asleepSince - LOOK_EVERY_MS;
			try {
				nudge(now);
				look(now, late, GamePulse.ticks - ticksBefore);
				long needed = GamePulse.nowMs() - now;
				if (write && needed >= LATE_MS) {
					report.write("  (one look of this watch took " + Words.seconds(needed) + " instead of an instant: the whole PC was very busy)\n");
				}
			} catch (Throwable t) {
				// Never let the watcher trouble the game.
				MouseGuard.LOGGER.warn("The freeze watch stopped because of an error", t);
				return;
			}
		}
	}

	/** One empty message a second; four while Windows holds the window for dead. Comes before everything else. */
	void nudge(long now) {
		if (windows == null) {
			return;
		}
		if (!handleAsked && GamePulse.introduced) {
			handleAsked = true;
			windows.setWindow(GamePulse.windowHandle);
		}
		// So that no messages pile up while the game really stands still.
		boolean fetchingEvents = now - GamePulse.lastEventPollMs < 2 * SECOND_MS;
		if (!nudging || !fetchingEvents || now < nextNudgeMs && !Boolean.TRUE.equals(windows.isNotResponding())) {
			return;
		}
		nextNudgeMs = now + SECOND_MS;
		if (windows.nudge()) {
			nudges++;
		}
	}

	void look(long now, long late, long ticksWhileAsleep) {
		if (write) {
			watch(now, late, ticksWhileAsleep);
		}
		lastLookMs = now;
	}

	private void watch(long now, long late, long ticksWhileAsleep) {
		GamePulse.Snapshot state = GamePulse.snapshot;
		boolean inWorld = this.inWorld.getAsBoolean();
		boolean watching = state.inWorld() && !state.loading() && !state.minimised() && inWorld
				&& !(windows != null && Boolean.TRUE.equals(windows.isMinimised()));
		if (watching) {
			writeHeader();
		}
		noticeMissingHooks(now, inWorld);

		if (watching && late >= LATE_MS) {
			report.writeWithMemory(stamp() + "  " + lateWords(late, ticksWhileAsleep) + "\n");
		}

		boolean notResponding = watching && windows != null && Boolean.TRUE.equals(windows.isNotResponding());
		boolean ghost = notResponding && Boolean.TRUE.equals(windows.isCoveredByGhost());

		if (now >= nextCountMs && !freeze.spell.isActive()) {
			nextCountMs = now + SECOND_MS;
			twoSecondsAgo = secondAgo;
			secondAgo = count(now);
		}
		boolean counted = GamePulse.canCountPictures();
		Spell.Change change = freeze.update(new FreezeDetector.Sample(now, GamePulse.lastPictureSignMs(), watching,
				counted ? GamePulse.ticks - GamePulse.ticksAtLastPicture : 0,
				counted ? GamePulse.frames - GamePulse.framesAtLastPicture : 0));
		switch (change) {
			case STARTED -> freezeStarted(now, state);
			case GOING_ON -> freezeGoesOn(now, state, notResponding, ghost);
			case ENDED, GAVE_UP -> freezeEnded(now, state, change);
			case NOTHING -> {
			}
		}
		if (freeze.spell.isActive() && !freeze.spell.isCalmingDown()) {
			// Not counted any further once the picture is back: the game then catches up on missed ticks.
			ticksSoFar = GamePulse.ticks - ticksAtStart;
			framesSoFar = GamePulse.frames - framesAtStart;
		}

		lookAtNotResponding(now, state, watching, notResponding, ghost);
		lookAtFlags(now, state, watching, notResponding, ghost);

		if (!watching || freeze.spell.isActive() || hung.spell.isActive()) {
			atQuietStart = null;
		} else {
			quietLook(now, state);
		}
	}

	private void writeHeader() {
		if (!headerWritten) {
			headerWritten = true;
			report.writeWithMemory(heading.get());
		}
	}

	private static boolean stillInWorld() {
		// Only looks at two fields; the snapshot may be old if the render thread is stuck while leaving a world.
		Minecraft minecraft = Minecraft.getInstance();
		return minecraft != null && minecraft.isRunning() && minecraft.level != null;
	}

	/** Says once in the game's log if our places in the game could not be used, instead of silently seeing nothing. */
	private void noticeMissingHooks(long now, boolean inWorld) {
		if (inWorldUnseenMs < 0) {
			return;
		}
		if (GamePulse.ticks > 0) {
			inWorldUnseenMs = -1;
		} else if (inWorld && (inWorldUnseenMs += now - lastLookMs) > MINUTE_MS) {
			inWorldUnseenMs = -1;
			report.tellGameLog("The freeze watch can't see this version of the game (or another mod is in its way), so it writes nothing."
					+ " The mouse guard is not affected.");
		}
	}

	/** What it means that our own sleep took far too long. The game only stood still too if it did no ticks meanwhile. */
	static String lateWords(long lateMs, long ticksMeanwhile) {
		if (ranOn(ticksMeanwhile, lateMs)) {
			return "Only this watch was held up, for " + Words.seconds(lateMs) + "; the game went on (" + ticksMeanwhile
					+ " ticks). The PC was very busy.";
		}
		return "Everything in this game was stopped for " + Words.seconds(lateMs)
				+ ", not only its picture (memory clean-up, a PC short of memory, or the PC slept).";
	}

	/** At least ten of the twenty ticks a second. */
	private static boolean ranOn(long ticks, long ms) {
		return ticks >= 2 && ticks * 100 >= ms;
	}

	// ---------------------------------------------------------------- one freeze: no new picture

	private void freezeStarted(long now, GamePulse.Snapshot state) {
		freezes++;
		before = twoSecondsAgo != null ? twoSecondsAgo : secondAgo != null ? secondAgo : count(now);
		boolean counted = GamePulse.canCountPictures();
		ticksAtStart = counted ? GamePulse.ticksAtLastPicture : GamePulse.ticks;
		framesAtStart = counted ? GamePulse.framesAtLastPicture : GamePulse.frames;
		stacks = 0;
		lastStack = "";
		sawGhost = false;
		notRespondingMs = 0;
		fullReport = freezes <= MAX_FULL_REPORTS;
		if (freezes == MAX_FULL_REPORTS + 1) {
			report.write("(" + MAX_FULL_REPORTS + " freezes described; from here on only those over "
					+ LONG_FREEZE_MS / 1000 + " seconds, one line each for the others, until the game restarts)\n");
		}
		if (fullReport) {
			writeFreezeBegin(now, state);
		}
	}

	private void writeFreezeBegin(long now, GamePulse.Snapshot state) {
		nextLineMs = now + SECOND_MS;
		report.writeWithMemory("\n=== " + stamp() + "  FREEZE " + freezes + " begins: no new picture for "
				+ Words.seconds(now - freeze.spell.startMs())
				+ (hung.spell.isActive() ? ", and Windows already called the window \"not responding\" before that" : "") + " ===\n"
				+ facts(now, state) + progress(now));
	}

	private void freezeGoesOn(long now, GamePulse.Snapshot state, boolean notResponding, boolean ghost) {
		if (notResponding) {
			notRespondingMs += now - lastLookMs;
			sawGhost |= ghost;
		}
		if (freeze.spell.isCalmingDown()) {
			return;
		}
		long lasted = now - freeze.spell.startMs();
		if (!fullReport) {
			if (lasted >= LONG_FREEZE_MS && longReports < MAX_FULL_REPORTS) {
				longReports++;
				fullReport = true;
				writeFreezeBegin(now, state);
			}
			return;
		}
		if (now < nextLineMs) {
			return;
		}
		nextLineMs = now + (lasted > FAST_LINES_MS ? SLOW_LINE_MS : SECOND_MS);
		report.write(progress(now));
	}

	/** One line about now, and what the render thread is doing if that is something new. */
	private String progress(long now) {
		StringBuilder out = new StringBuilder("  +").append(Words.seconds(now - freeze.spell.startMs())).append(": ");
		out.append(GamePulse.ticks - ticksAtStart).append(" ticks and ")
				.append(GamePulse.frames - framesAtStart).append(" frames since; last picture ")
				.append(Words.seconds(now - GamePulse.lastPictureSignMs())).append(" ago; now ").append(step(now));
		if (windows != null) {
			out.append("; not responding: ").append(Words.yesNo(windows.isNotResponding()))
					.append(", ghost window over it: ").append(Words.yesNo(windows.isCoveredByGhost()));
		}
		out.append('\n');
		if (stacks < MAX_STACKS) {
			stacks++;
			String stack = renderStack();
			out.append(stack.equals(lastStack) ? "    (stack as before)\n" : stack);
			lastStack = stack;
		}
		return out.toString();
	}

	private void freezeEnded(long now, GamePulse.Snapshot state, Spell.Change change) {
		Counters end = count(now);
		long duration = freeze.spell.durationMs(now);
		StringBuilder out = new StringBuilder();
		out.append("=== ").append(stamp()).append("  FREEZE ").append(freezes)
				.append(change == Spell.Change.ENDED ? " over" : " no longer watched (left the world, loading or minimised)")
				.append(": ").append(Words.seconds(duration)).append(", longest time without a picture ")
				.append(Words.seconds(freeze.longestGapMs())).append("; ")
				.append(verdict(notRespondingMs > 0, freeze.ticksInLongest(),
						GamePulse.frames == 0 ? Long.MAX_VALUE : freeze.framesInLongest(), freeze.longestGapMs()))
				.append(" ===\n");
		if (!fullReport) {
			report.write(out.toString());
			return;
		}
		out.append("  meanwhile: ").append(ticksSoFar).append(" ticks, ").append(framesSoFar).append(" frames")
				.append("; memory clean-ups ").append(end.gcCount - before.gcCount).append(" taking ").append(end.gcMs - before.gcMs).append(" ms")
				.append("; render thread computed for ").append(Words.seconds(end.cpuMs - before.cpuMs)).append('\n');
		out.append("  longest: wait for the graphics card ").append(GamePulse.longestSubmitMs).append(" ms, showing a picture ")
				.append(GamePulse.longestSwapMs).append(" ms; pictures refused: ").append(end.swapFailures - before.swapFailures)
				.append(end.swapFailures > before.swapFailures ? " (" + GamePulse.lastSwapError + ")" : "").append('\n');
		if (windows != null) {
			out.append("  not responding for about ").append(Words.seconds(notRespondingMs)).append(" of it; ghost window seen: ")
					.append(sawGhost ? "yes" : "no").append("; empty messages sent this session: ").append(nudges).append('\n');
		}
		out.append("  last events: ").append(joinOrNone(GamePulse.EVENTS.describe(now))).append('\n');
		report.writeWithMemory(out.toString());
		report.tellGameLog("The picture stood still for " + Words.seconds(freeze.longestGapMs()) + ". Details are in logs/freeze-watch.txt");
		GamePulse.resetLongest();
	}

	/** One sentence a person can use, about the longest time without a picture. */
	static String verdict(boolean notResponding, long ticks, long frames, long gapMs) {
		String too = notResponding ? " (Windows called the window \"not responding\" too)" : "";
		if (!ranOn(ticks, gapMs)) {
			return "the whole game stood still" + too;
		}
		return (frames >= 2 ? "the game ran on, but no new picture was shown" : "one single frame took that long") + too;
	}

	// ---------------------------------------------------------------- Windows holds a running game for dead

	private void lookAtNotResponding(long now, GamePulse.Snapshot state, boolean watching, boolean notResponding, boolean ghost) {
		Spell.Change change = hung.update(now, watching, notResponding, freeze.gapMs());
		if (change == Spell.Change.STARTED) {
			hungSpells++;
			hungReport = false;
			if (minute == null) {
				minute = new Minute(hung.spell.startMs());
			}
			minute.spells++;
			minute.hungMs += now - hung.spell.startMs();
		}
		if (hung.spell.isActive() || change != Spell.Change.NOTHING) {
			long lasted = hung.spell.durationMs(now);
			if (minute == null) {
				// A long stretch that goes on into the next minute.
				minute = new Minute(now);
				minute.spells = 1;
			}
			if (wasNotResponding && change == Spell.Change.GOING_ON) {
				minute.hungMs += now - lastLookMs;
			}
			minute.longestMs = Math.max(minute.longestMs, lasted);
			minute.sawGhost |= ghost;
			if (!hungReport && hung.spell.isActive() && !hung.spell.isCalmingDown() && hungReports < MAX_HUNG_REPORTS
					&& (hungSpells <= FIRST_HUNG_REPORTS || lasted >= LONG_HUNG_MS)) {
				hungReport = true;
				hungReports++;
				report.writeWithMemory("\n=== " + stamp() + "  NOT RESPONDING " + hungSpells
						+ " begins: Windows calls the window that for " + Words.seconds(lasted) + ", but the game goes on drawing ===\n"
						+ facts(now, state) + "  now:          " + step(now) + "; ghost window over it: " + Words.yesNo(ghost) + "\n"
						+ renderStack());
			}
		}
		wasNotResponding = notResponding;
		if (change == Spell.Change.ENDED || change == Spell.Change.GAVE_UP) {
			if (hungReport) {
				String length = Words.seconds(hung.spell.durationMs(now));
				report.write("=== " + stamp() + "  NOT RESPONDING " + hungSpells
						+ (change == Spell.Change.ENDED ? " over: " : " no longer watched (left the world, loading or minimised): ") + length + ", "
						+ hungVerdict(hung.longestGapMs()) + "; empty messages sent this session: " + nudges + " ===\n");
				report.tellGameLog("Windows called the window \"not responding\" for " + length
						+ " although the game went on. Details are in logs/freeze-watch.txt");
			} else {
				minute.untold = true;
			}
		}
		if (minute == null) {
			return;
		}
		minute.looks++;
		if (state.gameFocused()) {
			minute.focusedLooks++;
		}
		if (now - minute.startMs >= MINUTE_MS || !watching) {
			if (minute.untold || hung.spell.isActive()) {
				report.write(stamp() + "  in the last " + Words.seconds(now - minute.startMs) + " Windows called the window \"not responding\" "
						+ (minute.spells == 1 ? "once" : minute.spells + " times") + ", " + Words.seconds(minute.hungMs)
						+ " in all, longest so far " + Words.seconds(minute.longestMs) + (hung.spell.isActive() ? " and still going on" : "")
						+ "; meanwhile " + (GamePulse.pictures - minute.picturesAtStart) * 1000 / Math.max(1, now - minute.startMs)
						+ " pictures/s; ghost window seen: " + (minute.sawGhost ? "yes" : "no")
						+ "; focus " + minute.focusedLooks * 100 / minute.looks + " %, controllers " + GamePulse.controllers + "\n");
			}
			minute = null;
		}
	}

	static String hungVerdict(long longestGapMs) {
		return longestGapMs < FreezeDetector.NO_PICTURE_MS
				? "the game kept drawing all the time"
				: "the game kept drawing, except for " + Words.seconds(longestGapMs) + " at the longest (see the FREEZE entries)";
	}

	// ---------------------------------------------------------------- somebody else says what they see

	private void lookAtFlags(long now, GamePulse.Snapshot state, boolean watching, boolean notResponding, boolean ghost) {
		if (flagged != null) {
			flagged.longestGapMs = Math.max(flagged.longestGapMs, now - GamePulse.lastPictureSignMs());
			flagged.notResponding |= notResponding;
		}
		for (ChatFlags.News news = flags.next(); news != null; news = flags.next()) {
			ChatFlags.Flag flag = news.flag();
			if (news.heldUpMs() >= 0) {
				report.write("  (FLAG " + flag.number() + ": the game itself only got to that chat line " + Words.seconds(news.heldUpMs())
						+ " after it had arrived)\n");
			} else {
				writeHeader();
				writeFlag(now, state, flag, watching, notResponding, ghost);
			}
		}
	}

	private void writeFlag(long now, GamePulse.Snapshot state, ChatFlags.Flag flag, boolean watching, boolean notResponding, boolean ghost) {
		StringBuilder out = new StringBuilder("\n=== ").append(flag.clock().format(TIME)).append("  FLAG ").append(flag.number())
				.append(" from outside, by chat: ").append(flag.word().meaning);
		if (flag.word() == ChatWord.BACK) {
			out.append(flagged == null ? " (nobody had flagged that it stood still)"
					: ", " + Words.seconds(flag.atMs() - flagged.sinceMs) + " after it was flagged");
		}
		out.append(" ===\n");
		long gap = now - GamePulse.lastPictureSignMs();
		boolean counted = GamePulse.canCountPictures();
		out.append("  this watch:   ").append(flagVerdict(flag.word(), watching, gap, verdict(notResponding,
				counted ? GamePulse.ticks - GamePulse.ticksAtLastPicture : 0,
				counted ? GamePulse.frames - GamePulse.framesAtLastPicture : Long.MAX_VALUE, gap), notResponding, ghost)).append('\n');
		if (flag.word() == ChatWord.BACK && flagged != null) {
			out.append("  in between:   ").append(GamePulse.pictures - flagged.picturesBefore).append(" pictures and ")
					.append(GamePulse.ticks - flagged.ticksBefore).append(" ticks; longest time without a picture about ")
					.append(Words.seconds(flagged.longestGapMs)).append("; not responding: ")
					.append(windows == null ? "(not Windows)" : Words.yesNo(flagged.notResponding)).append('\n');
		}
		if (flag.number() > MAX_FULL_REPORTS) {
			report.write(out.toString());
		} else {
			writeFlagDetails(out, now, state, flag, gap);
		}
		if (flag.number() == ChatFlags.MAX_FLAGS) {
			report.write("(" + ChatFlags.MAX_FLAGS + " flags noted; no more until the game restarts)\n");
		}
		if (flag.word() == ChatWord.BACK) {
			flagged = null;
		} else if (flagged == null) {
			flagged = new Flagged(flag.atMs());
			flagged.longestGapMs = gap;
			flagged.notResponding = notResponding;
		}
	}

	private void writeFlagDetails(StringBuilder out, long now, GamePulse.Snapshot state, ChatFlags.Flag flag, long gap) {
		if (flag.onItsWayMs() >= LATE_MS && flag.onItsWayMs() < 10 * MINUTE_MS) {
			out.append("  on its way:   ").append(Words.seconds(flag.onItsWayMs())).append(" from the writer to this game, by the writer's clock\n");
		}
		if (now - flag.atMs() >= LATE_MS) {
			out.append("  (this watch only came to look ").append(Words.seconds(now - flag.atMs())).append(" after that)\n");
		}
		Counters start = twoSecondsAgo != null ? twoSecondsAgo : secondAgo;
		out.append("  pictures:     last one ").append(Words.seconds(gap)).append(" ago");
		if (start != null) {
			out.append("; in the last ").append(Words.seconds(now - start.atMs)).append(": ").append(GamePulse.pictures - start.pictures)
					.append(" pictures, ").append(GamePulse.ticks - start.ticks).append(" ticks, ")
					.append(GamePulse.swapFailures - start.swapFailures).append(" refused");
		}
		out.append('\n');
		out.append("  last FREEZE:  ").append(freezes == 0 ? "none noticed so far"
				: freeze.spell.isActive() && !freeze.spell.isCalmingDown() ? "number " + freezes + ", going on for " + Words.seconds(now - freeze.spell.startMs())
				: "number " + freezes + ", over for " + Words.seconds(now - freeze.spell.startMs() - freeze.spell.durationMs(now)))
				.append('\n');
		out.append(facts(now, state));
		out.append("  graphics:     longest wait for the card lately ").append(GamePulse.longestSubmitMs).append(" ms, longest showing of a picture ")
				.append(GamePulse.longestSwapMs).append(" ms\n");
		out.append("  now:          ").append(step(now));
		if (windows != null) {
			out.append("; ghost window over it: ").append(Words.yesNo(windows.isCoveredByGhost()));
		}
		out.append('\n').append(renderStack());
		report.writeWithMemory(out.toString());
	}

	/** What we make of a flag. The most telling case: somebody sees a still picture, and the game knows nothing of it. */
	static String flagVerdict(ChatWord word, boolean watching, long gapMs, String gapVerdict, boolean notResponding, boolean ghost) {
		if (!watching) {
			return "can't tell, because the game is loading, minimised or not in a world";
		}
		if (gapMs >= FreezeDetector.NO_PICTURE_MS) {
			return (word == ChatWord.FREEZE ? "sees it too" : "still sees no new picture") + ", none for " + Words.seconds(gapMs) + "; " + gapVerdict;
		}
		if (notResponding) {
			return "the game itself thinks it is drawing normally, but Windows calls its window \"not responding\""
					+ (ghost ? " and has laid a still copy over it" : "");
		}
		return word == ChatWord.FREEZE
				? "sees nothing of it; the game itself thinks it is drawing normally"
				: "the game is drawing normally";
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
		longestGapMs = Math.max(longestGapMs, now - GamePulse.lastPictureSignMs());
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
		report.write(stamp() + "  all well for " + (ms / 60_000) + " min: "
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
		return new Counters(now, GamePulse.pictures, gcCount, gcMs, GamePulse.swapFailures, cpu, GamePulse.ticks);
	}

	private String windowsLine() {
		if (windows == null) {
			return "(not Windows)";
		}
		return "in front: " + Words.yesNo(windows.isInFront()) + ", visible: " + Words.yesNo(windows.isVisible())
				+ ", minimised: " + Words.yesNo(windows.isMinimised()) + ", not responding: " + Words.yesNo(windows.isNotResponding());
	}

	private String facts(long now, GamePulse.Snapshot state) {
		return "  game says:    " + (state.gameFocused() ? "focus" : "no focus")
				+ (state.gameThinksMinimised() ? ", minimised" : "") + "; window: "
				+ WindowFacts.describeFlags(state.windowFlags()) + "; screen: " + state.screen() + "\n"
				+ "  Windows says: " + windowsLine() + "\n"
				+ "  frame limit:  " + state.frameLimit() + " (" + state.limitReason() + "); picture surface "
				+ (state.surfaceInvalid() ? "INVALID" : "fine") + "\n"
				+ "  controllers:  " + GamePulse.controllers + " connected\n"
				+ "  before it:    " + joinOrNone(GamePulse.EVENTS.describe(now)) + "\n";
	}

	private static String step(long now) {
		return GamePulse.step.words + " for " + Words.seconds(now - GamePulse.stepSinceMs);
	}

	private String renderStack() {
		Thread thread = GamePulse.renderThread;
		return thread == null ? "" : StackText.of(threads.getThreadInfo(thread.threadId(), STACK_FRAMES + 1), STACK_FRAMES);
	}

	private static String joinOrNone(List<String> list) {
		return list.isEmpty() ? "nothing" : String.join("; ", list);
	}

	private static String heading(Desktop windows, boolean ghosts, boolean nudging) {
		String mods = FabricLoader.getInstance().getAllMods().stream()
				.filter(mod -> mod.getContainingMod().isEmpty())
				.map(mod -> mod.getMetadata().getId() + " " + mod.getMetadata().getVersion().getFriendlyString())
				.sorted()
				.collect(Collectors.joining(", "));
		return "\n######## " + stamp() + "  freeze watch on ########\n"
				+ "  system:   " + System.getProperty("os.name") + " " + System.getProperty("os.version")
				+ ", Java " + System.getProperty("java.version") + ", " + Runtime.getRuntime().availableProcessors() + " processors\n"
				+ "  graphics: " + GamePulse.graphics + "\n"
				+ "  switches: " + MouseGuard.config().switches() + "\n"
				+ "  Windows functions: " + windowsFunctions(windows, ghosts, nudging) + "\n"
				+ (GamePulse.canCountPictures() ? "" : "  Pictures can't be counted here (another mod changed that place); frames and ticks are watched instead.\n")
				+ "  mods:     " + mods + "\n";
	}

	private static String windowsFunctions(Desktop windows, boolean ghosts, boolean nudging) {
		if (windows == null) {
			return "none (not Windows)";
		}
		return windows.hasWindow()
				? "ghost windows " + (ghosts ? "left on" : "off") + ", empty message every second " + (nudging ? "on" : "off") + ", window found"
				: "ghost windows " + (ghosts ? "left on" : "off") + ", WINDOW NOT FOUND: no empty messages, and \"not responding\" can't be seen";
	}

	private static String stamp() {
		return LocalDateTime.now().format(TIME);
	}
}
