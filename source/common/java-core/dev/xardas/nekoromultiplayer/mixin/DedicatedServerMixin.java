package dev.xardas.nekoromultiplayer.mixin;

import net.minecraft.server.dedicated.DedicatedServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import dev.xardas.nekoromultiplayer.MultiplayerConfig;

/** With unsigned_chat the server does not require signed chat, so players can write without signatures. */
@Mixin(DedicatedServer.class)
public abstract class DedicatedServerMixin {
    @Inject(method = "enforceSecureProfile", at = @At("RETURN"), cancellable = true)
    private void nekoromultiplayer$unsigned(CallbackInfoReturnable<Boolean> cir) {
        if (MultiplayerConfig.get().unsignedChat) cir.setReturnValue(false);
    }
}
