package io.github.dierks27.mouseguard.mixin.watch;

import com.mojang.blaze3d.platform.Window;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(Window.class)
public interface WindowInvoker {
	@Invoker("onIconified")
	void mouseGuard$onIconified(boolean iconified);
}
