package io.github.dierks27.mouseguard.watch;

/**
 * Decides when the picture counts as standing still: no finished picture was handed to the window for a second or more.
 * Pure: fed with samples a few times a second by {@link FreezeWatch}. What Windows thinks of the window is a different
 * sign with its own detector, {@link NotRespondingDetector}; mixing the two gave wrong verdicts.
 */
final class FreezeDetector {
	static final long NO_PICTURE_MS = 1000;

	/**
	 * @param nowMs              a steady clock
	 * @param lastPictureMs      when the last picture was handed to the window, same clock
	 * @param watching           in a world, not loading, not minimised
	 * @param ticksSincePicture  game ticks since that picture
	 * @param framesSincePicture finished frames since that picture
	 */
	record Sample(long nowMs, long lastPictureMs, boolean watching, long ticksSincePicture, long framesSincePicture) {
	}

	final Spell spell = new Spell();

	private boolean wasWatching;
	private long watchingSinceMs;
	private long gapMs;
	private long longestGapMs;
	private long ticksInLongest;
	private long framesInLongest;

	Spell.Change update(Sample s) {
		if (!s.watching()) {
			wasWatching = false;
			gapMs = 0;
			return spell.giveUp(s.nowMs());
		}
		if (!wasWatching) {
			wasWatching = true;
			watchingSinceMs = s.nowMs();
		}
		// Time before we started to watch (loading, minimised) doesn't count.
		long lastPicture = Math.max(s.lastPictureMs(), watchingSinceMs);
		gapMs = Math.max(0, s.nowMs() - lastPicture);
		Spell.Change change = spell.update(s.nowMs(), gapMs >= NO_PICTURE_MS, lastPicture);
		if (change == Spell.Change.STARTED) {
			longestGapMs = 0;
		}
		if (spell.isActive() && gapMs > longestGapMs) {
			longestGapMs = gapMs;
			ticksInLongest = s.ticksSincePicture();
			framesInLongest = s.framesSincePicture();
		}
		return change;
	}

	/** How long there has been no picture at the last look. */
	long gapMs() {
		return gapMs;
	}

	/** The longest time without a picture in the current or last freeze, and what the game got done in it. */
	long longestGapMs() {
		return longestGapMs;
	}

	long ticksInLongest() {
		return ticksInLongest;
	}

	long framesInLongest() {
		return framesInLongest;
	}
}
