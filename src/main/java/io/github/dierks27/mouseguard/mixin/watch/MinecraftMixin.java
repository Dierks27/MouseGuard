package io.github.dierks27.mouseguard.mixin.watch;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.platform.Window;
import com.mojang.renderpearl.api.commands.CommandEncoder;
import com.mojang.renderpearl.api.device.GpuSurface;
import io.github.dierks27.mouseguard.watch.GamePulse;
import io.github.dierks27.mouseguard.watch.GameSide;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Tells the freeze watch where in a frame the game is, and gets a lost window surface back. Nothing here changes what is
 * drawn or when. {@code require = 0}: if another mod changes these places, the watch sees less, but the game still starts.
 */
@Mixin(Minecraft.class)
public abstract class MinecraftMixin {
	@Shadow
	private boolean windowSurfaceNeedsReconfiguring;

	@Shadow
	private boolean surfaceIsInvalid;

	@Shadow
	@Final
	private Window window;

	@Inject(method = "tick", at = @At("HEAD"), require = 0)
	private void mouseGuard$tick(CallbackInfo ci) {
		GameSide.tick((Minecraft) (Object) this, this.surfaceIsInvalid);
	}

	@Inject(method = "renderFrame", at = @At("HEAD"), require = 0)
	private void mouseGuard$frameStart(boolean advanceGameTime, CallbackInfo ci) {
		GamePulse.frameStart();
		if (GameSide.shouldRetrySurface(this.surfaceIsInvalid, this.windowSurfaceNeedsReconfiguring, this.window.isIconified())) {
			// The same flag the game sets itself when the window was resized.
			this.windowSurfaceNeedsReconfiguring = true;
		}
	}

	@Inject(method = "renderFrame", at = @At("RETURN"), require = 0)
	private void mouseGuard$frameEnd(boolean advanceGameTime, CallbackInfo ci) {
		if (GameSide.shouldStopRetrying(this.surfaceIsInvalid, this.windowSurfaceNeedsReconfiguring)) {
			this.windowSurfaceNeedsReconfiguring = false;
		}
		GamePulse.frameEnd();
	}

	@WrapOperation(
			method = "renderFrame",
			at = @At(value = "INVOKE", target = "Lcom/mojang/renderpearl/api/commands/CommandEncoder;submit()V"),
			require = 0
	)
	private void mouseGuard$submit(CommandEncoder encoder, Operation<Void> original) {
		GamePulse.submitStart();
		original.call(encoder);
		GamePulse.submitEnd();
	}

	@WrapOperation(
			method = "renderFrame",
			at = @At(value = "INVOKE", target = "Lcom/mojang/renderpearl/api/device/GpuSurface;present()V"),
			require = 0
	)
	private void mouseGuard$present(GpuSurface surface, Operation<Void> original) {
		GamePulse.pictureStart();
		original.call(surface);
		GamePulse.pictureEnd();
	}
}
