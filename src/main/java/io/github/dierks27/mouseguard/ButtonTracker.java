package io.github.dierks27.mouseguard;

import java.util.BitSet;

/**
 * Remembers which real mouse buttons we let a press through for, so the matching release is never dropped.
 * Only touched from the render thread (where SDL events are polled).
 */
public final class ButtonTracker {
	private final BitSet forwarded = new BitSet();

	/**
	 * Decide whether to drop a button event and update the tracking.
	 *
	 * @return {@code true} if the event must be dropped
	 */
	public boolean onButton(boolean enabled, boolean focused, int button, boolean pressed) {
		int index = Math.max(0, button);
		boolean drop = GuardDecision.shouldDropButton(enabled, focused, pressed, forwarded.get(index));
		if (!drop) {
			forwarded.set(index, pressed);
		}
		return drop;
	}

	public boolean isForwardedDown(int button) {
		return forwarded.get(Math.max(0, button));
	}
}
