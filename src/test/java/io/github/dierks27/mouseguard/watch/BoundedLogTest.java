package io.github.dierks27.mouseguard.watch;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class BoundedLogTest {
	@Test
	void staysUnderItsLimitAndKeepsTheNewestWholeLines(@TempDir Path dir) throws IOException {
		Path file = dir.resolve("logs").resolve("freeze-watch.txt");
		BoundedLog log = new BoundedLog(file, 2000);
		for (int i = 0; i < 500; i++) {
			log.append("line " + i + "\n");
			assertTrue(Files.size(file) <= 2000);
		}
		List<String> lines = Files.readAllLines(file);
		assertEquals("line 499", lines.getLast());
		assertTrue(lines.getFirst().startsWith("(older lines"));
		for (String line : lines.subList(1, lines.size())) {
			assertTrue(line.matches("line \\d+"), line);
		}
	}

	@Test
	void oneHugeTextIsCut(@TempDir Path dir) throws IOException {
		Path file = dir.resolve("f.txt");
		BoundedLog log = new BoundedLog(file, 1000);
		log.append("x".repeat(5000));
		log.append("y".repeat(5000));
		assertTrue(Files.size(file) <= 1000);
	}

	@Test
	void theHeadingSurvivesTheCut(@TempDir Path dir) throws IOException {
		Path file = dir.resolve("f.txt");
		BoundedLog log = new BoundedLog(file, 2000);
		log.setHeading("heading: mods and graphics card\n");
		for (int i = 0; i < 1000; i++) {
			log.append("line " + i + "\n");
			assertTrue(Files.size(file) <= 2000);
		}
		List<String> lines = Files.readAllLines(file);
		assertEquals("heading: mods and graphics card", lines.get(1));
		assertEquals(1, lines.stream().filter(line -> line.startsWith("heading")).count());
		assertEquals("line 999", lines.getLast());
	}
}
