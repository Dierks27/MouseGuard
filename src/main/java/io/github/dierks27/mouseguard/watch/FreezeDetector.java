package io.github.dierks27.mouseguard.watch;

/**
 * Decides when the picture counts as frozen. Pure: fed with samples a few times a second by {@link FreezeWatch}.
 * <p>
 * Two signs count, alone or together:
 * <ul>
 *     <li>no finished picture was handed to the window for a second or more;</li>
 *     <li>Windows calls the window "not responding". It may then cover it with a still copy (a "ghost window"), and the
 *     game would never notice, because it goes on drawing behind it.</li>
 * </ul>
 * A freeze has ended once both signs have been gone for a second, so a flickering sign gives one entry, not fifty.
 */
public final class FreezeDetector {
	public static final long NO_PICTURE_MS = 1000;
	public static final long QUIET_MS = 1000;

	public enum Change { NOTHING, STARTED, GOING_ON, ENDED, GAVE_UP }

	/**
	 * @param nowMs          a steady clock
	 * @param lastPictureMs  when the last picture was handed to the window, same clock
	 * @param watching       in a world, not loading, not minimised
	 * @param notResponding  what Windows says about the window
	 */
	public record Sample(long nowMs, long lastPictureMs, boolean watching, boolean notResponding) {
	}

	private boolean wasWatching;
	private long watchingSinceMs;
	private boolean active;
	private boolean sawNoPicture;
	private boolean sawNotResponding;
	private long startMs;
	private long goodSinceMs = -1;
	private long endMs;

	public Change update(Sample s) {
		if (!s.watching()) {
			wasWatching = false;
			if (active) {
				active = false;
				endMs = goodSinceMs >= 0 ? goodSinceMs : s.nowMs();
				return Change.GAVE_UP;
			}
			return Change.NOTHING;
		}
		if (!wasWatching) {
			wasWatching = true;
			watchingSinceMs = s.nowMs();
		}
		// Time before we started to watch (loading, minimised) doesn't count.
		long lastPicture = Math.max(s.lastPictureMs(), watchingSinceMs);
		boolean noPicture = s.nowMs() - lastPicture >= NO_PICTURE_MS;
		boolean bad = noPicture || s.notResponding();

		if (!active) {
			if (!bad) {
				return Change.NOTHING;
			}
			active = true;
			startMs = noPicture ? lastPicture : s.nowMs();
			sawNoPicture = noPicture;
			sawNotResponding = s.notResponding();
			goodSinceMs = -1;
			return Change.STARTED;
		}

		sawNoPicture |= noPicture;
		sawNotResponding |= s.notResponding();
		if (bad) {
			goodSinceMs = -1;
			return Change.GOING_ON;
		}
		if (goodSinceMs < 0) {
			goodSinceMs = s.nowMs();
		}
		if (s.nowMs() - goodSinceMs >= QUIET_MS) {
			active = false;
			endMs = goodSinceMs;
			return Change.ENDED;
		}
		return Change.GOING_ON;
	}

	public boolean isActive() {
		return active;
	}

	/** Whether the signs are gone right now, though the quiet second isn't over yet. */
	public boolean isCalmingDown() {
		return active && goodSinceMs >= 0;
	}

	public long startMs() {
		return startMs;
	}

	/** How long the current freeze has lasted, or how long the last one did. */
	public long durationMs(long nowMs) {
		return (active ? nowMs : endMs) - startMs;
	}

	public boolean sawNoPicture() {
		return sawNoPicture;
	}

	public boolean sawNotResponding() {
		return sawNotResponding;
	}
}
