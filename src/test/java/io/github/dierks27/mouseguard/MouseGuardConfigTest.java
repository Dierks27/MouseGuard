package io.github.dierks27.mouseguard;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class MouseGuardConfigTest {
	@Test
	void defaultsAreOnExceptDebugAndTheIdleLimit() {
		assertEquals(new MouseGuardConfig(true, false, true, true, true, false, true, true), MouseGuardConfig.DEFAULTS);
	}

	/** The defaults with the two switches of 1.0.0 set. */
	private static MouseGuardConfig config(boolean enabled, boolean debug) {
		return new MouseGuardConfig(enabled, debug, true, true, true, false, true, true);
	}

	@Test
	void parsesBothFields() {
		assertEquals(config(false, true), MouseGuardConfig.parse("{\"enabled\": false, \"debug\": true}"));
	}

	@Test
	void missingOrWrongTypedFieldsUseDefaults() {
		assertEquals(MouseGuardConfig.DEFAULTS, MouseGuardConfig.parse("{}"));
		assertEquals(config(true, true), MouseGuardConfig.parse("{\"debug\": true}"));
		assertEquals(MouseGuardConfig.DEFAULTS, MouseGuardConfig.parse("{\"enabled\": \"no\", \"debug\": 1}"));
	}

	@Test
	void roundTrips() {
		for (boolean e : new boolean[] {true, false}) {
			for (boolean d : new boolean[] {true, false}) {
				MouseGuardConfig c = new MouseGuardConfig(e, d, d, e, d, e, d, e);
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
		assertEquals(config(false, false), MouseGuard.loadConfig(file));
	}

	@Test
	void everySwitchIsReadUnderItsOwnName() {
		for (String name : MouseGuardConfig.DEFAULTS.switches().keySet()) {
			boolean flipped = !MouseGuardConfig.DEFAULTS.switches().get(name);
			MouseGuardConfig c = MouseGuardConfig.parse("{\"" + name + "\": " + flipped + "}");
			c.switches().forEach((key, value) ->
					assertEquals(key.equals(name) ? flipped : MouseGuardConfig.DEFAULTS.switches().get(key), value, name + " / " + key));
		}
	}

	@Test
	void oldFileGetsTheNewSwitchesAndKeepsItsOwn(@TempDir Path dir) throws IOException {
		Path file = dir.resolve("mouse-guard.json");
		Files.writeString(file, "{\"enabled\": true, \"debug\": true, \"myNote\": \"keep\"}", StandardCharsets.UTF_8);
		assertEquals(config(true, true), MouseGuard.loadConfig(file));
		String updated = Files.readString(file);
		assertEquals(config(true, true), MouseGuardConfig.parse(updated));
		assertEquals(true, updated.contains("myNote") && updated.contains("freezeWatch"));
		assertNull(MouseGuardConfig.withMissingSwitches(updated), "a complete file is not written again");
	}
}
