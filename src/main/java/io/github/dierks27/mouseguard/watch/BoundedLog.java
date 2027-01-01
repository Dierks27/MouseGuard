package io.github.dierks27.mouseguard.watch;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Arrays;

/** A text file that never grows past a limit: when it would, the older half is dropped at a line break. */
public final class BoundedLog {
	private static final String CUT_NOTE = "(older lines were dropped to keep this file small)\n";

	private final Path file;
	private final int maxBytes;

	public BoundedLog(Path file, int maxBytes) {
		this.file = file;
		this.maxBytes = maxBytes;
	}

	public void append(String text) throws IOException {
		byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
		if (bytes.length > maxBytes / 2) {
			bytes = Arrays.copyOf(bytes, maxBytes / 2);
		}
		Files.createDirectories(file.toAbsolutePath().getParent());
		long size = Files.exists(file) ? Files.size(file) : 0;
		if (size + bytes.length > maxBytes) {
			dropOlderHalf();
		}
		Files.write(file, bytes, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
	}

	private void dropOlderHalf() throws IOException {
		byte[] old = Files.readAllBytes(file);
		int keep = Math.max(0, maxBytes / 2 - CUT_NOTE.length());
		int from = Math.max(0, old.length - keep);
		while (from > 0 && from < old.length && old[from - 1] != '\n') {
			from++;
		}
		byte[] note = CUT_NOTE.getBytes(StandardCharsets.UTF_8);
		byte[] out = new byte[note.length + old.length - from];
		System.arraycopy(note, 0, out, 0, note.length);
		System.arraycopy(old, from, out, note.length, old.length - from);
		Files.write(file, out);
	}
}
