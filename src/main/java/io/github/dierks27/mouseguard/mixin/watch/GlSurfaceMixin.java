package io.github.dierks27.mouseguard.mixin.watch;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.mojang.renderpearl.backend.opengl.GlSurface;
import io.github.dierks27.mouseguard.watch.GamePulse;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** The game throws away the system's answer to "show this picture"; the freeze watch wants to know it. */
@Mixin(GlSurface.class)
public abstract class GlSurfaceMixin {
	@ModifyExpressionValue(
			method = "present",
			at = @At(value = "INVOKE", target = "Lorg/lwjgl/sdl/SDLVideo;SDL_GL_SwapWindow(J)Z"),
			require = 0
	)
	private boolean mouseGuard$swapResult(boolean ok) {
		GamePulse.swapResult(ok);
		return ok;
	}
}
