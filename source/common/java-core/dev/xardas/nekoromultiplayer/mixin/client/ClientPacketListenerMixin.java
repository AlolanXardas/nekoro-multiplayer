package dev.xardas.nekoromultiplayer.mixin.client;

import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.world.entity.player.ProfileKeyPair;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import dev.xardas.nekoromultiplayer.MultiplayerConfig;

/** Your messages stay unsigned on servers that do not require signed chat (servers that do still get signatures). */
@Mixin(ClientPacketListener.class)
public abstract class ClientPacketListenerMixin {
    @Shadow
    private boolean serverEnforcesSecureChat;

    @Inject(method = "setKeyPair", at = @At("HEAD"), cancellable = true)
    private void nekoromultiplayer$noSigning(ProfileKeyPair keyPair, CallbackInfo ci) {
        if (MultiplayerConfig.get().clientUnsignedChat && !this.serverEnforcesSecureChat) ci.cancel();
    }
}
