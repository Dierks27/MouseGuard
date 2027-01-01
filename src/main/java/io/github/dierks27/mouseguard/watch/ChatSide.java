package io.github.dierks27.mouseguard.watch;

import io.github.dierks27.mouseguard.MouseGuard;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import net.minecraft.client.Minecraft;
import net.minecraft.network.protocol.game.ClientboundDisguisedChatPacket;
import net.minecraft.network.protocol.game.ClientboundPlayerChatPacket;
import net.minecraft.network.protocol.game.ClientboundSystemChatPacket;

/**
 * What the chat mixin calls. The game runs each of these handlers twice: first on the network thread, where it only puts
 * the line in a queue for its main thread, then there. The first time we look for the word, the second time we only see
 * how long the line had to wait. Whatever goes wrong here, chat goes on.
 */
public final class ChatSide {
	/** Where the flags go; {@code null} while nobody wants them. */
	static volatile ChatFlags flags;

	private ChatSide() {
	}

	/** A player's message. The name is not part of it. */
	public static void playerChat(ClientboundPlayerChatPacket packet) {
		ChatFlags flags = ChatSide.flags;
		if (flags == null) {
			return;
		}
		try {
			if (onMainThread(flags, packet)) {
				return;
			}
			ChatWord word = ChatWord.inMessage(packet.body().content());
			if (word != null) {
				long onItsWay = Duration.between(packet.body().timeStamp(), Instant.now()).toMillis();
				flags.arrived(packet, word, GamePulse.nowMs(), LocalDateTime.now(), onItsWay);
			}
		} catch (Throwable t) {
			giveUp(t);
		}
	}

	/** A line of the server's, maybe a player's message that a plugin has put into its own words. */
	public static void systemChat(ClientboundSystemChatPacket packet) {
		ChatFlags flags = ChatSide.flags;
		if (flags == null) {
			return;
		}
		try {
			if (!packet.overlay() && !onMainThread(flags, packet)) {
				serverLine(flags, packet, packet.content().getString(ChatWord.MAX_CHARS + 1));
			}
		} catch (Throwable t) {
			giveUp(t);
		}
	}

	/** The same as chat without a signature, and {@code /say}. */
	public static void disguisedChat(ClientboundDisguisedChatPacket packet) {
		ChatFlags flags = ChatSide.flags;
		if (flags == null) {
			return;
		}
		try {
			if (!onMainThread(flags, packet)) {
				serverLine(flags, packet, packet.message().getString(ChatWord.MAX_CHARS + 1));
			}
		} catch (Throwable t) {
			giveUp(t);
		}
	}

	private static void serverLine(ChatFlags flags, Object packet, String line) {
		ChatWord word = ChatWord.inServerLine(line);
		if (word != null) {
			flags.arrived(packet, word, GamePulse.nowMs(), LocalDateTime.now(), -1);
		}
	}

	private static boolean onMainThread(ChatFlags flags, Object packet) {
		if (!Minecraft.getInstance().packetProcessor().isSameThread()) {
			return false;
		}
		flags.reached(packet, GamePulse.nowMs());
		return true;
	}

	private static void giveUp(Throwable t) {
		flags = null;
		// Only the kind of error: its text could quote the chat.
		MouseGuard.LOGGER.warn("The freeze watch can't read the words \"freeze\" and \"back\" from the chat any more ({}). Chat is not affected.",
				t.getClass().getName());
	}
}
