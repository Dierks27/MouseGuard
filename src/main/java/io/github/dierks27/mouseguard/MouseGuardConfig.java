package io.github.dierks27.mouseguard;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * {@code config/mouse-guard.json}.
 *
 * @param enabled                  turn the whole mod on or off
 * @param debug                    log every blocked cursor call (with a short stack trace) and a summary of dropped mouse input
 * @param noGhostWindow            Windows only: ask Windows not to lay a still copy over this window when it thinks the game hangs
 * @param stayResponsive           Windows only: send our own window an empty message every second, so Windows sees it answer
 * @param recoverPicture           if the game has lost its window surface and doesn't try again itself, make it try again
 * @param noIdleLimitWithController keep the normal frame rate while a controller is connected, even if nobody presses anything
 * @param freezeWatch              write {@code logs/freeze-watch.txt} when the picture stands still
 * @param chatFlags                let the freeze watch note when somebody writes just "freeze" or "back" into the chat
 */
public record MouseGuardConfig(
		boolean enabled,
		boolean debug,
		boolean noGhostWindow,
		boolean stayResponsive,
		boolean recoverPicture,
		boolean noIdleLimitWithController,
		boolean freezeWatch,
		boolean chatFlags
) {
	public static final MouseGuardConfig DEFAULTS = new MouseGuardConfig(true, false, true, true, true, false, true, true);

	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

	/**
	 * Parse the JSON text. Missing fields take their default values.
	 *
	 * @throws IllegalArgumentException if the text is not a JSON object
	 */
	public static MouseGuardConfig parse(String json) {
		JsonObject obj = parseObject(json);
		return new MouseGuardConfig(
				readBoolean(obj, "enabled", DEFAULTS.enabled()),
				readBoolean(obj, "debug", DEFAULTS.debug()),
				readBoolean(obj, "noGhostWindow", DEFAULTS.noGhostWindow()),
				readBoolean(obj, "stayResponsive", DEFAULTS.stayResponsive()),
				readBoolean(obj, "recoverPicture", DEFAULTS.recoverPicture()),
				readBoolean(obj, "noIdleLimitWithController", DEFAULTS.noIdleLimitWithController()),
				readBoolean(obj, "freezeWatch", DEFAULTS.freezeWatch()),
				readBoolean(obj, "chatFlags", DEFAULTS.chatFlags()));
	}

	/**
	 * The same JSON text with the switches it doesn't have yet added at their defaults (a file written by an older
	 * version), or {@code null} if nothing is missing. Everything already in the file is kept.
	 *
	 * @throws IllegalArgumentException if the text is not a JSON object
	 */
	public static String withMissingSwitches(String json) {
		JsonObject obj = parseObject(json);
		boolean added = false;
		for (Map.Entry<String, Boolean> e : DEFAULTS.switches().entrySet()) {
			if (!obj.has(e.getKey())) {
				obj.addProperty(e.getKey(), e.getValue());
				added = true;
			}
		}
		return added ? GSON.toJson(obj) + System.lineSeparator() : null;
	}

	private static JsonObject parseObject(String json) {
		JsonElement root;
		try {
			root = JsonParser.parseString(json);
		} catch (RuntimeException e) {
			throw new IllegalArgumentException("Not valid JSON: " + e.getMessage(), e);
		}
		if (root == null || !root.isJsonObject()) {
			throw new IllegalArgumentException("Expected a JSON object like {\"enabled\": true, \"debug\": false}");
		}
		return root.getAsJsonObject();
	}

	private static boolean readBoolean(JsonObject obj, String key, boolean fallback) {
		JsonElement value = obj.get(key);
		if (value == null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isBoolean()) {
			return fallback;
		}
		return value.getAsBoolean();
	}

	/** All switches by their name in the file, in file order. */
	public Map<String, Boolean> switches() {
		Map<String, Boolean> map = new LinkedHashMap<>();
		map.put("enabled", enabled);
		map.put("debug", debug);
		map.put("noGhostWindow", noGhostWindow);
		map.put("stayResponsive", stayResponsive);
		map.put("recoverPicture", recoverPicture);
		map.put("noIdleLimitWithController", noIdleLimitWithController);
		map.put("freezeWatch", freezeWatch);
		map.put("chatFlags", chatFlags);
		return map;
	}

	public String toJson() {
		JsonObject obj = new JsonObject();
		switches().forEach(obj::addProperty);
		return GSON.toJson(obj) + System.lineSeparator();
	}
}
