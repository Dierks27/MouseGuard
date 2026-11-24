package io.github.dierks27.mouseguard;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class MouseGuardConfigTest {
	@Test
	void defaultsAreOnWithoutDebug() {
		assertEquals(new MouseGuardConfig(true, false), MouseGuardConfig.DEFAULTS);
	}

	@Test
	void parsesBothFields() {
		assertEquals(new MouseGuardConfig(false, true), MouseGuardConfig.parse("{\"enabled\": false, \"debug\": true}"));
	}

	@Test
	void missingOrWrongTypedFieldsUseDefaults() {
		assertEquals(MouseGuardConfig.DEFAULTS, MouseGuardConfig.parse("{}"));
		assertEquals(new MouseGuardConfig(true, true), MouseGuardConfig.parse("{\"debug\": true}"));
		assertEquals(MouseGuardConfig.DEFAULTS, MouseGuardConfig.parse("{\"enabled\": \"no\", \"debug\": 1}"));
	}

	@Test
	void roundTrips() {
		for (boolean e : new boolean[] {true, false}) {
			for (boolean d : new boolean[] {true, false}) {
				MouseGuardConfig c = new MouseGuardConfig(e, d);
				assertEquals(c, MouseGuardConfig.parse(c.toJson()));
			}
		}
	}

	@Test
	void rejectsNonObjects() {
		assertThrows(IllegalArgumentException.class, () -> MouseGuardConfig.parse("[]"));
		assertThrows(IllegalArgumentException.class, () -> MouseGuardConfig.parse("{ not json"));
		assertThrows(IllegalArgumentException.class, () -> MouseGuardConfig.parse(""));
	}

	@Test
	void loadWritesDefaultsWhenMissing(@TempDir Path dir) throws IOException {
		Path file = dir.resolve("config").resolve("mouse-guard.json");
		assertEquals(MouseGuardConfig.DEFAULTS, MouseGuard.loadConfig(file));
		assertEquals(MouseGuardConfig.DEFAULTS, MouseGuardConfig.parse(Files.readString(file)));
	}

	@Test
	void loadKeepsBrokenFileAndUsesDefaults(@TempDir Path dir) throws IOException {
		Path file = dir.resolve("mouse-guard.json");
		Files.writeString(file, "{ enabled: fals", StandardCharsets.UTF_8);
		assertEquals(MouseGuardConfig.DEFAULTS, MouseGuard.loadConfig(file));
		assertEquals("{ enabled: fals", Files.readString(file), "a broken file is not overwritten");
	}

	@Test
	void loadReadsDisabled(@TempDir Path dir) throws IOException {
		Path file = dir.resolve("mouse-guard.json");
		Files.writeString(file, "{\"enabled\": false}", StandardCharsets.UTF_8);
		assertEquals(new MouseGuardConfig(false, false), MouseGuard.loadConfig(file));
	}
}
