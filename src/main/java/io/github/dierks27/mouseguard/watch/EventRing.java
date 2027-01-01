package io.github.dierks27.mouseguard.watch;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

/** The last few things that happened (window events, controllers), with their times. A repeat only updates the last entry. */
public final class EventRing {
	private final int capacity;
	private final Deque<Entry> entries = new ArrayDeque<>();

	public EventRing(int capacity) {
		this.capacity = capacity;
	}

	public synchronized void add(long nowMs, String what) {
		Entry last = entries.peekLast();
		if (last != null && last.what.equals(what)) {
			last.atMs = nowMs;
			last.times++;
			return;
		}
		if (entries.size() == capacity) {
			entries.removeFirst();
		}
		entries.addLast(new Entry(nowMs, what));
	}

	/** Oldest first, e.g. {@code "focus lost 12.3 s ago"}. */
	public synchronized List<String> describe(long nowMs) {
		List<String> out = new ArrayList<>();
		for (Entry e : entries) {
			out.add(e.what + (e.times > 1 ? " (" + e.times + "x)" : "") + " " + Words.seconds(nowMs - e.atMs) + " ago");
		}
		return out;
	}

	private static final class Entry {
		private long atMs;
		private final String what;
		private int times = 1;

		private Entry(long atMs, String what) {
			this.atMs = atMs;
			this.what = what;
		}
	}
}
