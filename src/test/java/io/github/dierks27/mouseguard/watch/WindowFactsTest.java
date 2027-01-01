package io.github.dierks27.mouseguard.watch;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.lwjgl.sdl.SDLEvents;
import org.lwjgl.sdl.SDLVideo;

class WindowFactsTest {
	@Test
	void numbersMatchSdl() {
		assertEquals(SDLVideo.SDL_WINDOW_OCCLUDED, WindowFacts.FLAG_OCCLUDED);
		assertEquals(SDLVideo.SDL_WINDOW_HIDDEN, WindowFacts.FLAG_HIDDEN);
		assertEquals(SDLVideo.SDL_WINDOW_MINIMIZED, WindowFacts.FLAG_MINIMIZED);
		assertEquals(SDLVideo.SDL_WINDOW_MAXIMIZED, WindowFacts.FLAG_MAXIMIZED);
		assertEquals("focus lost", WindowFacts.eventName(SDLEvents.SDL_EVENT_WINDOW_FOCUS_LOST));
		assertEquals("focus gained", WindowFacts.eventName(SDLEvents.SDL_EVENT_WINDOW_FOCUS_GAINED));
		assertEquals("minimised", WindowFacts.eventName(SDLEvents.SDL_EVENT_WINDOW_MINIMIZED));
		assertEquals("restored", WindowFacts.eventName(SDLEvents.SDL_EVENT_WINDOW_RESTORED));
		assertEquals("covered", WindowFacts.eventName(SDLEvents.SDL_EVENT_WINDOW_OCCLUDED));
		assertEquals("needs repainting", WindowFacts.eventName(SDLEvents.SDL_EVENT_WINDOW_EXPOSED));
		assertEquals("display mode changed", WindowFacts.eventName(SDLEvents.SDL_EVENT_DISPLAY_CURRENT_MODE_CHANGED));
		assertNull(WindowFacts.eventName(SDLEvents.SDL_EVENT_KEY_DOWN));
	}

	@Test
	void flagsInPlainWords() {
		assertEquals("minimised, no focus", WindowFacts.describeFlags(SDLVideo.SDL_WINDOW_MINIMIZED));
		assertEquals("maximised, focus", WindowFacts.describeFlags(SDLVideo.SDL_WINDOW_MAXIMIZED | SDLVideo.SDL_WINDOW_INPUT_FOCUS));
		assertTrue(WindowFacts.isShown(SDLVideo.SDL_WINDOW_INPUT_FOCUS));
		assertFalse(WindowFacts.isShown(SDLVideo.SDL_WINDOW_MINIMIZED));
		assertFalse(WindowFacts.isShown(SDLVideo.SDL_WINDOW_HIDDEN));
	}

	@Test
	void eventRingKeepsTheNewestAndCountsRepeats() {
		EventRing ring = new EventRing(2);
		ring.add(0, "focus gained");
		ring.add(1000, "moved");
		ring.add(2000, "moved");
		ring.add(3000, "focus lost");
		assertEquals(java.util.List.of("moved (2x) 3.0 s ago", "focus lost 2.0 s ago"), ring.describe(5000));
	}
}
