package dev.xardas.nekoromultiplayer;

import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.AddReloadListenerEvent;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.server.ServerStartingEvent;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import dev.xardas.nekoromultiplayer.neoforge.NeoForgeClient;

/** NeoForge entry point: connects NeoForge's events to the shared code. */
@Mod(NekoroMultiplayer.MOD_ID)
public final class NekoroMultiplayerNeoForge {
    public NekoroMultiplayerNeoForge(IEventBus modBus) {
        MultiplayerConfig.load();
        // optional: players with the mod can join servers without it (Server and Stats modes then say so)
        modBus.addListener((RegisterPayloadHandlersEvent event) -> event.registrar("1").optional()
                .playToServer(TabPayloads.Request.TYPE, TabPayloads.Request.STREAM_CODEC,
                        (TabPayloads.Request payload, IPayloadContext context) -> context.enqueueWork(() -> {
                            if (context.player() instanceof ServerPlayer player) TabServerData.handle(player, payload.mode());
                        }))
                .playToClient(TabPayloads.Data.TYPE, TabPayloads.Data.STREAM_CODEC,
                        (TabPayloads.Data payload, IPayloadContext context) -> context.enqueueWork(
                                () -> NeoForgeClient.receive(payload))));
        var bus = NeoForge.EVENT_BUS;
        bus.addListener((ServerStartingEvent event) -> {
            Ranks.load();
            BattleRecords.serverStarting(event.getServer());
        });
        bus.addListener((AddReloadListenerEvent event) -> {
            MultiplayerConfig.load();
            Ranks.load();
        });
        bus.addListener((RegisterCommandsEvent event) -> RankCommand.register(event.getDispatcher()));
        if (FMLEnvironment.dist.isClient()) NeoForgeClient.init();
    }
}
