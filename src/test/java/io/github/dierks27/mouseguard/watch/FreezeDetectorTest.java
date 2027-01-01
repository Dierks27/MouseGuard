package io.github.dierks27.mouseguard.watch;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.dierks27.mouseguard.watch.FreezeDetector.Change;
import io.github.dierks27.mouseguard.watch.FreezeDetector.Sample;
import org.junit.jupiter.api.Test;

class FreezeDetectorTest {
	private final FreezeDetector detector = new FreezeDetector();

	private Change look(long now, long lastPicture, boolean watching, boolean notResponding) {
		return detector.update(new Sample(now, lastPicture, watching, notResponding));
	}

	@Test
	void aRunningPictureIsNoFreeze() {
		for (long t = 0; t < 60_000; t += 250) {
			assertEquals(Change.NOTHING, look(t, t - 100, true, false)); // 10 pictures a second, the slowest limit
		}
	}

	@Test
	void noPictureForASecondIsAFreezeCountedFromTheLastPicture() {
		look(0, 0, true, false);
		look(5000, 4990, true, false);
		assertEquals(Change.NOTHING, look(5900, 5000, true, false));
		assertEquals(Change.STARTED, look(6150, 5000, true, false));
		assertEquals(5000, detector.startMs());
		assertEquals(Change.GOING_ON, look(9000, 5000, true, false));
		assertEquals(Change.GOING_ON, look(9250, 9240, true, false)); // back, but wait if it lasts
		assertTrue(detector.isCalmingDown());
		assertEquals(Change.ENDED, look(10_250, 10_240, true, false));
		assertEquals(4250, detector.durationMs(99_999));
		assertTrue(detector.sawNoPicture());
		assertFalse(detector.sawNotResponding());
	}

	@Test
	void aWindowHeldForDeadIsAFreezeThoughPicturesGoOn() {
		look(0, 0, true, false);
		assertEquals(Change.STARTED, look(1000, 990, true, true));
		assertEquals(Change.GOING_ON, look(4000, 3990, true, true));
		look(4250, 4240, true, false);
		assertEquals(Change.ENDED, look(5250, 5240, true, false));
		assertEquals(3250, detector.durationMs(5250));
		assertFalse(detector.sawNoPicture());
		assertTrue(detector.sawNotResponding());
	}

	@Test
	void aFlickeringSignIsOneFreeze() {
		look(0, 0, true, false);
		int started = 0;
		int ended = 0;
		for (long t = 250; t <= 10_000; t += 250) {
			Change c = look(t, t, true, t % 1000 == 0 && t <= 5000);
			started += c == Change.STARTED ? 1 : 0;
			ended += c == Change.ENDED ? 1 : 0;
		}
		assertEquals(1, started);
		assertEquals(1, ended);
	}

	@Test
	void loadingAndMinimisedTimeDoesNotCount() {
		assertEquals(Change.NOTHING, look(0, 0, false, false));
		assertEquals(Change.NOTHING, look(20_000, 0, false, false));
		assertEquals(Change.NOTHING, look(20_250, 0, true, false)); // just back, no picture yet
		assertEquals(Change.STARTED, look(21_300, 0, true, false));
		assertEquals(20_250, detector.startMs());
	}

	@Test
	void leavingTheWorldEndsTheFreeze() {
		look(0, 0, true, false);
		assertEquals(Change.STARTED, look(1500, 0, true, false));
		assertEquals(Change.GAVE_UP, look(3000, 0, false, false));
		assertEquals(3000, detector.durationMs(50_000));
		assertEquals(Change.NOTHING, look(3250, 0, false, false));
	}

	@Test
	void verdictsNameTheKindOfFreeze() {
		assertTrue(FreezeWatch.verdict(false, true, 200, 10_000).contains("kept drawing"));
		assertTrue(FreezeWatch.verdict(true, false, 200, 10_000).contains("game ran on"));
		assertTrue(FreezeWatch.verdict(true, false, 1, 4_000).contains("whole game stood still"));
	}
}
