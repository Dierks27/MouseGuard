package io.github.dierks27.mouseguard.mixin.watch;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.mojang.blaze3d.platform.FramerateLimitTracker;
import io.github.dierks27.mouseguard.watch.GameSide;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** {@code noIdleLimitWithController} (off by default): no 30 or 10 frames a second for a player with a controller. */
@Mixin(FramerateLimitTracker.class)
public abstract class FramerateLimitTrackerMixin {
	@ModifyReturnValue(method = "getThrottleReason", at = @At("RETURN"), require = 0)
	private FramerateLimitTracker.FramerateThrottleReason mouseGuard$noIdleLimit(FramerateLimitTracker.FramerateThrottleReason reason) {
		return GameSide.liftIdleLimit(reason) ? FramerateLimitTracker.FramerateThrottleReason.NONE : reason;
	}
}
