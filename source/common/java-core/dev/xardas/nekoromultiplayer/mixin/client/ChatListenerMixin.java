package dev.xardas.nekoromultiplayer.mixin.client;

import java.time.Instant;

import com.mojang.authlib.GameProfile;
import net.minecraft.client.multiplayer.chat.ChatListener;
import net.minecraft.network.chat.ChatType;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.PlayerChatMessage;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import dev.xardas.nekoromultiplayer.client.ChatTime;

/** Tells the chat who wrote the message being shown, for the head. */
@Mixin(ChatListener.class)
public abstract class ChatListenerMixin {
    @Inject(method = "showMessageToPlayer", at = @At("HEAD"))
    private void nekoromultiplayer$sender(ChatType.Bound bound, PlayerChatMessage message, Component decorated, GameProfile sender,
            boolean onlyShowSecure, Instant time, CallbackInfoReturnable<Boolean> cir) {
        ChatTime.setSender(sender == null ? null : sender.getId());
    }

    @Inject(method = "showMessageToPlayer", at = @At("RETURN"))
    private void nekoromultiplayer$senderDone(ChatType.Bound bound, PlayerChatMessage message, Component decorated, GameProfile sender,
            boolean onlyShowSecure, Instant time, CallbackInfoReturnable<Boolean> cir) {
        ChatTime.setSender(null);
    }
}
