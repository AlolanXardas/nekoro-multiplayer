package dev.xardas.nekoromultiplayer.fabric;

import java.nio.file.Path;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;

import dev.xardas.nekoromultiplayer.Platform;

public final class FabricPlatform implements Platform {
    @Override
    public Path configDir() {
        return FabricLoader.getInstance().getConfigDir();
    }

    @Override
    public void sendToPlayer(ServerPlayer player, CustomPacketPayload payload) {
        if (ServerPlayNetworking.canSend(player, payload.type())) ServerPlayNetworking.send(player, payload);
    }

    @Override
    public boolean sendToServer(CustomPacketPayload payload) {
        if (!ClientPlayNetworking.canSend(payload.type())) return false;
        ClientPlayNetworking.send(payload);
        return true;
    }
}
