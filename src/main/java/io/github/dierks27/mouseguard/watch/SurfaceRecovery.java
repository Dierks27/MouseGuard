package io.github.dierks27.mouseguard.watch;

/**
 * When to make the game set up its window surface again. Pure timing; the mixin does the deed, which is exactly what the
 * game itself does after the window was resized.
 * <p>
 * Minecraft 26.3 stops showing pictures while its surface counts as invalid. After one failed try it can stay like that
 * until somebody resizes or minimises the window. We ask for another try after two seconds, then every five.
 */
public final class SurfaceRecovery {
	public static final long WAIT_MS = 2000;
	public static final long AGAIN_MS = 5000;
	/** After this many failed frames in a row, stop the game from trying (and logging) every single frame. */
	public static final int FRAMES_PER_TRY = 10;

	private long stuckSinceMs = -1;
	private long lastTryMs = -1;
	private int framesThisTry = -1;
	private int tries;

	/**
	 * Before a frame.
	 *
	 * @param invalid     the game holds its surface for invalid and shows nothing
	 * @param retryIsSet  the game is going to set the surface up again by itself
	 * @param swapFails   the system refuses to show our pictures
	 * @return whether the game should be told to set the surface up again now
	 */
	public boolean beforeFrame(long nowMs, boolean invalid, boolean retryIsSet, boolean swapFails, boolean minimised) {
		boolean stuck = !minimised && !retryIsSet && (invalid || swapFails);
		if (!stuck) {
			if (!retryIsSet) {
				// A healthy frame.
				stuckSinceMs = -1;
				framesThisTry = -1;
			}
			return false;
		}
		if (stuckSinceMs < 0) {
			stuckSinceMs = nowMs;
			lastTryMs = -1;
		}
		boolean due = lastTryMs < 0 ? nowMs - stuckSinceMs >= WAIT_MS : nowMs - lastTryMs >= AGAIN_MS;
		if (due) {
			lastTryMs = nowMs;
			framesThisTry = 0;
			tries++;
		}
		return due;
	}

	/** After a frame. Returns whether our own request should be taken back, because it failed too often. */
	public boolean afterFrame(boolean invalid, boolean retryIsSet) {
		if (framesThisTry < 0) {
			return false;
		}
		if (!invalid || !retryIsSet) {
			framesThisTry = -1;
			return false;
		}
		if (++framesThisTry >= FRAMES_PER_TRY) {
			framesThisTry = -1;
			return true;
		}
		return false;
	}

	public int tries() {
		return tries;
	}
}
