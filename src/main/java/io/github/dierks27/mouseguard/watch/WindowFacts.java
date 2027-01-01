package io.github.dierks27.mouseguard.watch;

import java.util.ArrayList;
import java.util.List;

/** Plain words for SDL's window flags and event numbers. Free of Minecraft and SDL calls; a unit test checks the numbers. */
public final class WindowFacts {
	public static final long FLAG_OCCLUDED = 0x4L;
	public static final long FLAG_HIDDEN = 0x8L;
	public static final long FLAG_MINIMIZED = 0x40L;
	public static final long FLAG_MAXIMIZED = 0x80L;

	private WindowFacts() {
	}

	public static boolean isMinimized(long sdlWindowFlags) {
		return (sdlWindowFlags & FLAG_MINIMIZED) != 0;
	}

	/** Whether SDL itself shows the window to be on the screen: neither minimised nor hidden. */
	public static boolean isShown(long sdlWindowFlags) {
		return (sdlWindowFlags & (FLAG_MINIMIZED | FLAG_HIDDEN)) == 0;
	}

	public static String describeFlags(long flags) {
		List<String> words = new ArrayList<>();
		if ((flags & 0x1L) != 0) {
			words.add("fullscreen");
		}
		if ((flags & FLAG_OCCLUDED) != 0) {
			words.add("covered");
		}
		if ((flags & FLAG_HIDDEN) != 0) {
			words.add("hidden");
		}
		if ((flags & FLAG_MINIMIZED) != 0) {
			words.add("minimised");
		}
		if ((flags & FLAG_MAXIMIZED) != 0) {
			words.add("maximised");
		}
		words.add((flags & 0x200L) != 0 ? "focus" : "no focus");
		if ((flags & 0x400L) != 0) {
			words.add("mouse over it");
		}
		return String.join(", ", words);
	}

	/** The name of a display or window event, or {@code null} for events that are not worth remembering. */
	public static String eventName(int type) {
		return switch (type) {
			case 338 -> "display added";
			case 339 -> "display removed";
			case 342 -> "display mode changed";
			case 514 -> "shown";
			case 515 -> "hidden";
			case 516 -> "needs repainting";
			case 517 -> "moved";
			case 518 -> "resized";
			case 519 -> "picture size changed";
			case 521 -> "minimised";
			case 522 -> "maximised";
			case 523 -> "restored";
			case 524 -> "mouse came in";
			case 525 -> "mouse went out";
			case 526 -> "focus gained";
			case 527 -> "focus lost";
			case 528 -> "close asked";
			case 531 -> "moved to another display";
			case 532 -> "display scale changed";
			case 534 -> "covered";
			case 535 -> "fullscreen on";
			case 536 -> "fullscreen off";
			default -> null;
		};
	}
}
