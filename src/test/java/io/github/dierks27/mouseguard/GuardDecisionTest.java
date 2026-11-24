package io.github.dierks27.mouseguard;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.lwjgl.sdl.SDLVideo;

class GuardDecisionTest {
	private static final long FOCUS = GuardDecision.SDL_WINDOW_INPUT_FOCUS;
	private static final long OTHER_FLAGS = 0x20L /* resizable */ | 0x2L /* OpenGL */;

	@Test
	void inputFocusConstantMatchesLwjgl() {
		assertEquals(SDLVideo.SDL_WINDOW_INPUT_FOCUS, GuardDecision.SDL_WINDOW_INPUT_FOCUS);
	}

	@Test
	void focusedOnlyWhenMinecraftAndSdlBothAgree() {
		assertTrue(GuardDecision.isFocused(true, FOCUS | OTHER_FLAGS));
		assertFalse(GuardDecision.isFocused(true, OTHER_FLAGS), "Minecraft's flag starts true even if never focused");
		assertFalse(GuardDecision.isFocused(false, FOCUS | OTHER_FLAGS), "focus-lost event already processed");
		assertFalse(GuardDecision.isFocused(false, 0));
	}

	@Test
	void cursorBlockedOnlyWhenEnabledAndUnfocused() {
		assertTrue(GuardDecision.shouldBlockCursor(true, false));
		assertFalse(GuardDecision.shouldBlockCursor(true, true), "focused: behave exactly like vanilla");
		assertFalse(GuardDecision.shouldBlockCursor(false, false), "disabled in config: behave exactly like vanilla");
		assertFalse(GuardDecision.shouldBlockCursor(false, true));
	}

	@Test
	void motionAndScrollDroppedOnlyWhenEnabledAndUnfocused() {
		assertTrue(GuardDecision.shouldDropMotionOrScroll(true, false));
		assertFalse(GuardDecision.shouldDropMotionOrScroll(true, true));
		assertFalse(GuardDecision.shouldDropMotionOrScroll(false, false));
	}

	@Test
	void buttonDecisions() {
		// focused or disabled: never dropped
		assertFalse(GuardDecision.shouldDropButton(true, true, true, false));
		assertFalse(GuardDecision.shouldDropButton(true, true, false, false));
		assertFalse(GuardDecision.shouldDropButton(false, false, true, false));
		assertFalse(GuardDecision.shouldDropButton(false, false, false, false));
		// unfocused: presses dropped
		assertTrue(GuardDecision.shouldDropButton(true, false, true, false));
		assertTrue(GuardDecision.shouldDropButton(true, false, true, true));
		// unfocused: release of a press we never forwarded is dropped...
		assertTrue(GuardDecision.shouldDropButton(true, false, false, false));
		// ...but release of a forwarded press goes through, so nothing stays "held"
		assertFalse(GuardDecision.shouldDropButton(true, false, false, true));
	}
}
