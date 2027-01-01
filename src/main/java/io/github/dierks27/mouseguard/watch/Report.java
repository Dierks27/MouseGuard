package io.github.dierks27.mouseguard.watch;

/** Where the watch leaves what it found. Every method returns at once. */
interface Report {
	void write(String text);

	/** The text, and below it a line about memory and load. */
	void writeWithMemory(String text);

	/** One line for the game's own log. */
	void tellGameLog(String line);
}
