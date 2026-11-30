package dev.xardas.nekoromultiplayer.mixin.client;

import net.minecraft.client.GuiMessageTag;
import net.minecraft.client.multiplayer.chat.ChatTrustLevel;
import net.minecraft.network.chat.PlayerChatMessage;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import dev.xardas.nekoromultiplayer.MultiplayerConfig;

/** Unsigned player messages get no grey "not secure" bar at the side of the chat. */
@Mixin(ChatTrustLevel.class)
public abstract class ChatTrustLevelMixin {
    @Inject(method = "createTag", at = @At("RETURN"), cancellable = true)
    private void nekoromultiplayer$noMarker(PlayerChatMessage message, CallbackInfoReturnable<GuiMessageTag> cir) {
        if (MultiplayerConfig.get().clientUnsignedChat && (Object) this == ChatTrustLevel.NOT_SECURE) cir.setReturnValue(null);
    }
}
