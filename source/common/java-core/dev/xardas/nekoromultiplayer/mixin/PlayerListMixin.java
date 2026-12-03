package dev.xardas.nekoromultiplayer.mixin;

import net.minecraft.network.Connection;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.players.PlayerList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import dev.xardas.nekoromultiplayer.PlayerRecords;

/** Remembers when each player was last on the server, and sends the welcome messages. */
@Mixin(PlayerList.class)
public abstract class PlayerListMixin {
    @Inject(method = "placeNewPlayer", at = @At("TAIL"))
    private void nekoromultiplayer$joined(Connection connection, ServerPlayer player, CommonListenerCookie cookie, CallbackInfo ci) {
        PlayerRecords.seen(player);
        dev.xardas.nekoromultiplayer.Welcome.joined(player);
    }

    @Inject(method = "remove", at = @At("HEAD"))
    private void nekoromultiplayer$left(ServerPlayer player, CallbackInfo ci) {
        PlayerRecords.seen(player);
    }
}
