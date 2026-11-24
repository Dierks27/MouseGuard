package io.github.dierks27.mouseguard;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class ButtonTrackerTest {
	private static final int LEFT = 1;
	private static final int RIGHT = 3;

	@Test
	void unfocusedClicksAreDropped() {
		ButtonTracker t = new ButtonTracker();
		assertTrue(t.onButton(true, false, LEFT, true));
		assertTrue(t.onButton(true, false, LEFT, false));
		assertFalse(t.isForwardedDown(LEFT));
	}

	@Test
	void releaseAfterLosingFocusStillReachesGame() {
		ButtonTracker t = new ButtonTracker();
		assertFalse(t.onButton(true, true, LEFT, true), "press while focused goes through");
		assertTrue(t.isForwardedDown(LEFT));
		// focus lost while the button is held
		assertFalse(t.onButton(true, false, LEFT, false), "release must go through so the button isn't stuck");
		assertFalse(t.isForwardedDown(LEFT));
		// a second stray release is dropped
		assertTrue(t.onButton(true, false, LEFT, false));
	}

	@Test
	void buttonsAreTrackedSeparately() {
		ButtonTracker t = new ButtonTracker();
		assertFalse(t.onButton(true, true, RIGHT, true));
		assertTrue(t.onButton(true, false, LEFT, false), "left was never forwarded");
		assertFalse(t.onButton(true, false, RIGHT, false), "right was forwarded");
	}

	@Test
	void focusedBehavesLikeVanilla() {
		ButtonTracker t = new ButtonTracker();
		assertFalse(t.onButton(true, true, LEFT, true));
		assertFalse(t.onButton(true, true, LEFT, false));
		assertFalse(t.onButton(true, true, LEFT, false), "focused: even stray releases pass, like vanilla");
	}

	@Test
	void disabledBehavesLikeVanilla() {
		ButtonTracker t = new ButtonTracker();
		assertFalse(t.onButton(false, false, LEFT, true));
		assertFalse(t.onButton(false, false, LEFT, false));
	}
}
