package io.github.dierks27.mouseguard.watch;

/** What the watch wants to know from the system about the game's window. {@code null} means "unknown". */
interface Desktop {
	void setWindow(long handle);

	boolean hasWindow();

	/** Whether the system holds our window for "not responding". */
	Boolean isNotResponding();

	Boolean isMinimised();

	Boolean isVisible();

	Boolean isInFront();

	/** Whether a still copy of the window lies over it. */
	Boolean isCoveredByGhost();

	/** Sends our own window an empty message and returns at once. */
	boolean nudge();
}
