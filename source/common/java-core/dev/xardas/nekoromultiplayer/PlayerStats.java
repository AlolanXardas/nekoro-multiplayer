package dev.xardas.nekoromultiplayer;

import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.StatType;
import net.minecraft.world.level.storage.LevelResource;

/**
 * Vanilla statistics of one player: live for online players, from their stats file for offline ones (files read at
 * most every 30 seconds per player).
 */
public final class PlayerStats {
    private static final Gson GSON = new Gson();
    private static final Map<UUID, Cached> OFFLINE = new HashMap<>();

    private record Cached(JsonObject stats, long time) { }

    private final ServerPlayer online;
    private final JsonObject file;

    private PlayerStats(ServerPlayer online, JsonObject file) {
        this.online = online;
        this.file = file;
    }

    public static PlayerStats of(MinecraftServer server, UUID id, ServerPlayer online) {
        if (online != null) return new PlayerStats(online, null);
        long now = System.currentTimeMillis();
        synchronized (OFFLINE) {
            Cached cached = OFFLINE.get(id);
            if (cached == null || now - cached.time() >= 30000) {
                cached = new Cached(read(server.getWorldPath(LevelResource.PLAYER_STATS_DIR).resolve(id + ".json")), now);
                OFFLINE.put(id, cached);
            }
            return new PlayerStats(null, cached.stats());
        }
    }

    private static JsonObject read(Path file) {
        if (Files.notExists(file)) return new JsonObject();
        try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            return JsonFile.obj(GSON.fromJson(reader, JsonObject.class), "stats");
        } catch (Exception e) {
            return new JsonObject();
        }
    }

    public <T> int get(StatType<T> type, T value) {
        if (online != null) return online.getStats().getValue(type, value);
        ResourceLocation typeId = BuiltInRegistries.STAT_TYPE.getKey(type);
        ResourceLocation valueId = type.getRegistry().getKey(value);
        if (typeId == null || valueId == null) return 0;
        JsonObject category = JsonFile.obj(file, typeId.toString());
        String key = valueId.toString();
        return category.has(key) ? category.get(key).getAsInt() : 0;
    }

    /** A minecraft:custom statistic, like Stats.FISH_CAUGHT. */
    public int custom(ResourceLocation stat) {
        return get(net.minecraft.stats.Stats.CUSTOM, stat);
    }
}
