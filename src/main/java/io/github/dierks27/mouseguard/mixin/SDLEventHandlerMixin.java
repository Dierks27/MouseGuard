package io.github.dierks27.mouseguard.mixin;

import com.mojang.blaze3d.platform.SDLEventHandler;
import com.mojang.blaze3d.platform.Window;
import io.github.dierks27.mouseguard.GuardDecision;
import io.github.dierks27.mouseguard.MouseGuard;
import org.lwjgl.sdl.SDLEvents;
import org.lwjgl.sdl.SDL_Event;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Drops <em>real</em> mouse events while the window is unfocused.
 * <p>
 * Filtered here, at the SDL event handler, rather than in {@code MouseHandler.onMove/onButton/onScroll}, because:
 * <ul>
 *     <li>Controlify's virtual mouse (controller cursor in chest screens) calls those {@code MouseHandler} methods
 *     directly with synthetic events, and they must keep working;</li>
 *     <li>Controlify switches to keyboard/mouse mode from its own hook in these same SDL handler methods. Cancelling
 *     at HEAD stops that hook too, so Jeff's mouse passing over the window can't flip Controlify's input mode.</li>
 * </ul>
 * Window focus events are handled in the same poll loop, in order, so {@code Window.isFocused()} is up to date here.
 */
@Mixin(SDLEventHandler.class)
public abstract class SDLEventHandlerMixin {
	@Shadow
	@Final
	private Window window;

	@Inject(method = "handleMouseMotionEvent", at = @At("HEAD"), cancellable = true)
	private void mouseGuard$motion(SDL_Event event, CallbackInfo ci) {
		boolean drop = GuardDecision.shouldDropMotionOrScroll(MouseGuard.enabled(), MouseGuard.isWindowFocused(this.window));
		mouseGuard$apply(MouseGuard.InputKind.MOVE, drop, ci);
	}

	@Inject(method = "handleMouseWheelEvent", at = @At("HEAD"), cancellable = true)
	private void mouseGuard$wheel(SDL_Event event, CallbackInfo ci) {
		boolean drop = GuardDecision.shouldDropMotionOrScroll(MouseGuard.enabled(), MouseGuard.isWindowFocused(this.window));
		mouseGuard$apply(MouseGuard.InputKind.SCROLL, drop, ci);
	}

	@Inject(method = "handleMouseButtonEvent", at = @At("HEAD"), cancellable = true)
	private void mouseGuard$button(SDL_Event event, CallbackInfo ci) {
		boolean pressed = event.type() == SDLEvents.SDL_EVENT_MOUSE_BUTTON_DOWN;
		int button = Byte.toUnsignedInt(event.button().button());
		boolean drop = MouseGuard.BUTTONS.onButton(MouseGuard.enabled(), MouseGuard.isWindowFocused(this.window), button, pressed);
		mouseGuard$apply(MouseGuard.InputKind.BUTTON, drop, ci);
	}

	@Unique
	private static void mouseGuard$apply(MouseGuard.InputKind kind, boolean drop, CallbackInfo ci) {
		if (MouseGuard.DEV_TRACE) {
			MouseGuard.devTrace(kind, drop);
		}
		if (drop) {
			MouseGuard.onInputDropped(kind);
			ci.cancel();
		}
	}
}
