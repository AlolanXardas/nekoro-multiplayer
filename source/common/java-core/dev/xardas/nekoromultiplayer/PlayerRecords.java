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
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.LevelResource;

/** Name and last visit of every player who joined this world, in <world>/data/nekoromultiplayer_players.json. */
public final class PlayerRecords {
    public record Entry(String name, long lastSeen) { }

    private static final Gson GSON = new Gson();
    private static final Map<UUID, Entry> ENTRIES = new HashMap<>();
    private static Path loadedFrom;

    private PlayerRecords() { }

    private static Path file(MinecraftServer server) {
        return server.getWorldPath(LevelResource.ROOT).resolve("data").resolve("nekoromultiplayer_players.json");
    }

    public static synchronized Map<UUID, Entry> all(MinecraftServer server) {
        ensureLoaded(server);
        return Map.copyOf(ENTRIES);
    }

    /** Called when a player joins or leaves. */
    public static synchronized void seen(ServerPlayer player) {
        MinecraftServer server = player.getServer();
        if (server == null) return;
        ensureLoaded(server);
        ENTRIES.put(player.getUUID(), new Entry(player.getGameProfile().getName(), System.currentTimeMillis()));
        Path file = file(server);
        try {
            JsonObject root = new JsonObject();
            ENTRIES.forEach((id, e) -> {
                JsonObject o = new JsonObject();
                o.addProperty("name", e.name());
                o.addProperty("last_seen", e.lastSeen());
                root.add(id.toString(), o);
            });
            Files.createDirectories(file.getParent());
            Files.writeString(file, GSON.toJson(root), StandardCharsets.UTF_8);
        } catch (Exception e) {
            NekoroMultiplayer.LOGGER.error("Could not write {}", file, e);
        }
    }

    private static void ensureLoaded(MinecraftServer server) {
        Path file = file(server);
        if (file.equals(loadedFrom)) return;
        ENTRIES.clear();
        loadedFrom = file;
        if (Files.notExists(file)) return;
        try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            JsonObject root = GSON.fromJson(reader, JsonObject.class);
            root.entrySet().forEach(e -> {
                JsonObject o = e.getValue().getAsJsonObject();
                ENTRIES.put(UUID.fromString(e.getKey()), new Entry(JsonFile.string(o, "name", "?"),
                        o.has("last_seen") ? o.get("last_seen").getAsLong() : 0));
            });
        } catch (Exception e) {
            NekoroMultiplayer.LOGGER.error("Could not read {}", file, e);
        }
    }
}
