package io.github.dierks27.mouseguard.mixin.compat.controlify;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.platform.Window;
import io.github.dierks27.mouseguard.MouseGuard;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Controlify's {@code CursorUtils} is the only place Controlify touches the real cursor directly (checked against
 * Controlify 3.5.3+mc26.3 and 4.1.0+mc26.3; version 4 only moved the class to another package):
 * <ul>
 *     <li>{@code setPosition}: {@code SDL_WarpMouseInWindow}, used to move the real cursor to the virtual mouse
 *     position (mixed input mode).</li>
 *     <li>{@code setVisibility(true)}: {@code SDL_ShowCursor} + {@code SDL_SetWindowRelativeMouseMode(false)}.
 *     Show/hide only changes how the cursor looks while it is over this window, so it is left alone; the
 *     relative-mode change is deferred until focus.</li>
 * </ul>
 * Only applied when Controlify is loaded (see {@code MouseGuardMixinPlugin}). {@code require = 0} so a future
 * Controlify change can't stop the game from starting; the vanilla guards still apply.
 */
@Pseudo
@Mixin(targets = {
		"dev.isxander.controlify.utils.CursorUtils", // Controlify 3
		"dev.isxander.controlify.impl.utils.CursorUtils" // Controlify 4
})
public abstract class CursorUtilsMixin {
	@Inject(method = "setPosition", at = @At("HEAD"), cancellable = true, require = 0)
	private static void mouseGuard$setPosition(Window window, float x, float y, CallbackInfo ci) {
		if (MouseGuard.blockCursorMove(window, "Controlify CursorUtils.setPosition (warp cursor to virtual mouse)")) {
			ci.cancel();
		}
	}

	@WrapOperation(
			method = "setVisibility",
			at = @At(value = "INVOKE", target = "Lorg/lwjgl/sdl/SDLMouse;SDL_SetWindowRelativeMouseMode(JZ)Z"),
			require = 0
	)
	private static boolean mouseGuard$setRelativeMode(long handle, boolean enabled, Operation<Boolean> original, Window window, boolean visible) {
		if (MouseGuard.blockCursorChange(window, "Controlify CursorUtils.setVisibility (relative mouse mode " + (enabled ? "on" : "off") + ")")) {
			return true;
		}
		return original.call(handle, enabled);
	}
}
