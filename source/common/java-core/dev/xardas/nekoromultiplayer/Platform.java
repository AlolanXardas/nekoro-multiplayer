package dev.xardas.nekoromultiplayer;

import java.nio.file.Path;
import java.util.ServiceLoader;

import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;

/** The few things that differ between NeoForge and Fabric. Each loader project provides one implementation. */
public interface Platform {
    Platform INSTANCE = ServiceLoader.load(Platform.class, Platform.class.getClassLoader()).findFirst()
            .orElseThrow(() -> new IllegalStateException("No Platform for this mod loader"));

    Path configDir();

    void sendToPlayer(ServerPlayer player, CustomPacketPayload payload);

    /** Client side: sends to the server when it has this mod; false when it does not. */
    boolean sendToServer(CustomPacketPayload payload);
}
