package io.github.dierks27.mouseguard.watch;

/**
 * One stretch of time during which something is wrong. It has ended once the sign has been gone for a second, so a
 * flickering sign gives one stretch, not fifty. Pure.
 */
final class Spell {
	static final long QUIET_MS = 1000;

	enum Change { NOTHING, STARTED, GOING_ON, ENDED, GAVE_UP }

	private boolean active;
	private long startMs;
	private long goodSinceMs = -1;
	private long endMs;

	/** @param badSinceMs when the sign began; only used when a new stretch starts */
	Change update(long nowMs, boolean bad, long badSinceMs) {
		if (!active) {
			if (!bad) {
				return Change.NOTHING;
			}
			active = true;
			startMs = badSinceMs;
			goodSinceMs = -1;
			return Change.STARTED;
		}
		if (bad) {
			goodSinceMs = -1;
			return Change.GOING_ON;
		}
		if (goodSinceMs < 0) {
			goodSinceMs = nowMs;
		}
		if (nowMs - goodSinceMs >= QUIET_MS) {
			active = false;
			endMs = goodSinceMs;
			return Change.ENDED;
		}
		return Change.GOING_ON;
	}

	/** Nobody is looking any more (world left, loading, minimised). */
	Change giveUp(long nowMs) {
		if (!active) {
			return Change.NOTHING;
		}
		active = false;
		endMs = goodSinceMs >= 0 ? goodSinceMs : nowMs;
		return Change.GAVE_UP;
	}

	boolean isActive() {
		return active;
	}

	/** Whether the sign is gone right now, though the quiet second isn't over yet. */
	boolean isCalmingDown() {
		return active && goodSinceMs >= 0;
	}

	long startMs() {
		return startMs;
	}

	/** How long the current stretch has lasted so far, or how long the last one did. */
	long durationMs(long nowMs) {
		return (!active ? endMs : goodSinceMs >= 0 ? goodSinceMs : nowMs) - startMs;
	}
}
