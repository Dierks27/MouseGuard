package io.github.dierks27.mouseguard.watch;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import org.junit.jupiter.api.Test;

class SurfaceRecoveryTest {
	private final SurfaceRecovery recovery = new SurfaceRecovery();

	@Test
	void neverTouchesAHealthyOrMinimisedGameNorOneThatTriesItself() {
		for (long t = 0; t < 30_000; t += 16) {
			assertFalse(recovery.beforeFrame(t, false, false, false, false));
			assertFalse(recovery.afterFrame(false, false));
		}
		for (long t = 30_000; t < 60_000; t += 100) {
			assertFalse(recovery.beforeFrame(t, true, false, false, true));
			assertFalse(recovery.beforeFrame(t, true, true, false, false));
		}
	}

	/** Plays the game's own rules: the flag makes it try, a failed try leaves both flags set. */
	@Test
	void asksAfterTwoSecondsThenEveryFiveAndNeverFloodsTheLog() {
		boolean invalid = true;
		boolean needs = false;
		int gameTries = 0;
		long workingFrom = 12_500;
		long healedAt = -1;
		for (long t = 0; t < 20_000; t += 16) {
			if (recovery.beforeFrame(t, invalid, needs, false, false)) {
				needs = true;
			}
			if (needs) {
				gameTries++;
				if (t >= workingFrom) {
					needs = false;
					invalid = false;
					healedAt = healedAt < 0 ? t : healedAt;
				}
			}
			if (recovery.afterFrame(invalid, needs)) {
				needs = false;
			}
		}
		assertFalse(invalid);
		assertEquals(4, recovery.tries()); // about 2, 7, 12 and 17 seconds
		assertEquals(3 * SurfaceRecovery.FRAMES_PER_TRY + 1, gameTries);
		assertEquals(17, healedAt / 1000);
	}

	@Test
	void aRefusedSwapAsksToo() {
		assertFalse(recovery.beforeFrame(0, false, false, true, false));
		assertEquals(true, recovery.beforeFrame(2000, false, false, true, false));
		assertFalse(recovery.beforeFrame(2016, false, false, false, false));
		assertFalse(recovery.beforeFrame(9000, false, false, true, false), "a new problem waits its two seconds again");
	}
}
