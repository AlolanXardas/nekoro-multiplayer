package dev.xardas.nekoromultiplayer.mixin;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import dev.xardas.nekoromultiplayer.MultiplayerConfig;
import dev.xardas.nekoromultiplayer.Ranks;

/** The Tab player list shows the same coloured names (with rank prefixes) as the chat. */
@Mixin(ServerPlayer.class)
public abstract class ServerPlayerMixin {
    @Inject(method = "getTabListDisplayName", at = @At("RETURN"), cancellable = true)
    private void nekoromultiplayer$rankName(CallbackInfoReturnable<Component> cir) {
        if (cir.getReturnValue() != null || !MultiplayerConfig.get().tabListColors) return;
        ServerPlayer player = (ServerPlayer) (Object) this;
        if (player.getTeam() != null && player.getTeam().getColor().getColor() != null) return;
        cir.setReturnValue(Ranks.decorate(player, Component.literal(player.getGameProfile().getName())));
    }
}
