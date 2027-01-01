package io.github.dierks27.mouseguard.mixin.compat.controlify;

import io.github.dierks27.mouseguard.watch.GamePulse;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Controlify 3: a controller came or went. Only counted; its name is not looked at. */
@Pseudo
@Mixin(targets = "dev.isxander.controlify.controllermanager.AbstractControllerManager")
public abstract class Controllers3Mixin {
	@Inject(method = "onControllerConnected", at = @At("HEAD"), require = 0)
	private void mouseGuard$connected(CallbackInfo ci) {
		GamePulse.controllerConnected();
	}

	@Inject(method = "onControllerRemoved", at = @At("HEAD"), require = 0)
	private void mouseGuard$lost(CallbackInfo ci) {
		GamePulse.controllerLost();
	}
}
