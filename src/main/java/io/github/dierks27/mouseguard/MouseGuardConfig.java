package io.github.dierks27.mouseguard;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

/**
 * {@code config/mouse-guard.json}.
 *
 * @param enabled turn the whole mod on or off
 * @param debug   log every blocked cursor call (with a short stack trace) and a summary of dropped mouse input
 */
public record MouseGuardConfig(boolean enabled, boolean debug) {
	public static final MouseGuardConfig DEFAULTS = new MouseGuardConfig(true, false);

	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

	/**
	 * Parse the JSON text. Missing fields take their default values.
	 *
	 * @throws IllegalArgumentException if the text is not a JSON object
	 */
	public static MouseGuardConfig parse(String json) {
		JsonElement root;
		try {
			root = JsonParser.parseString(json);
		} catch (RuntimeException e) {
			throw new IllegalArgumentException("Not valid JSON: " + e.getMessage(), e);
		}
		if (root == null || !root.isJsonObject()) {
			throw new IllegalArgumentException("Expected a JSON object like {\"enabled\": true, \"debug\": false}");
		}
		JsonObject obj = root.getAsJsonObject();
		return new MouseGuardConfig(
				readBoolean(obj, "enabled", DEFAULTS.enabled()),
				readBoolean(obj, "debug", DEFAULTS.debug()));
	}

	private static boolean readBoolean(JsonObject obj, String key, boolean fallback) {
		JsonElement value = obj.get(key);
		if (value == null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isBoolean()) {
			return fallback;
		}
		return value.getAsBoolean();
	}

	public String toJson() {
		JsonObject obj = new JsonObject();
		obj.addProperty("enabled", enabled);
		obj.addProperty("debug", debug);
		return GSON.toJson(obj) + System.lineSeparator();
	}
}
