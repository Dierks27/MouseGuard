package io.github.dierks27.mouseguard.watch;

import com.sun.management.OperatingSystemMXBean;
import io.github.dierks27.mouseguard.MouseGuard;
import java.io.IOException;
import java.lang.management.ManagementFactory;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;

/**
 * Everything that may have to wait for the disk or for the system happens here, on a thread of its own: the report file,
 * the game's log and the question how busy the PC is. {@link FreezeWatch} only hands over text and goes on watching, also
 * while the disk hangs. If that happens, the file says so afterwards; it may be the very cause we look for.
 */
final class ReportWriter implements Report, Runnable {
	private static final int MAX_WAITING = 500;
	private static final long LATE_MS = 2000;

	interface Target {
		void append(String text) throws IOException;
	}

	private record Job(long madeAtMs, String text, boolean memory, String gameLog) {
	}

	private final Target target;
	private final BlockingQueue<Job> waiting = new ArrayBlockingQueue<>(MAX_WAITING);
	private volatile int dropped;
	private long longestLateMs;
	private boolean failed;

	ReportWriter(Target target) {
		this.target = target;
	}

	void start() {
		Thread thread = new Thread(this, "Mouse Guard freeze report");
		thread.setDaemon(true);
		thread.start();
	}

	@Override
	public void write(String text) {
		add(new Job(GamePulse.nowMs(), text, false, null));
	}

	/** The memory line is asked for when it is written. */
	@Override
	public void writeWithMemory(String text) {
		add(new Job(GamePulse.nowMs(), text, true, null));
	}

	@Override
	public void tellGameLog(String line) {
		add(new Job(GamePulse.nowMs(), null, false, line));
	}

	private void add(Job job) {
		if (!waiting.offer(job)) {
			dropped++; // Only the watcher's thread comes here.
		}
	}

	@Override
	public void run() {
		try {
			while (true) {
				carryOut(waiting.take());
			}
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
		}
	}

	private void carryOut(Job job) {
		try {
			if (job.gameLog != null) {
				MouseGuard.LOGGER.info(job.gameLog);
			} else {
				target.append(job.memory ? job.text + memoryLine() : job.text);
			}
			longestLateMs = Math.max(longestLateMs, GamePulse.nowMs() - job.madeAtMs);
			if (waiting.isEmpty()) {
				// Caught up: say once how far behind we were.
				long late = longestLateMs;
				longestLateMs = 0;
				if (late >= LATE_MS) {
					target.append("  (lines above could only be written up to " + Words.seconds(late)
							+ " later: the disk or the whole PC was busy" + (dropped > 0 ? "; lines lost so far: " + dropped : "") + ")\n");
				}
			}
		} catch (Throwable t) {
			if (!failed) {
				failed = true;
				MouseGuard.LOGGER.warn("Could not write the freeze watch file: {}", t.toString());
			}
		}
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
}
