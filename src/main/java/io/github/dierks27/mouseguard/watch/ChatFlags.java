package io.github.dierks27.mouseguard.watch;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;

/**
 * The flags on their way from the chat to {@link FreezeWatch}. The network thread puts them in the moment the line
 * arrives, so a game that stands still doesn't hold them up. Nothing here keeps who wrote the line or what else it says.
 */
final class ChatFlags {
	static final int MAX_FLAGS = 100;
	private static final long APART_MS = 1000;
	private static final long LATE_MS = 1000;

	/**
	 * @param atMs        when the line arrived, steady clock
	 * @param clock       the same as time of day
	 * @param onItsWayMs  how long ago it was written, by the writer's clock; -1 if the line doesn't say
	 */
	record Flag(int number, ChatWord word, long atMs, LocalDateTime clock, long onItsWayMs) {
	}

	/** Something for the file: a new flag, or ({@code heldUpMs} >= 0) that the game itself only now got to the line. */
	record News(Flag flag, long heldUpMs) {
	}

	/** @param packet only compared, never looked into; forgotten once the game has got to it */
	private record Waiting(Object packet, Flag flag) {
	}

	private final Queue<News> news = new ConcurrentLinkedQueue<>();
	private final List<Waiting> waiting = new ArrayList<>();
	private final long[] lastMs = new long[ChatWord.values().length];
	private int flags;

	/** Network thread: a line with the word has arrived. At most one a second of each word, and a hundred until the game restarts. */
	synchronized void arrived(Object packet, ChatWord word, long nowMs, LocalDateTime clock, long onItsWayMs) {
		int kind = word.ordinal();
		if (flags >= MAX_FLAGS || lastMs[kind] != 0 && nowMs - lastMs[kind] < APART_MS) {
			return;
		}
		lastMs[kind] = nowMs;
		Flag flag = new Flag(++flags, word, nowMs, clock, onItsWayMs);
		waiting.add(new Waiting(packet, flag));
		news.add(new News(flag, -1));
	}

	/** Main thread: the game has got to this chat line. */
	synchronized void reached(Object packet, long nowMs) {
		for (Iterator<Waiting> it = waiting.iterator(); it.hasNext();) {
			Waiting one = it.next();
			if (one.packet == packet) {
				it.remove();
				if (nowMs - one.flag.atMs > LATE_MS) {
					news.add(new News(one.flag, nowMs - one.flag.atMs));
				}
				return;
			}
		}
	}

	/** The watch's thread: the next thing to write down, or {@code null}. Never waits. */
	News next() {
		return news.poll();
	}
}
