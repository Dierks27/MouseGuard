package io.github.dierks27.mouseguard;

import io.github.dierks27.mouseguard.watch.FreezeWatch;
import net.fabricmc.api.ClientModInitializer;

public final class MouseGuardClient implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		MouseGuardConfig config = MouseGuard.config();
		MouseGuard.LOGGER.info("Mouse Guard {} (debug {})",
				config.enabled() ? "enabled: this window will not touch the real mouse while unfocused" : "DISABLED by config",
				config.debug() ? "on" : "off");
		FreezeWatch.start(config);

		// Development check only (-Dmouseguard.devCheck=true): load Controlify's CursorUtils now so its optional
		// mixin is applied and can be inspected (it is otherwise loaded only once a controller is in use).
		if (Boolean.getBoolean("mouseguard.devCheck")) {
			for (String name : new String[] {
					"dev.isxander.controlify.utils.CursorUtils", "dev.isxander.controlify.impl.utils.CursorUtils"}) {
				try {
					Class.forName(name, false, MouseGuardClient.class.getClassLoader());
					MouseGuard.LOGGER.info("devCheck: loaded {}", name);
				} catch (ClassNotFoundException e) {
					MouseGuard.LOGGER.info("devCheck: no {}", name);
				}
			}
		}
	}
}
