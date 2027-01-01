package io.github.dierks27.mouseguard.watch;

/**
 * Notices when Windows calls the window "not responding" <em>although the game goes on drawing</em>. Windows may then
 * cover it with a still copy (a "ghost window"), and the game would never know. Pure.
 * <p>
 * A window that is held for dead because the game really stands still is {@link FreezeDetector}'s business and starts
 * nothing here. Once such a stretch has begun, a hitch of the game doesn't end it; only Windows' change of mind does.
 */
final class NotRespondingDetector {
	/** The sign must last this long: right after a real standstill it may still be up for a blink. */
	static final long STEADY_MS = 500;

	final Spell spell = new Spell();

	private long hungSinceMs = -1;
	private long longestGapMs;

	/** @param gapMs how long there has been no new picture */
	Spell.Change update(long nowMs, boolean watching, boolean notResponding, long gapMs) {
		if (!watching) {
			hungSinceMs = -1;
			return spell.giveUp(nowMs);
		}
		boolean bad = notResponding;
		if (!spell.isActive()) {
			if (!notResponding || gapMs >= FreezeDetector.NO_PICTURE_MS) {
				hungSinceMs = -1;
				return Spell.Change.NOTHING;
			}
			if (hungSinceMs < 0) {
				hungSinceMs = nowMs;
			}
			bad = nowMs - hungSinceMs >= STEADY_MS;
			longestGapMs = 0;
		}
		Spell.Change change = spell.update(nowMs, bad, hungSinceMs);
		if (spell.isActive()) {
			longestGapMs = Math.max(longestGapMs, gapMs);
		} else if (change == Spell.Change.ENDED) {
			hungSinceMs = -1;
		}
		return change;
	}

	/** The longest time without a picture within the current or last stretch. */
	long longestGapMs() {
		return longestGapMs;
	}
}
