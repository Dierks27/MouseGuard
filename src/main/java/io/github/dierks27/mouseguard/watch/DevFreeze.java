package io.github.dierks27.mouseguard.watch;

import com.mojang.blaze3d.platform.Window;
import io.github.dierks27.mouseguard.MouseGuard;
import java.lang.reflect.Field;
import net.minecraft.client.Minecraft;

/**
 * Development only ({@code -Dmouseguard.devFreezeAt=200}): acts out three kinds of frozen picture, so the freeze watch and
 * the recovery can be tried in a real game. Does nothing without that Java argument.
 */
final class DevFreeze {
	private static final int AT_TICK = Integer.getInteger("mouseguard.devFreezeAt", 0);
	private static final int APART = 240;
	private static int worldTicks;

	private DevFreeze() {
	}

	static void tick(Minecraft minecraft, boolean inWorld) {
		if (AT_TICK <= 0 || !inWorld) {
			return;
		}
		int act = ++worldTicks - AT_TICK;
		if (act == 0) {
			MouseGuard.LOGGER.info("devFreeze: the whole game stops for 7 seconds");
			try {
				Thread.sleep(7000);
			} catch (InterruptedException e) {
				Thread.currentThread().interrupt();
			}
		} else if (act == APART) {
			MouseGuard.LOGGER.info("devFreeze: the window surface is lost");
			set(Minecraft.class, minecraft, "surfaceIsInvalid");
		} else if (act == 2 * APART) {
			MouseGuard.LOGGER.info("devFreeze: the game wrongly thinks it is minimised");
			set(Window.class, minecraft.getWindow(), "iconified");
		}
	}

	private static void set(Class<?> type, Object target, String flag) {
		try {
			Field field = type.getDeclaredField(flag);
			field.setAccessible(true);
			field.setBoolean(target, true);
		} catch (ReflectiveOperationException e) {
			MouseGuard.LOGGER.warn("devFreeze: {}", e.toString());
		}
	}
}
