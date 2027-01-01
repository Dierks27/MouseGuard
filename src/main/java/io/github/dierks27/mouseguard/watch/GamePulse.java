package io.github.dierks27.mouseguard.watch;

import org.lwjgl.sdl.SDLError;

/**
 * What the game is doing, written by the render thread (a few plain field writes per frame) and read by
 * {@link FreezeWatch}'s own thread. It never waits for anything.
 */
public final class GamePulse {
	/** The part of a frame the render thread is in. */
	public enum Step {
		EVENTS("fetching window events"),
		GAME("running the game (ticks, packets, tasks)"),
		DRAWING("drawing"),
		SUBMIT("waiting for the graphics card (submit)"),
		PRESENT("showing the picture (swap)"),
		AFTER_PICTURE("after the picture (frame limiter)");

		final String words;

		Step(String words) {
			this.words = words;
		}
	}

	/** Slow-changing facts, renewed once per game tick. */
	public record Snapshot(
			boolean inWorld,
			boolean loading,
			boolean minimised,
			boolean gameThinksMinimised,
			boolean gameFocused,
			long windowFlags,
			String screen,
			int frameLimit,
			String limitReason,
			boolean surfaceInvalid
	) {
		static final Snapshot NONE = new Snapshot(false, true, false, false, false, 0, "none", 0, "?", false);
	}

	static volatile Thread renderThread;
	/** Windows' handle of the game's window, 0 if there is none. A valid one may look negative. */
	static volatile long windowHandle;
	/** Whether the first tick has been here, so the fields above are final. */
	static volatile boolean introduced;
	static volatile Snapshot snapshot = Snapshot.NONE;
	static volatile String graphics = "unknown";

	static volatile Step step = Step.GAME;
	static volatile long stepSinceMs;
	static volatile long lastPictureMs;
	static volatile long lastFrameMs;
	static volatile long lastTickMs;
	static volatile long lastEventPollMs;
	static volatile long pictures;
	static volatile long frames;
	static volatile long ticks;
	static volatile long ticksAtLastPicture;
	static volatile long framesAtLastPicture;
	static volatile long longestSubmitMs;
	static volatile long longestSwapMs;
	static volatile long swapFailures;
	static volatile long swapFailingSinceMs = -1;
	static volatile String lastSwapError;
	static volatile int controllers;

	static final EventRing EVENTS = new EventRing(16);

	private GamePulse() {
	}

	public static long nowMs() {
		return System.nanoTime() / 1_000_000L;
	}

	private static long enter(Step next) {
		long now = nowMs();
		step = next;
		stepSinceMs = now;
		return now;
	}

	// ---------------------------------------------------------------- render thread only

	public static void eventsStart() {
		enter(Step.EVENTS);
	}

	public static void eventsEnd() {
		lastEventPollMs = enter(Step.GAME);
	}

	public static void frameStart() {
		enter(Step.DRAWING);
	}

	public static void frameEnd() {
		frames++;
		lastFrameMs = enter(Step.GAME);
	}

	public static void submitStart() {
		enter(Step.SUBMIT);
	}

	public static void submitEnd() {
		long start = stepSinceMs;
		longestSubmitMs = Math.max(longestSubmitMs, enter(Step.DRAWING) - start);
	}

	public static void pictureStart() {
		enter(Step.PRESENT);
	}

	public static void pictureEnd() {
		long start = stepSinceMs;
		long now = enter(Step.AFTER_PICTURE);
		longestSwapMs = Math.max(longestSwapMs, now - start);
		ticksAtLastPicture = ticks;
		framesAtLastPicture = frames + 1; // The frame this picture belongs to is not counted yet.
		lastPictureMs = now;
		pictures++;
	}

	/** The system's answer to showing a picture (OpenGL only). The game itself ignores it. */
	public static void swapResult(boolean ok) {
		if (ok) {
			swapFailingSinceMs = -1;
			return;
		}
		swapFailures++;
		if (swapFailingSinceMs < 0) {
			swapFailingSinceMs = nowMs();
			lastSwapError = SDLError.SDL_GetError();
		}
	}

	public static boolean swapKeepsFailing() {
		long since = swapFailingSinceMs;
		return since >= 0 && nowMs() - since >= 1000;
	}

	public static void tick(Snapshot now) {
		ticks++;
		lastTickMs = nowMs();
		snapshot = now;
	}

	public static void windowEvent(int sdlType) {
		String name = WindowFacts.eventName(sdlType);
		if (name != null) {
			EVENTS.add(nowMs(), name);
		}
	}

	public static void note(String what) {
		EVENTS.add(nowMs(), what);
	}

	public static void controllerConnected() {
		controllers++;
		note("controller connected");
	}

	public static void controllerLost() {
		controllers = Math.max(0, controllers - 1);
		note("controller lost");
	}

	public static boolean hasController() {
		return controllers > 0;
	}

	/**
	 * Whether finished pictures can be counted at all. If another mod took away the place where the picture is shown,
	 * none ever comes, though the surface is fine; that must not look like an endless freeze.
	 */
	static boolean canCountPictures() {
		Snapshot now = snapshot;
		return pictures > 0 || now.surfaceInvalid() || now.gameThinksMinimised();
	}

	/** The newest sign of a picture: the picture itself, or else the last finished frame or tick. */
	static long lastPictureSignMs() {
		return canCountPictures() ? lastPictureMs : Math.max(lastFrameMs, lastTickMs);
	}

	/** Starts new "longest" times, so a report only tells about its own time span. Small races don't matter here. */
	static void resetLongest() {
		longestSubmitMs = 0;
		longestSwapMs = 0;
	}
}
