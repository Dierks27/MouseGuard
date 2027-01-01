package io.github.dierks27.mouseguard.watch;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.dierks27.mouseguard.watch.FreezeDetector.Sample;
import io.github.dierks27.mouseguard.watch.Spell.Change;
import org.junit.jupiter.api.Test;

class FreezeDetectorTest {
	private final FreezeDetector detector = new FreezeDetector();

	private Change look(long now, long lastPicture, boolean watching) {
		return detector.update(new Sample(now, lastPicture, watching, (now - lastPicture) / 50, 7));
	}

	@Test
	void aRunningPictureIsNoFreeze() {
		for (long t = 0; t < 60_000; t += 250) {
			assertEquals(Change.NOTHING, look(t, t - 100, true)); // 10 pictures a second, the slowest limit
		}
	}

	@Test
	void noPictureForASecondIsAFreezeCountedFromTheLastPicture() {
		look(0, 0, true);
		look(5000, 4990, true);
		assertEquals(Change.NOTHING, look(5900, 5000, true));
		assertEquals(Change.STARTED, look(6150, 5000, true));
		assertEquals(5000, detector.spell.startMs());
		assertEquals(Change.GOING_ON, look(9000, 5000, true));
		assertEquals(Change.GOING_ON, look(9250, 9240, true)); // back, but wait if it lasts
		assertTrue(detector.spell.isCalmingDown());
		assertEquals(Change.ENDED, look(10_250, 10_240, true));
		assertEquals(4250, detector.spell.durationMs(99_999));
		assertEquals(4000, detector.longestGapMs());
		assertEquals(80, detector.ticksInLongest());
		assertEquals(7, detector.framesInLongest());
	}

	@Test
	void aStutteringPictureIsOneFreezeWithItsLongestGap() {
		look(0, 0, true);
		int started = 0;
		int ended = 0;
		for (long t = 250; t <= 20_000; t += 250) {
			// One picture every 1.5 s up to 9 s, then all is well.
			Change c = look(t, t <= 9000 ? t / 1500 * 1500 : t, true);
			started += c == Change.STARTED ? 1 : 0;
			ended += c == Change.ENDED ? 1 : 0;
		}
		assertEquals(1, started);
		assertEquals(1, ended);
		assertEquals(1250, detector.longestGapMs());
	}

	@Test
	void loadingAndMinimisedTimeDoesNotCount() {
		assertEquals(Change.NOTHING, look(0, 0, false));
		assertEquals(Change.NOTHING, look(20_000, 0, false));
		assertEquals(Change.NOTHING, look(20_250, 0, true)); // just back, no picture yet
		assertEquals(Change.STARTED, look(21_300, 0, true));
		assertEquals(20_250, detector.spell.startMs());
	}

	@Test
	void leavingTheWorldEndsTheFreeze() {
		look(0, 0, true);
		assertEquals(Change.STARTED, look(1500, 0, true));
		assertEquals(Change.GAVE_UP, look(3000, 0, false));
		assertEquals(3000, detector.spell.durationMs(50_000));
		assertEquals(Change.NOTHING, look(3250, 0, false));
	}

	@Test
	void verdictsNameTheKindOfFreeze() {
		assertTrue(FreezeWatch.verdict(false, 200, 300, 10_000).contains("game ran on"));
		assertTrue(FreezeWatch.verdict(false, 1, 0, 4_000).contains("whole game stood still"));
		assertTrue(FreezeWatch.verdict(false, 10, 0, 1_000).contains("one single frame"));
		assertTrue(FreezeWatch.verdict(true, 1, 0, 9_000).contains("not responding"));
	}

	@Test
	void aLateWatcherDoesNotAccuseTheGame() {
		assertTrue(FreezeWatch.lateWords(13_800, 276).startsWith("Only this watch"));
		assertTrue(FreezeWatch.lateWords(3_000, 1).startsWith("Everything in this game"));
	}
}
