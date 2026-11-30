package dev.xardas.nekoromultiplayer.fabric;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;

import dev.xardas.nekoromultiplayer.TabPayloads;
import dev.xardas.nekoromultiplayer.client.TabModes;

public final class NekoroMultiplayerFabricClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        ClientTickEvents.END_CLIENT_TICK.register(client -> TabModes.tick());
        ClientPlayNetworking.registerGlobalReceiver(TabPayloads.Data.TYPE,
                (payload, context) -> context.client().execute(() -> TabModes.receive(payload.mode(), payload.data())));
    }
}
