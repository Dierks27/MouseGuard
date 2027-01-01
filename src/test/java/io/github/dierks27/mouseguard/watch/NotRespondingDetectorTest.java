package io.github.dierks27.mouseguard.watch;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.github.dierks27.mouseguard.watch.Spell.Change;
import org.junit.jupiter.api.Test;

class NotRespondingDetectorTest {
	private final NotRespondingDetector detector = new NotRespondingDetector();

	@Test
	void aRunningGameHeldForDead() {
		assertEquals(Change.NOTHING, detector.update(0, true, false, 10));
		assertEquals(Change.NOTHING, detector.update(250, true, true, 10));
		assertEquals(Change.NOTHING, detector.update(500, true, true, 10));
		assertEquals(Change.STARTED, detector.update(750, true, true, 10));
		assertEquals(250, detector.spell.startMs());
		assertEquals(Change.GOING_ON, detector.update(3000, true, true, 1500)); // a hitch in between ends nothing
		assertEquals(Change.GOING_ON, detector.update(4000, true, false, 10));
		assertEquals(Change.ENDED, detector.update(5000, true, false, 10));
		assertEquals(3750, detector.spell.durationMs(9999));
		assertEquals(1500, detector.longestGapMs());
	}

	@Test
	void aGameThatReallyStandsStillIsNotOurBusiness() {
		for (long t = 0; t < 20_000; t += 250) {
			assertEquals(Change.NOTHING, detector.update(t, true, t > 5000, t + 1000));
		}
		// Back again; the sign is still up for a blink.
		assertEquals(Change.NOTHING, detector.update(20_000, true, true, 10));
		assertEquals(Change.NOTHING, detector.update(20_250, true, false, 10));
		// Another short sign later doesn't add up with the first.
		assertEquals(Change.NOTHING, detector.update(20_750, true, true, 10));
	}
}
