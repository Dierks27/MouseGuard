package io.github.dierks27.mouseguard;

import net.fabricmc.api.ClientModInitializer;

public final class MouseGuardClient implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		MouseGuardConfig config = MouseGuard.config();
		MouseGuard.LOGGER.info("Mouse Guard {} (debug {})",
				config.enabled() ? "enabled: this window will not touch the real mouse while unfocused" : "DISABLED by config",
				config.debug() ? "on" : "off");

		// Development check only (-Dmouseguard.devCheck=true): load Controlify's CursorUtils now so its optional
		// mixin is applied and can be inspected (it is otherwise loaded only once a controller is in use).
		if (Boolean.getBoolean("mouseguard.devCheck")) {
			try {
				Class.forName("dev.isxander.controlify.utils.CursorUtils", false, MouseGuardClient.class.getClassLoader());
				MouseGuard.LOGGER.info("devCheck: loaded Controlify CursorUtils");
			} catch (ClassNotFoundException e) {
				MouseGuard.LOGGER.info("devCheck: Controlify not present");
			}
		}
	}
}
