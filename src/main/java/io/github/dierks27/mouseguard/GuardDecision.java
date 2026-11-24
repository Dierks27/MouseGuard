package io.github.dierks27.mouseguard;

/**
 * The focus/guard decisions, kept free of Minecraft and SDL calls so they can be unit tested.
 */
public final class GuardDecision {
	/** {@code SDL_WINDOW_INPUT_FOCUS} from SDL3's {@code SDL_WindowFlags}. A unit test checks it against LWJGL. */
	public static final long SDL_WINDOW_INPUT_FOCUS = 0x0000000000000200L;

	private GuardDecision() {
	}

	/** Whether SDL says the window has keyboard (input) focus. */
	public static boolean hasInputFocus(long sdlWindowFlags) {
		return (sdlWindowFlags & SDL_WINDOW_INPUT_FOCUS) != 0;
	}

	/**
	 * Whether this game's window counts as focused. Both sources must agree:
	 * <ul>
	 *     <li>{@code minecraftFocused}: Minecraft's own flag ({@code Window.isFocused()}), updated in event order.
	 *     It starts as {@code true}, even if Windows never actually gave the window focus.</li>
	 *     <li>the SDL window flags: what SDL currently knows about focus.</li>
	 * </ul>
	 * If either says "not focused", we treat the window as not focused. Being wrong in that direction only
	 * means a cursor change is deferred until the window really gets focus.
	 */
	public static boolean isFocused(boolean minecraftFocused, long sdlWindowFlags) {
		return minecraftFocused && hasInputFocus(sdlWindowFlags);
	}

	/** Whether a real cursor change (warp, relative mouse mode) must be skipped. */
	public static boolean shouldBlockCursor(boolean enabled, boolean focused) {
		return enabled && !focused;
	}

	/** Whether a real mouse motion or wheel event must be dropped. */
	public static boolean shouldDropMotionOrScroll(boolean enabled, boolean focused) {
		return enabled && !focused;
	}

	/**
	 * Whether a real mouse button event must be dropped.
	 * <p>
	 * Presses are dropped while unfocused. A release is still let through while unfocused if we let its
	 * press through earlier; otherwise the game would think the button is still held.
	 *
	 * @param pressForwarded whether we forwarded the matching press of this button and have not yet forwarded its release
	 */
	public static boolean shouldDropButton(boolean enabled, boolean focused, boolean pressed, boolean pressForwarded) {
		if (!enabled || focused) {
			return false;
		}
		return pressed || !pressForwarded;
	}
}
