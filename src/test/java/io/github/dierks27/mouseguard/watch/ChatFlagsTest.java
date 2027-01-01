package io.github.dierks27.mouseguard.watch;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;

class ChatFlagsTest {
	private static final LocalDateTime CLOCK = LocalDateTime.of(2027, 1, 1, 12, 0);

	private final ChatFlags flags = new ChatFlags();

	@Test
	void aLineIsNotedOnceAndItsDelayOnlyIfItWasLong() {
		Object quick = new Object();
		Object slow = new Object();
		flags.arrived(quick, ChatWord.FREEZE, 5000, CLOCK, -1);
		flags.reached(quick, 5020);
		assertEquals(ChatWord.FREEZE, flags.next().flag().word());
		assertNull(flags.next());

		flags.arrived(slow, ChatWord.BACK, 9000, CLOCK, -1);
		assertEquals(-1, flags.next().heldUpMs());
		flags.reached(new Object(), 15_000);
		assertNull(flags.next());
		flags.reached(slow, 16_000);
		assertEquals(7000, flags.next().heldUpMs());
		flags.reached(slow, 17_000);
		assertNull(flags.next());
	}

	@Test
	void nobodyCanFillTheFile() {
		flags.arrived(new Object(), ChatWord.FREEZE, 1000, CLOCK, -1);
		flags.arrived(new Object(), ChatWord.FREEZE, 1900, CLOCK, -1);
		flags.arrived(new Object(), ChatWord.BACK, 1950, CLOCK, -1);
		flags.arrived(new Object(), ChatWord.FREEZE, 2000, CLOCK, -1);
		assertEquals(1, flags.next().flag().number());
		assertEquals(ChatWord.BACK, flags.next().flag().word());
		assertEquals(3, flags.next().flag().number());
		assertNull(flags.next());

		int more = 0;
		for (int i = 0; i < 500; i++) {
			flags.arrived(new Object(), ChatWord.FREEZE, 10_000 + i * 2000L, CLOCK, -1);
			more += flags.next() != null ? 1 : 0;
		}
		assertEquals(ChatFlags.MAX_FLAGS - 3, more);
	}
}
