package dev.xardas.nekoromultiplayer;

import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.world.level.storage.LevelResource;

/** Builds the data of the Server and Stats Tab modes. */
public final class TabServerData {
    private static final Gson GSON = new Gson();
    private static final Map<UUID, Long> LAST_REQUEST = new HashMap<>();
    private static CompoundTag statsCache;
    private static long statsCacheTime;

    private TabServerData() { }

    public static void handle(ServerPlayer player, int mode) {
        MinecraftServer server = player.getServer();
        if (server == null) return;
        long now = System.currentTimeMillis();
        Long last = LAST_REQUEST.get(player.getUUID());
        if (last != null && now - last < 400) return;
        LAST_REQUEST.put(player.getUUID(), now);
        MultiplayerConfig config = MultiplayerConfig.get();
        CompoundTag data;
        if (mode == TabPayloads.MODE_SERVER) data = config.shareServerInfo ? serverInfo(server) : disabled();
        else if (mode == TabPayloads.MODE_STATS) data = config.shareStats ? stats(server, now) : disabled();
        else if (mode == TabPayloads.MODE_RPG_TOTAL || mode >= TabPayloads.MODE_RPG_SKILL) {
            data = config.shareStats ? SkillRanking.build(server, mode, now) : disabled();
            if (data == null) return;
        }
        else return;
        Platform.INSTANCE.sendToPlayer(player, new TabPayloads.Data(mode, data));
    }

    private static CompoundTag disabled() {
        CompoundTag tag = new CompoundTag();
        tag.putBoolean("disabled", true);
        return tag;
    }

    private static CompoundTag serverInfo(MinecraftServer server) {
        CompoundTag tag = new CompoundTag();
        tag.putDouble("mspt", server.getAverageTickTimeNanos() / 1_000_000.0);
        tag.putInt("players", server.getPlayerCount());
        ListTag levels = new ListTag();
        for (ServerLevel level : server.getAllLevels()) {
            CompoundTag l = new CompoundTag();
            l.putString("id", level.dimension().location().toString());
            l.putDouble("mspt", LevelTimes.averageMs(level.dimension()));
            int entities = 0;
            for (var ignored : level.getAllEntities()) entities++;
            l.putInt("entities", entities);
            l.putInt("chunks", level.getChunkSource().getLoadedChunksCount());
            l.putInt("players", level.players().size());
            levels.add(l);
        }
        tag.put("levels", levels);
        return tag;
    }

    /** Every player with a stats file or a record; built at most every 5 seconds. */
    private static CompoundTag stats(MinecraftServer server, long now) {
        if (statsCache != null && now - statsCacheTime < 5000) return statsCache;
        Map<UUID, PlayerRecords.Entry> records = PlayerRecords.all(server);
        Set<UUID> ids = new HashSet<>(records.keySet());
        Path dir = server.getWorldPath(LevelResource.PLAYER_STATS_DIR);
        try (var files = Files.list(dir)) {
            files.forEach(f -> {
                String name = f.getFileName().toString();
                if (!name.endsWith(".json")) return;
                try {
                    ids.add(UUID.fromString(name.substring(0, name.length() - 5)));
                } catch (IllegalArgumentException ignored) { }
            });
        } catch (Exception ignored) { }

        ListTag rows = new ListTag();
        for (UUID id : ids) {
            ServerPlayer online = server.getPlayerList().getPlayer(id);
            CompoundTag row = new CompoundTag();
            row.putUUID("id", id);
            PlayerRecords.Entry record = records.get(id);
            String name = online != null ? online.getGameProfile().getName()
                    : record != null ? record.name()
                    : server.getProfileCache() == null ? null
                    : server.getProfileCache().get(id).map(p -> p.getName()).orElse(null);
            row.putString("name", name == null ? id.toString().substring(0, 8) : name);
            row.putBoolean("online", online != null);
            row.putLong("last_seen", record == null ? 0 : record.lastSeen());
            Ranks.Rank rank = Ranks.rankOf(id);
            if (rank != null) row.putInt("color", rank.color());
            if (online != null) {
                var s = online.getStats();
                row.putInt("play_time", s.getValue(Stats.CUSTOM.get(Stats.PLAY_TIME)));
                row.putInt("deaths", s.getValue(Stats.CUSTOM.get(Stats.DEATHS)));
                row.putInt("mob_kills", s.getValue(Stats.CUSTOM.get(Stats.MOB_KILLS)));
                row.putInt("player_kills", s.getValue(Stats.CUSTOM.get(Stats.PLAYER_KILLS)));
            } else {
                JsonObject custom = customStats(dir.resolve(id + ".json"));
                row.putInt("play_time", stat(custom, Stats.PLAY_TIME));
                row.putInt("deaths", stat(custom, Stats.DEATHS));
                row.putInt("mob_kills", stat(custom, Stats.MOB_KILLS));
                row.putInt("player_kills", stat(custom, Stats.PLAYER_KILLS));
            }
            rows.add(row);
        }
        CompoundTag tag = new CompoundTag();
        tag.put("rows", rows);
        tag.putLong("now", now);
        statsCache = tag;
        statsCacheTime = now;
        return tag;
    }

    private static JsonObject customStats(Path file) {
        if (Files.notExists(file)) return new JsonObject();
        try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            JsonObject root = GSON.fromJson(reader, JsonObject.class);
            return JsonFile.obj(JsonFile.obj(root, "stats"), "minecraft:custom");
        } catch (Exception e) {
            return new JsonObject();
        }
    }

    private static int stat(JsonObject custom, ResourceLocation id) {
        String key = id.toString();
        return custom.has(key) ? custom.get(key).getAsInt() : 0;
    }
}
