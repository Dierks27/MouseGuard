package io.github.dierks27.mouseguard.watch;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Plays whole evenings to the watch in made-up time and reads what it would have written. */
class FreezeWatchTest {
	private final List<String> file = new ArrayList<>();
	private final List<String> gameLog = new ArrayList<>();
	private final Windows windows = new Windows();
	private final Report report = new Report() {
		@Override
		public void write(String text) {
			file.add(text);
		}

		@Override
		public void writeWithMemory(String text) {
			file.add(text);
		}

		@Override
		public void tellGameLog(String line) {
			gameLog.add(line);
		}
	};
	private final FreezeWatch watch = new FreezeWatch(true, true, windows, report, () -> "HEADING\n", () -> true);
	private long now = 1_000_000;

	private static final class Windows implements Desktop {
		private long handle;
		private boolean hung;
		private int nudges;

		@Override
		public void setWindow(long handle) {
			this.handle = handle;
		}

		@Override
		public boolean hasWindow() {
			return handle != 0;
		}

		@Override
		public Boolean isNotResponding() {
			return hung;
		}

		@Override
		public Boolean isMinimised() {
			return false;
		}

		@Override
		public Boolean isVisible() {
			return true;
		}

		@Override
		public Boolean isInFront() {
			return false;
		}

		@Override
		public Boolean isCoveredByGhost() {
			return false;
		}

		@Override
		public boolean nudge() {
			nudges++;
			return true;
		}
	}

	@BeforeEach
	void aGameInAWorld() {
		GamePulse.snapshot = new GamePulse.Snapshot(true, false, false, false, false, 0, "none", 60, "NONE", false);
		GamePulse.introduced = true;
		GamePulse.windowHandle = -12345;
		GamePulse.renderThread = null;
		GamePulse.pictures = 1;
		GamePulse.frames = 1;
		GamePulse.ticks = 1;
		picture();
		look(250, true, true);
		file.clear();
	}

	private void picture() {
		GamePulse.lastPictureMs = GamePulse.lastFrameMs = GamePulse.lastTickMs = now - 5;
		GamePulse.ticksAtLastPicture = GamePulse.ticks;
		GamePulse.framesAtLastPicture = GamePulse.frames;
	}

	/** Lets {@code ms} pass and the watch look four times a second. */
	private void look(long ms, boolean ticking, boolean drawing) {
		for (long t = 0; t < ms; t += 250) {
			now += 250;
			if (ticking) {
				GamePulse.ticks += 5;
				GamePulse.lastEventPollMs = now;
			}
			if (drawing) {
				GamePulse.pictures += 15;
				GamePulse.frames += 15;
				picture();
			}
			watch.nudge(now);
			watch.look(now, 0, 5);
		}
	}

	private String text() {
		return String.join("", file);
	}

	private long count(String what) {
		return file.stream().filter(s -> s.contains(what)).count();
	}

	@Test
	void halfAnHourHeldForDeadWithOneHitchKeepsTheTwoApart() {
		windows.hung = true;
		look(10 * 60_000, true, true);
		look(1500, false, false);
		look(20 * 60_000 - 1500, true, true);
		windows.hung = false;
		look(3000, true, true);

		assertEquals(1, count("NOT RESPONDING 1 begins"));
		assertEquals(1, count("NOT RESPONDING 1 over: 1800.0 s, the game kept drawing, except for 1."));
		assertEquals(1, count("FREEZE 1 begins"));
		assertTrue(text().contains("FREEZE 1 over: 1."), text());
		assertTrue(text().contains("the whole game stood still"));
		assertFalse(text().contains("no new picture was shown"));
		assertTrue(count("in the last") >= 28, text());
		assertEquals(0, count("all well"));
	}

	@Test
	void flickeringCostsALineAMinuteAndLeavesTheReportsForARealFreeze() {
		for (int i = 0; i < 600; i++) {
			windows.hung = true;
			look(2000, true, true);
			windows.hung = false;
			look(4000, true, true);
		}
		assertEquals(3, count("NOT RESPONDING 1 begins") + count("NOT RESPONDING 2 begins") + count("NOT RESPONDING 3 begins"));
		assertEquals(3, count(" begins: "));
		assertTrue(count("in the last") >= 55 && count("in the last") <= 61, "" + count("in the last"));
		assertTrue(text().contains("10 times, 20.0 s in all, longest so far 2.0 s"), text());
		assertTrue(text().length() < 30_000);
		assertEquals(3, gameLog.size());

		file.clear();
		look(8000, false, false);
		look(3000, true, true);
		assertTrue(text().contains("FREEZE 1 begins"));
		assertTrue(text().contains("  game says: "));
		assertTrue(text().contains("the whole game stood still"));
	}

	@Test
	void aLongFreezeIsDescribedEvenAfterManyShortOnes() {
		for (int i = 0; i < 60; i++) {
			look(1500, false, false);
			look(5000, true, true);
		}
		file.clear();
		look(3000, false, false);
		assertEquals("", text());
		look(5000, false, false);
		look(3000, true, true);
		assertEquals(1, count("FREEZE 61 begins: no new picture for 5."));
		assertEquals(1, count("FREEZE 61 over"));
	}

	@Test
	void aGameLogLineSaysWhichOfTheTwoItWas() {
		windows.hung = true;
		look(5000, true, true);
		windows.hung = false;
		look(2000, true, true);
		assertTrue(gameLog.getFirst().startsWith("Windows called the window"), gameLog.toString());
		look(3000, true, false);
		look(2000, true, true);
		assertTrue(gameLog.getLast().startsWith("The picture stood still"), gameLog.toString());
	}

	@Test
	void picturesThatCannotBeCountedAreNoEndlessFreeze() {
		GamePulse.pictures = 0;
		GamePulse.lastPictureMs = 0;
		for (int i = 0; i < 400; i++) {
			now += 250;
			GamePulse.ticks += 5;
			GamePulse.frames += 15;
			GamePulse.lastFrameMs = GamePulse.lastTickMs = now;
			watch.look(now, 0, 5);
		}
		assertEquals("", text());
		look(4000, false, false);
		assertEquals(1, count("FREEZE 1 begins"));
		GamePulse.pictures = 1;
		look(2000, true, true);
		assertTrue(text().contains("the whole game stood still"), text());
	}

	@Test
	void aNegativeWindowHandleIsAWindow() {
		assertEquals(-12345, windows.handle);
		int before = windows.nudges;
		look(10_000, true, true);
		assertEquals(10, windows.nudges - before);
		windows.hung = true;
		look(10_000, true, true);
		assertEquals(50, windows.nudges - before);
		look(10_000, false, false); // the game doesn't fetch its messages: don't pile them up
		assertTrue(windows.nudges - before <= 58);
	}

	@Test
	void fiveGoodMinutesAreAllWell() {
		look(6 * 60_000, true, true);
		assertEquals(1, count("all well for 5 min: 60 pictures/s"), text());
	}
}
