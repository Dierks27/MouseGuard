package io.github.dierks27.mouseguard.watch;

import java.util.Locale;

/** Small formatting helpers for the report. */
final class Words {
	private Words() {
	}

	static String seconds(long ms) {
		return String.format(Locale.ROOT, "%.1f s", Math.max(0, ms) / 1000.0);
	}

	static String megabytes(long bytes) {
		return bytes < 0 ? "?" : (bytes / (1024 * 1024)) + " MB";
	}

	static String yesNo(Boolean value) {
		return value == null ? "unknown" : value ? "yes" : "no";
	}
}
