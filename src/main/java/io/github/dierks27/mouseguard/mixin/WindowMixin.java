package io.github.dierks27.mouseguard.mixin;

import com.mojang.blaze3d.platform.Window;
import io.github.dierks27.mouseguard.MouseGuard;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Catch up on cursor state when the window gains focus (SDL_EVENT_WINDOW_FOCUS_GAINED). */
@Mixin(Window.class)
public abstract class WindowMixin {
	@Inject(method = "onFocus", at = @At("TAIL"))
	private void mouseGuard$onFocus(boolean focused, CallbackInfo ci) {
		if (focused) {
			MouseGuard.onFocusGained((Window) (Object) this);
		}
	}
}
