package dev.xardas.nekoromultiplayer.fabric;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;

import dev.xardas.nekoromultiplayer.BattleRecords;
import dev.xardas.nekoromultiplayer.MultiplayerConfig;
import dev.xardas.nekoromultiplayer.RankCommand;
import dev.xardas.nekoromultiplayer.Ranks;
import dev.xardas.nekoromultiplayer.TabPayloads;
import dev.xardas.nekoromultiplayer.TabServerData;

/** Fabric entry point: connects Fabric API events to the shared code. */
public final class NekoroMultiplayerFabric implements ModInitializer {
    @Override
    public void onInitialize() {
        MultiplayerConfig.load();
        PayloadTypeRegistry.playC2S().register(TabPayloads.Request.TYPE, TabPayloads.Request.STREAM_CODEC);
        PayloadTypeRegistry.playS2C().register(TabPayloads.Data.TYPE, TabPayloads.Data.STREAM_CODEC);
        ServerPlayNetworking.registerGlobalReceiver(TabPayloads.Request.TYPE,
                (payload, context) -> context.server().execute(() -> TabServerData.handle(context.player(), payload.mode())));
        ServerLifecycleEvents.SERVER_STARTING.register(server -> {
            Ranks.load();
            BattleRecords.serverStarting(server);
        });
        ServerLifecycleEvents.END_DATA_PACK_RELOAD.register((server, resources, success) -> {
            MultiplayerConfig.load();
            Ranks.load();
        });
        CommandRegistrationCallback.EVENT.register((dispatcher, registries, environment) -> RankCommand.register(dispatcher));
    }
}
