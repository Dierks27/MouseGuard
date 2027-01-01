package io.github.dierks27.mouseguard;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.Window;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.stream.Collectors;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import org.lwjgl.sdl.SDLMouse;
import org.lwjgl.sdl.SDLVideo;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Runtime state and the hooks the mixins call into.
 * <p>
 * Rule: while this game's window does not have focus, it never touches the real mouse and ignores the real mouse.
 * When focused, nothing is changed.
 */
public final class MouseGuard {
	public static final String MOD_ID = "mouse-guard";
	public static final Logger LOGGER = LoggerFactory.getLogger("MouseGuard");

	private static final int STACK_FRAMES = 12;
	private static final long INPUT_SUMMARY_INTERVAL_NANOS = 2_000_000_000L;

	private static volatile MouseGuardConfig config;

	/** Set when a cursor change was skipped while unfocused; cleared once the window gains focus and we catch up. */
	private static boolean cursorCatchUpPending;

	public static final ButtonTracker BUTTONS = new ButtonTracker();

	// Debug counters for dropped real mouse input (render thread only).
	private static int droppedMoves;
	private static int droppedButtons;
	private static int droppedScrolls;
	private static long lastInputSummary;

	private MouseGuard() {
	}

	// ---------------------------------------------------------------- config

	public static MouseGuardConfig config() {
		MouseGuardConfig c = config;
		if (c == null) {
			synchronized (MouseGuard.class) {
				c = config;
				if (c == null) {
					c = loadConfig(FabricLoader.getInstance().getConfigDir().resolve(MOD_ID + ".json"));
					config = c;
				}
			}
		}
		return c;
	}

	static MouseGuardConfig loadConfig(Path file) {
		if (!Files.exists(file)) {
			try {
				Files.createDirectories(file.getParent());
				Files.writeString(file, MouseGuardConfig.DEFAULTS.toJson(), StandardCharsets.UTF_8);
				LOGGER.info("Created {} with defaults", file);
			} catch (IOException e) {
				LOGGER.warn("Could not write default config {}: {}", file, e.toString());
			}
			return MouseGuardConfig.DEFAULTS;
		}
		try {
			String json = Files.readString(file, StandardCharsets.UTF_8);
			MouseGuardConfig parsed = MouseGuardConfig.parse(json);
			addMissingSwitches(file, json);
			return parsed;
		} catch (IOException | IllegalArgumentException e) {
			LOGGER.warn("Could not read {} ({}); using defaults {}. The file was left as it is.",
					file, e.getMessage(), MouseGuardConfig.DEFAULTS.switches());
			return MouseGuardConfig.DEFAULTS;
		}
	}

	/** Makes the switches of a newer version visible in a file written by an older one. */
	private static void addMissingSwitches(Path file, String json) {
		String updated = MouseGuardConfig.withMissingSwitches(json);
		if (updated == null) {
			return;
		}
		try {
			Files.writeString(file, updated, StandardCharsets.UTF_8);
			LOGGER.info("Added the new switches to {}", file);
		} catch (IOException e) {
			LOGGER.warn("Could not add the new switches to {}: {}", file, e.toString());
		}
	}

	public static boolean enabled() {
		return config().enabled();
	}

	public static boolean debug() {
		return config().debug();
	}

	// ---------------------------------------------------------------- focus

	/** Whether this game's window has focus, per both Minecraft and SDL. */
	public static boolean isWindowFocused(Window window) {
		long handle = window.handle();
		long flags = handle != 0L ? SDLVideo.SDL_GetWindowFlags(handle) : GuardDecision.SDL_WINDOW_INPUT_FOCUS;
		return GuardDecision.isFocused(window.isFocused(), flags);
	}

	// ---------------------------------------------------------------- cursor guard

	/**
	 * Called before a real cursor change. Returns {@code true} if it must be skipped, and remembers to catch up when
	 * the window gains focus.
	 *
	 * @param what short description for the debug log
	 */
	public static boolean blockCursorChange(Window window, String what) {
		if (!GuardDecision.shouldBlockCursor(enabled(), isWindowFocused(window))) {
			return false;
		}
		cursorCatchUpPending = true;
		if (debug()) {
			LOGGER.info("Blocked while unfocused: {}\n{}", what, shortStackTrace());
		}
		return true;
	}

	/** Like {@link #blockCursorChange} but no catch-up is needed (e.g. a cosmetic cursor move). */
	public static boolean blockCursorMove(Window window, String what) {
		if (!GuardDecision.shouldBlockCursor(enabled(), isWindowFocused(window))) {
			return false;
		}
		if (debug()) {
			LOGGER.info("Blocked while unfocused: {}\n{}", what, shortStackTrace());
		}
		return true;
	}

	/**
	 * The window just gained focus. If we skipped any cursor change while unfocused, apply whatever cursor state the
	 * game wants now: grabbed means relative mouse mode (cursor hidden and captured), otherwise a normal cursor.
	 */
	public static void onFocusGained(Window window) {
		flushInputSummary();
		if (!cursorCatchUpPending || !enabled()) {
			return;
		}
		Minecraft minecraft = Minecraft.getInstance();
		if (minecraft == null || minecraft.mouseHandler == null || minecraft.getWindow() != window) {
			return;
		}
		cursorCatchUpPending = false;
		MouseHandler mouse = minecraft.mouseHandler;
		if (mouse.isMouseGrabbed()) {
			if (debug()) {
				LOGGER.info("Focus gained: catching up, game wants the mouse grabbed");
			}
			mouse.setIgnoreFirstMove();
			// Goes through our InputConstants guard, which now lets it through because the window has focus.
			InputConstants.grabMouse(window, window.getScreenWidth() / 2.0, window.getScreenHeight() / 2.0);
		} else {
			if (debug()) {
				LOGGER.info("Focus gained: catching up, game wants a normal cursor");
			}
			if (!SDLMouse.SDL_SetWindowRelativeMouseMode(window.handle(), false)) {
				LOGGER.warn("Failed to disable relative mouse mode on focus gain");
			}
			mouse.resyncMousePosition();
		}
	}

	// ---------------------------------------------------------------- input guard

	public enum InputKind { MOVE, BUTTON, SCROLL }

	/** Development trace (-Dmouseguard.devCheck=true): log every real mouse event decision. */
	public static final boolean DEV_TRACE = Boolean.getBoolean("mouseguard.devCheck");

	public static void devTrace(InputKind kind, boolean dropped) {
		LOGGER.info("devCheck: real mouse {} {}", kind, dropped ? "IGNORED" : "passed");
	}

	/**
	 * Debug bookkeeping for a dropped real mouse event. Logs a summary at most every 2 seconds; whatever is left is
	 * logged when the window regains focus.
	 */
	public static void onInputDropped(InputKind kind) {
		if (!debug()) {
			return;
		}
		switch (kind) {
			case MOVE -> droppedMoves++;
			case BUTTON -> droppedButtons++;
			case SCROLL -> droppedScrolls++;
		}
		if (System.nanoTime() - lastInputSummary >= INPUT_SUMMARY_INTERVAL_NANOS) {
			flushInputSummary();
		}
	}

	private static void flushInputSummary() {
		if (droppedMoves + droppedButtons + droppedScrolls == 0) {
			return;
		}
		LOGGER.info("Ignored real mouse input while unfocused: {} move, {} button, {} scroll",
				droppedMoves, droppedButtons, droppedScrolls);
		droppedMoves = droppedButtons = droppedScrolls = 0;
		lastInputSummary = System.nanoTime();
	}

	// ---------------------------------------------------------------- debug

	private static String shortStackTrace() {
		StackTraceElement[] frames = Thread.currentThread().getStackTrace();
		return Arrays.stream(frames)
				.filter(f -> !f.getClassName().startsWith("java.lang.Thread")
						&& !f.getClassName().equals(MouseGuard.class.getName()))
				.limit(STACK_FRAMES)
				.map(f -> "    at " + f)
				.collect(Collectors.joining("\n"));
	}
}
