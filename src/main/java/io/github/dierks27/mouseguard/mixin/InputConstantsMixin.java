package io.github.dierks27.mouseguard.mixin;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.Window;
import io.github.dierks27.mouseguard.MouseGuard;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * {@code InputConstants.grabMouse/releaseMouse} are where Minecraft 26.3 touches the real cursor:
 * {@code SDL_WarpMouseInWindow} (moves the OS cursor, even when the window isn't focused) and
 * {@code SDL_SetWindowRelativeMouseMode}. Callers: {@code MouseHandler.grabMouse/releaseMouse} and
 * {@code Window.onResize}. The callers have already updated the game's own state ({@code mouseGrabbed}, x/y)
 * before calling these, so skipping them keeps the game consistent.
 */
@Mixin(InputConstants.class)
public abstract class InputConstantsMixin {
	@Inject(method = "grabMouse", at = @At("HEAD"), cancellable = true)
	private static void mouseGuard$grabMouse(Window window, double xpos, double ypos, CallbackInfo ci) {
		if (MouseGuard.blockCursorChange(window, "InputConstants.grabMouse (warp cursor to window centre + relative mouse mode on)")) {
			ci.cancel();
		}
	}

	@Inject(method = "releaseMouse", at = @At("HEAD"), cancellable = true)
	private static void mouseGuard$releaseMouse(Window window, double xpos, double ypos, CallbackInfo ci) {
		if (MouseGuard.blockCursorChange(window, "InputConstants.releaseMouse (warp cursor to window centre + relative mouse mode off)")) {
			ci.cancel();
		}
	}
}
