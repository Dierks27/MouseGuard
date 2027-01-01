package io.github.dierks27.mouseguard.watch;

import com.mojang.blaze3d.platform.FramerateLimitTracker;
import com.mojang.blaze3d.platform.Window;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.device.DeviceInfo;
import com.mojang.renderpearl.api.device.GpuDevice;
import io.github.dierks27.mouseguard.MouseGuard;
import io.github.dierks27.mouseguard.MouseGuardConfig;
import io.github.dierks27.mouseguard.mixin.watch.WindowInvoker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.GenericMessageScreen;
import net.minecraft.client.gui.screens.LevelLoadingScreen;
import net.minecraft.client.gui.screens.ProgressScreen;
import net.minecraft.client.gui.screens.Screen;
import org.lwjgl.sdl.SDLVideo;

/** What the mixins call on the render thread. */
public final class GameSide {
	/** How long SDL and the game must disagree about "minimised" before we believe SDL. */
	private static final int DISAGREE_TICKS = 40;

	private static final SurfaceRecovery RECOVERY = new SurfaceRecovery();
	private static int disagreeTicks;
	private static boolean broken;

	private GameSide() {
	}

	/** Once per client tick. A version of the game that looks different inside must not crash because of the watch. */
	public static void tick(Minecraft minecraft, boolean surfaceInvalid) {
		if (broken || !MouseGuard.enabled()) {
			return;
		}
		try {
			lookAround(minecraft, surfaceInvalid);
		} catch (RuntimeException | LinkageError e) {
			broken = true;
			MouseGuard.LOGGER.warn("The freeze watch doesn't fit this version of the game and stops. The mouse guard is not affected.", e);
		}
	}

	private static void lookAround(Minecraft minecraft, boolean surfaceInvalid) {
		Window window = minecraft.getWindow();
		if (window == null || window.handle() == 0) {
			return;
		}
		if (!GamePulse.introduced) {
			firstTick(window);
		}
		long flags = SDLVideo.SDL_GetWindowFlags(window.handle());
		Screen screen = minecraft.gui.screen();
		boolean loading = !minecraft.isGameLoadFinished() || minecraft.gui.overlay() != null
				|| screen instanceof LevelLoadingScreen || screen instanceof ProgressScreen || screen instanceof GenericMessageScreen;
		FramerateLimitTracker limit = minecraft.getFramerateLimitTracker();
		GamePulse.tick(new GamePulse.Snapshot(
				minecraft.level != null && minecraft.player != null,
				loading,
				WindowFacts.isMinimized(flags),
				window.isIconified(),
				window.isFocused(),
				flags,
				screen == null ? "none" : screen.getClass().getSimpleName(),
				limit.getFramerateLimit(),
				limit.getThrottleReason().name(),
				surfaceInvalid));
		if (MouseGuard.config().recoverPicture()) {
			noticeRestoredWindow(window, flags);
		}
		DevFreeze.tick(minecraft, minecraft.level != null && !loading);
	}

	private static void firstTick(Window window) {
		GamePulse.renderThread = Thread.currentThread();
		GpuDevice device = RenderSystem.tryGetDevice();
		if (device != null) {
			DeviceInfo info = device.getDeviceInfo();
			GamePulse.graphics = info.backendName() + ", " + info.name() + " (" + info.vendorName() + "), driver " + info.driverInfo();
		}
		try {
			GamePulse.windowHandle = WindowsDesktop.findHandle(window.handle());
		} catch (Throwable t) {
			MouseGuard.LOGGER.warn("Could not ask for the Windows handle of the window: {}", t.toString());
		}
		GamePulse.introduced = true;
	}

	/**
	 * The game shows nothing while it thinks it is minimised. If SDL has said for two seconds that the window is on the
	 * screen, hand the game the "restored" it must have missed.
	 */
	private static void noticeRestoredWindow(Window window, long flags) {
		if (!window.isIconified() || !WindowFacts.isShown(flags)) {
			disagreeTicks = 0;
			return;
		}
		if (++disagreeTicks >= DISAGREE_TICKS) {
			disagreeTicks = 0;
			((WindowInvoker) (Object) window).mouseGuard$onIconified(false);
			tell("told the game that its window is not minimised");
		}
	}

	/** Before each frame: whether the game should set up its window surface again. */
	public static boolean shouldRetrySurface(boolean invalid, boolean retryIsSet, boolean minimised) {
		MouseGuardConfig config = MouseGuard.config();
		if (!config.enabled() || !config.recoverPicture()) {
			return false;
		}
		boolean retry = RECOVERY.beforeFrame(GamePulse.nowMs(), invalid, retryIsSet, GamePulse.swapKeepsFailing(), minimised);
		if (retry) {
			tell("asked the game to set up its picture again, try " + RECOVERY.tries());
		}
		return retry;
	}

	/** After each frame: whether our request should be taken back for now. */
	public static boolean shouldStopRetrying(boolean invalid, boolean retryIsSet) {
		return RECOVERY.afterFrame(invalid, retryIsSet);
	}

	public static boolean liftIdleLimit(FramerateLimitTracker.FramerateThrottleReason reason) {
		MouseGuardConfig config = MouseGuard.config();
		return config.enabled() && config.noIdleLimitWithController() && GamePulse.hasController() && GamePulse.snapshot.inWorld()
				&& (reason == FramerateLimitTracker.FramerateThrottleReason.SHORT_AFK
						|| reason == FramerateLimitTracker.FramerateThrottleReason.LONG_AFK);
	}

	private static void tell(String what) {
		GamePulse.note(what);
		MouseGuard.LOGGER.info("The picture had stopped: {}", what);
	}
}
