package dev.xardas.nekoromultiplayer.neoforge;

import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;

import dev.xardas.nekoromultiplayer.TabPayloads;
import dev.xardas.nekoromultiplayer.client.TabModes;

/** Client-only NeoForge hooks. */
public final class NeoForgeClient {
    private NeoForgeClient() { }

    public static void init() {
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post event) -> TabModes.tick());
    }

    public static void receive(TabPayloads.Data payload) {
        TabModes.receive(payload.mode(), payload.data());
    }
}
