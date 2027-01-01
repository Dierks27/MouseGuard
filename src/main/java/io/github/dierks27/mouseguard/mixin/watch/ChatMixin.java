package io.github.dierks27.mouseguard.mixin.watch;

import io.github.dierks27.mouseguard.watch.ChatSide;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundDisguisedChatPacket;
import net.minecraft.network.protocol.game.ClientboundPlayerChatPacket;
import net.minecraft.network.protocol.game.ClientboundSystemChatPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Somebody else can tell the freeze watch what they see, by writing "freeze" or "back" into the chat. At the head of these
 * methods we are still on the network thread, so the word is noted even while the game stands still. Changes nothing.
 */
@Mixin(ClientPacketListener.class)
public abstract class ChatMixin {
	@Inject(method = "handlePlayerChat", at = @At("HEAD"), require = 0)
	private void mouseGuard$playerChat(ClientboundPlayerChatPacket packet, CallbackInfo ci) {
		ChatSide.playerChat(packet);
	}

	@Inject(method = "handleSystemChat", at = @At("HEAD"), require = 0)
	private void mouseGuard$systemChat(ClientboundSystemChatPacket packet, CallbackInfo ci) {
		ChatSide.systemChat(packet);
	}

	@Inject(method = "handleDisguisedChat", at = @At("HEAD"), require = 0)
	private void mouseGuard$disguisedChat(ClientboundDisguisedChatPacket packet, CallbackInfo ci) {
		ChatSide.disguisedChat(packet);
	}
}
