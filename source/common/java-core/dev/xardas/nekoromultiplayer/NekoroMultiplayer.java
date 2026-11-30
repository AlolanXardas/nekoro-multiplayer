package dev.xardas.nekoromultiplayer;

import com.mojang.logging.LogUtils;
import net.minecraft.resources.ResourceLocation;
import org.slf4j.Logger;

/** Shared names; the entry points are NekoroMultiplayerNeoForge and NekoroMultiplayerFabric. */
public final class NekoroMultiplayer {
    public static final String MOD_ID = "nekoromultiplayer";
    public static final Logger LOGGER = LogUtils.getLogger();

    private NekoroMultiplayer() { }

    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(MOD_ID, path);
    }
}
