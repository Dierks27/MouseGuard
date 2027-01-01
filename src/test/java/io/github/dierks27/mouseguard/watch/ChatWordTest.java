package io.github.dierks27.mouseguard.watch;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;

class ChatWordTest {
	@Test
	void theWordAloneCountsInAnySpelling() {
		for (String s : new String[] {"freeze", "Freeze", "FROZEN", " freeze ", "freeze!!", "...frozen?", "freezes", "freezing.", "froze", "\"freeze\"",
				"\u00a7cfreeze", "\u00a0freeze\u200b", "freeze !"}) {
			assertEquals(ChatWord.FREEZE, ChatWord.inMessage(s), s);
			assertEquals(ChatWord.FREEZE, ChatWord.inServerLine(s), s);
		}
		for (String s : new String[] {"back", "Back!", "unfrozen", "is back", "Is  back."}) {
			assertEquals(ChatWord.BACK, ChatWord.inMessage(s), s);
		}
	}

	@Test
	void sentencesNeverCount() {
		for (String s : new String[] {"", " ", "!?", "don't freeze", "come back", "back to the castle", "freeze tag", "freeze frame?", "i'm back", "not frozen",
				"freezer", "f r e e z e", "freeze, back", "look: freeze", "x".repeat(500)}) {
			assertNull(ChatWord.inMessage(s), s);
		}
		assertNull(ChatWord.inMessage(null));
		assertNull(ChatWord.inServerLine(null));
	}

	@Test
	void aNameInFrontIsFineInAServerLine() {
		for (String s : new String[] {"<SomeName> freeze", "[Player] SomeName: freeze", "SomeName \u00bb freeze", "SomeName: Freeze!", "SomeName > freeze",
				"[12:30] [Player] SomeName: freeze", "12:30 SomeName: freeze", "\u00a77[\u00a7aPlayer\u00a77] \u00a7fSomeName\u00a77: \u00a7ffrozen",
				"[World] <SomeName> freeze", "<[Player] SomeName>: freeze", "[Player] [SomeName] \u00bb freeze", "SomeName [Player]: freeze", "Player SomeName >> freeze",
				".Some_Name - freeze", "\u2b50 SomeName: freeze", "SomeName:freeze"}) {
			assertEquals(ChatWord.FREEZE, ChatWord.inServerLine(s), s);
		}
		assertEquals(ChatWord.BACK, ChatWord.inServerLine("[Player] SomeName: is back"));
	}

	@Test
	void otherServerLinesNeverCount() {
		for (String s : new String[] {"<SomeName> don't freeze", "[Player] SomeName: come back", "SomeName: she said: freeze", "SomeName: look - freeze",
				"<SomeName> look: freeze", "SomeName froze to death", "SomeName is back", "Hey, listen: freeze", "Now everybody shout it: freeze",
				"\u00bb Back", "< Back", ": freeze", "<> freeze", "<SomeName", "[Player SomeName: don't freeze", "SomeName freeze", "SomeName:", "[Player]",
				"SomeName:" + " ".repeat(400) + "freeze"}) {
			assertNull(ChatWord.inServerLine(s), s);
		}
	}
}
