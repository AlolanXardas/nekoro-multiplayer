package dev.xardas.nekoromultiplayer.mixin;

import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import dev.xardas.nekoromultiplayer.Ranks;

/** On the server, player names (in chat and elsewhere) get the rank's colour and prefix, or the player's own colour. */
@Mixin(Player.class)
public abstract class PlayerMixin {
    @Inject(method = "getDisplayName", at = @At("RETURN"), cancellable = true)
    private void nekoromultiplayer$rankName(CallbackInfoReturnable<Component> cir) {
        Player player = (Player) (Object) this;
        if (player.level().isClientSide() || cir.getReturnValue() == null) return;
        cir.setReturnValue(Ranks.decorate(player, cir.getReturnValue()));
    }
}
