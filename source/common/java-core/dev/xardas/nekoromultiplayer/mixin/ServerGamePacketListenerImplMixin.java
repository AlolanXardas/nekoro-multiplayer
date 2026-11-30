package dev.xardas.nekoromultiplayer.mixin;

import net.minecraft.network.protocol.game.ServerboundChatSessionUpdatePacket;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import dev.xardas.nekoromultiplayer.MultiplayerConfig;

/**
 * With unsigned_chat the server ignores the players' chat keys: their messages go out as player messages without a
 * signature (the sender and the heads stay), and nobody else gets their key to check one.
 */
@Mixin(ServerGamePacketListenerImpl.class)
public abstract class ServerGamePacketListenerImplMixin {
    @Inject(method = "handleChatSessionUpdate", at = @At("HEAD"), cancellable = true)
    private void nekoromultiplayer$ignoreChatKey(ServerboundChatSessionUpdatePacket packet, CallbackInfo ci) {
        if (MultiplayerConfig.get().unsignedChat) ci.cancel();
    }
}
