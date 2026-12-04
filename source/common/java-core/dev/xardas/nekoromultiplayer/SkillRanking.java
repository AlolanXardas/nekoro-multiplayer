package dev.xardas.nekoromultiplayer;

import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.LevelResource;

/**
 * Skill rankings of Nekoro RPG for the Tab list: one mode for the total level and one per skill. RPG is read through
 * its RpgApi by reflection (neither mod needs the other); offline players from their player data files.
 */
public final class SkillRanking {
    static final String POKEMON_SKILL = "taming";
    private static boolean tried;
    private static Method skillIds, enabled, xpOf, levelOf;
    /** XP of every player who ever joined (by skill id), read at most every 10 seconds. */
    private static Map<UUID, Map<String, Double>> cache;
    private static long cacheTime;

    private SkillRanking() { }

    private static synchronized boolean init() {
        if (tried) return skillIds != null;
        tried = true;
        try {
            Class<?> api = Class.forName("dev.xardas.nekororpg.api.RpgApi", true, SkillRanking.class.getClassLoader());
            skillIds = api.getMethod("skillIds");
            enabled = api.getMethod("enabled", String.class);
            xpOf = api.getMethod("xp", ServerPlayer.class, String.class);
            levelOf = api.getMethod("level", double.class);
        } catch (ClassNotFoundException e) {
            skillIds = null;
        } catch (Throwable t) {
            NekoroMultiplayer.LOGGER.warn("Nekoro RPG found, but its skills could not be read for the Tab list", t);
            skillIds = null;
        }
        return skillIds != null;
    }

    @SuppressWarnings("unchecked")
    private static List<String> ids() throws Exception {
        return (List<String>) skillIds.invoke(null);
    }

    private static int level(double xp) throws Exception {
        return (Integer) levelOf.invoke(null, xp);
    }

    /** Rows of the total level (mode MODE_RPG_TOTAL) or of one skill (MODE_RPG_SKILL + its index); null without RPG. */
    public static CompoundTag build(MinecraftServer server, int mode, long now) {
        if (!init()) return null;
        try {
            List<String> ids = ids();
            String skill = null;
            if (mode != TabPayloads.MODE_RPG_TOTAL) {
                int index = mode - TabPayloads.MODE_RPG_SKILL;
                if (index < 0 || index >= ids.size()) return null;
                skill = ids.get(index);
            }
            Map<UUID, Map<String, Double>> all = all(server, ids, now);
            // the Pokemon skill carries the Cobblemon columns, every skill its statistics (SkillStats; user, 2026-12-03)
            Map<UUID, CompoundTag> pokemon = new HashMap<>();
            if (POKEMON_SKILL.equals(skill)) {
                CompoundTag cobblemon = CobblemonRanking.build(server, now);
                if (cobblemon != null) {
                    for (var t : cobblemon.getList("rows", net.minecraft.nbt.Tag.TAG_COMPOUND)) {
                        CompoundTag r = (CompoundTag) t;
                        if (r.hasUUID("id")) pokemon.put(r.getUUID("id"), r);
                    }
                }
            }
            Map<UUID, PlayerRecords.Entry> records = PlayerRecords.all(server);
            ListTag rows = new ListTag();
            for (Map.Entry<UUID, Map<String, Double>> e : all.entrySet()) {
                UUID id = e.getKey();
                ServerPlayer online = server.getPlayerList().getPlayer(id);
                CompoundTag row = new CompoundTag();
                PlayerRecords.Entry record = records.get(id);
                String name = online != null ? online.getGameProfile().getName()
                        : record != null ? record.name()
                        : server.getProfileCache() == null ? null
                        : server.getProfileCache().get(id).map(p -> p.getName()).orElse(null);
                row.putString("name", name == null ? id.toString().substring(0, 8) : name);
                row.putBoolean("online", online != null);
                Ranks.Rank rank = Ranks.rankOf(id);
                if (rank != null) row.putInt("color", rank.color());
                if (skill != null) {
                    double xp = e.getValue().getOrDefault(skill, 0.0);
                    row.putInt("level", level(xp));
                    row.putDouble("xp", xp);
                    CompoundTag p = pokemon.get(id);
                    if (p != null) {
                        for (String key : p.getAllKeys()) {
                            if (p.get(key) instanceof net.minecraft.nbt.IntTag) row.putInt(key, p.getInt(key));
                        }
                    }
                    SkillStats.put(row, skill, PlayerStats.of(server, id, online));
                } else {
                    int total = 0;
                    double xp = 0;
                    for (String s : ids) {
                        if (!(Boolean) enabled.invoke(null, s)) continue;
                        double v = e.getValue().getOrDefault(s, 0.0);
                        total += level(v);
                        xp += v;
                    }
                    row.putInt("level", total);
                    row.putDouble("xp", xp);
                }
                rows.add(row);
            }
            CompoundTag tag = new CompoundTag();
            tag.put("rows", rows);
            if (skill != null) tag.putString("skill", skill);
            return tag;
        } catch (Exception e) {
            NekoroMultiplayer.LOGGER.warn("Could not build the skill ranking", e);
            return null;
        }
    }

    private static Map<UUID, Map<String, Double>> all(MinecraftServer server, List<String> ids, long now) throws Exception {
        if (cache != null && now - cacheTime < 10000) {
            // online players change quickly: always fresh
            for (ServerPlayer p : server.getPlayerList().getPlayers()) cache.put(p.getUUID(), online(p, ids));
            return cache;
        }
        Map<UUID, Map<String, Double>> out = new HashMap<>();
        Set<UUID> done = new HashSet<>();
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            out.put(p.getUUID(), online(p, ids));
            done.add(p.getUUID());
        }
        Path dir = server.getWorldPath(LevelResource.PLAYER_DATA_DIR);
        if (Files.isDirectory(dir)) {
            try (var files = Files.list(dir)) {
                for (Path f : (Iterable<Path>) files::iterator) {
                    String name = f.getFileName().toString();
                    if (!name.endsWith(".dat")) continue;
                    UUID id;
                    try {
                        id = UUID.fromString(name.substring(0, name.length() - 4));
                    } catch (IllegalArgumentException ignored) {
                        continue;
                    }
                    if (done.contains(id)) continue;
                    try {
                        CompoundTag xp = NbtIo.readCompressed(f, NbtAccounter.unlimitedHeap())
                                .getCompound("nekororpg").getCompound("xp");
                        Map<String, Double> values = new HashMap<>();
                        for (String s : ids) values.put(s, xp.getDouble(s));
                        out.put(id, values);
                    } catch (Exception ignored) { }
                }
            }
        }
        cache = out;
        cacheTime = now;
        return out;
    }

    private static Map<String, Double> online(ServerPlayer player, List<String> ids) throws Exception {
        Map<String, Double> values = new HashMap<>();
        for (String s : ids) values.put(s, (Double) xpOf.invoke(null, player, s));
        return values;
    }
}
