package io.github.dierks27.mouseguard.watch;

import java.util.Locale;
import java.util.Set;

/**
 * The two words another player can write into the chat to tell us what they see: that our picture stands still, or that it
 * is back. Only a message that is nothing but the word counts. Pure.
 */
enum ChatWord {
	FREEZE("the picture stands still", Set.of("freeze", "freezes", "freezing", "froze", "frozen")),
	BACK("the picture is back", Set.of("back", "is back", "unfrozen"));

	/** No name and prefix are longer; anything beyond is not our word. */
	static final int MAX_CHARS = 200;
	private static final int MAX_NAME_WORDS = 2;
	private static final String AROUND = ".!?\u2026\"'\u201c\u201d";
	private static final String SEPARATORS = ":>\u00bb\u203a\u2192\u279c\u27a4\u25b6";
	private static final String OPENING = "[({";
	private static final String CLOSING = "])}";

	final String meaning;
	private final Set<String> spellings;

	ChatWord(String meaning, Set<String> spellings) {
		this.meaning = meaning;
		this.spellings = spellings;
	}

	/** What a player typed, without any name: the word, or {@code null}. Dots, {@code ! ?} and quotation marks around it don't matter. */
	static ChatWord inMessage(String message) {
		if (message == null || message.length() > MAX_CHARS) {
			return null;
		}
		String text = plain(message);
		int from = 0;
		int to = text.length();
		while (from < to && isAround(text.charAt(from))) {
			from++;
		}
		while (to > from && isAround(text.charAt(to - 1))) {
			to--;
		}
		text = text.substring(from, to).toLowerCase(Locale.ROOT);
		for (ChatWord word : values()) {
			if (word.spellings.contains(text)) {
				return word;
			}
		}
		return null;
	}

	/**
	 * A line from the server. Plugins may send a player's message that way, with the name in it: {@code "<Name> freeze"},
	 * {@code "[Rank] Name: freeze"}, {@code "Name » freeze"}. Then the word must be all that follows the name.
	 */
	static ChatWord inServerLine(String line) {
		if (line == null || line.length() > MAX_CHARS) {
			return null;
		}
		ChatWord alone = inMessage(line);
		return alone != null ? alone : inMessage(afterName(plain(line)));
	}

	/** What follows the first separator, if what stands before it can be a name; otherwise {@code null}. */
	private static String afterName(String line) {
		int start = skipBrackets(line, 0);
		if (start < line.length() && line.charAt(start) == '<') {
			int end = line.indexOf('>', start);
			return end > start + 1 ? skipSeparators(line, end + 1) : null;
		}
		int nameWords = 0;
		boolean inWord = false;
		for (int i = start; i < line.length(); i++) {
			char c = line.charAt(i);
			if (isSeparator(line, i)) {
				return nameWords > 0 || start > 0 ? skipSeparators(line, i) : null;
			}
			if (c == ' ') {
				if (inWord && ",.!?".indexOf(line.charAt(i - 1)) >= 0) {
					return null; // A sentence, not a name.
				}
				inWord = false;
			} else if (!inWord) {
				int next = skipBrackets(line, i);
				if (next > i) {
					i = next - 1; // A title behind the name.
				} else {
					inWord = true;
					if (Character.isLetterOrDigit(c) || c == '_' || c == '.' || c == '*' || c == '~') {
						nameWords++;
					}
					if (nameWords > MAX_NAME_WORDS) {
						return null;
					}
				}
			}
		}
		return null;
	}

	private static boolean isSeparator(String line, int i) {
		char c = line.charAt(i);
		if (c == '-' || c == '\u2013') {
			return i > 0 && line.charAt(i - 1) == ' ' && i + 1 < line.length() && line.charAt(i + 1) == ' ';
		}
		if (c == ':' && i > 0 && i + 1 < line.length() && Character.isDigit(line.charAt(i - 1)) && Character.isDigit(line.charAt(i + 1))) {
			return false; // A time of day.
		}
		return SEPARATORS.indexOf(c) >= 0;
	}

	private static String skipSeparators(String line, int i) {
		while (i < line.length() && (line.charAt(i) == ' ' || isSeparator(line, i))) {
			i++;
		}
		return line.substring(i);
	}

	/** Skips {@code [Rank] (World) {Team} } and returns where the rest begins. */
	private static int skipBrackets(String line, int i) {
		while (i < line.length()) {
			int kind = OPENING.indexOf(line.charAt(i));
			int end = kind < 0 ? -1 : line.indexOf(CLOSING.charAt(kind), i);
			if (end < 0) {
				break;
			}
			i = end + 1;
			while (i < line.length() && line.charAt(i) == ' ') {
				i++;
			}
		}
		return i;
	}

	/** Without colour codes and invisible characters, and with single plain spaces. */
	private static String plain(String text) {
		StringBuilder out = new StringBuilder(text.length());
		for (int i = 0; i < text.length(); i++) {
			char c = text.charAt(i);
			if (c == '\u00a7') {
				i++;
			} else if (Character.isWhitespace(c) || Character.isSpaceChar(c)) {
				if (!out.isEmpty() && out.charAt(out.length() - 1) != ' ') {
					out.append(' ');
				}
			} else if (Character.getType(c) != Character.FORMAT && !Character.isISOControl(c)) {
				out.append(c);
			}
		}
		return out.toString().strip();
	}

	private static boolean isAround(char c) {
		return c == ' ' || AROUND.indexOf(c) >= 0;
	}
}
