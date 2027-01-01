package io.github.dierks27.mouseguard.mixin.watch;

import com.mojang.blaze3d.platform.SDLEventHandler;
import io.github.dierks27.mouseguard.watch.GamePulse;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** When the game fetches window events: a game that does so is not "not responding", whatever Windows thinks. */
@Mixin(SDLEventHandler.class)
public abstract class EventsMixin {
	@Inject(method = "pollEvents", at = @At("HEAD"), require = 0)
	private void mouseGuard$start(CallbackInfo ci) {
		GamePulse.eventsStart();
	}

	@Inject(method = "pollEvents", at = @At("RETURN"), require = 0)
	private void mouseGuard$end(CallbackInfo ci) {
		GamePulse.eventsEnd();
	}
}
