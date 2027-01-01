package io.github.dierks27.mouseguard.mixin.watch;

import com.mojang.blaze3d.platform.Window;
import io.github.dierks27.mouseguard.watch.GamePulse;
import org.lwjgl.sdl.SDL_Event;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Remembers the last few window events (focus, minimised, resized ...) for the freeze watch. */
@Mixin(Window.class)
public abstract class WindowEventsMixin {
	@Inject(method = "handleEvent", at = @At("HEAD"), require = 0)
	private void mouseGuard$event(SDL_Event event, CallbackInfo ci) {
		GamePulse.windowEvent(event.type());
	}
}
