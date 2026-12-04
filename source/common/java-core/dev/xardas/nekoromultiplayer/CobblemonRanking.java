package dev.xardas.nekoromultiplayer;

import java.io.Reader;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.LevelResource;

/**
 * Cobblemon statistics for the Tab list: Pokedex, catches, shinies, legendary and mythical species, battles
 * (BattleRecords), eggs, evolutions and trades of every player. Online players are read from Cobblemon by reflection (neither mod needs the other), offline players from
 * Cobblemon's files in the world folder (cobblemonplayerdata/ and pokedex/).
 */
public final class CobblemonRanking {
    /** Columns sent to the client: key in the row tag, getter of Cobblemon's PlayerAdvancementData, key in its file. */
    private record Counter(String key, String getter) { }

    private static final Counter[] COUNTERS = {
            new Counter("caught", "TotalCaptureCount"),
            new Counter("shiny", "TotalShinyCaptureCount"),
            new Counter("wins", "TotalBattleVictoryCount"),
            new Counter("pvp_wins", "TotalPvPBattleVictoryCount"),
            new Counter("hatched", "TotalEggsHatched"),
            new Counter("evolved", "TotalEvolvedCount"),
            new Counter("traded", "TotalTradedCount"),
    };
    private static final Gson GSON = new Gson();

    private static boolean tried;
    private static Object manager;
    private static Method genericData, pokedexData;
    /** Ids of legendary and mythical species ("legends" column, user 2026-12-04). */
    private static Set<String> legendIds;
    private static CompoundTag cache;
    private static long cacheTime;

    private CobblemonRanking() { }

    private static synchronized boolean init() {
        if (tried) return manager != null;
        tried = true;
        try {
            Class<?> cobblemon = Class.forName("com.cobblemon.mod.common.Cobblemon", true, CobblemonRanking.class.getClassLoader());
            Object instance = cobblemon.getField("INSTANCE").get(null);
            Object m = cobblemon.getMethod("getPlayerDataManager").invoke(instance);
            genericData = m.getClass().getMethod("getGenericData", ServerPlayer.class);
            pokedexData = m.getClass().getMethod("getPokedexData", ServerPlayer.class);
            legendIds = legends();
            manager = m;
        } catch (ClassNotFoundException e) {
            manager = null;
        } catch (Throwable t) {
            NekoroMultiplayer.LOGGER.warn("Cobblemon found, but its player data could not be read for the Tab list", t);
            manager = null;
        }
        return manager != null;
    }

    /** Every player with Cobblemon data; built at most every 5 seconds. Null without Cobblemon. */
    public static CompoundTag build(MinecraftServer server, long now) {
        if (!init()) return null;
        if (cache != null && now - cacheTime < 5000) return cache;
        Path root = server.getWorldPath(LevelResource.ROOT);
        Path dataDir = root.resolve("cobblemonplayerdata"), dexDir = root.resolve("pokedex");
        Set<UUID> ids = new HashSet<>();
        for (ServerPlayer p : server.getPlayerList().getPlayers()) ids.add(p.getUUID());
        collect(dataDir, ".json", ids);
        Map<UUID, PlayerRecords.Entry> records = PlayerRecords.all(server);

        ListTag rows = new ListTag();
        for (UUID id : ids) {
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
            String prefix = id.toString().substring(0, 2);
            boolean read = online != null && readOnline(online, row);
            if (!read) {
                readFile(dataDir.resolve(prefix).resolve(id + ".json"), row);
                int[] dex = caughtSpecies(dexDir.resolve(prefix).resolve(id + ".nbt"));
                row.putInt("dex", dex[0]);
                row.putInt("legends", dex[1]);
            }
            int[] battles = BattleRecords.of(server, id);
            for (int i = 0; i < battles.length; i++) row.putInt(BattleRecords.KEYS[i], battles[i]);
            row.putUUID("id", id);
            rows.add(row);
        }
        CompoundTag tag = new CompoundTag();
        tag.put("rows", rows);
        cache = tag;
        cacheTime = now;
        return tag;
    }

    /** The players with a file in a folder of two-letter subfolders (Cobblemon's layout). */
    private static void collect(Path dir, String ending, Set<UUID> ids) {
        if (!Files.isDirectory(dir)) return;
        try (var files = Files.walk(dir, 2)) {
            files.forEach(f -> {
                String name = f.getFileName().toString();
                if (!name.endsWith(ending)) return;
                try {
                    ids.add(UUID.fromString(name.substring(0, name.length() - ending.length())));
                } catch (IllegalArgumentException ignored) { }
            });
        } catch (Exception ignored) { }
    }

    private static boolean readOnline(ServerPlayer player, CompoundTag row) {
        try {
            Object general = genericData.invoke(manager, player);
            Object advancements = general.getClass().getMethod("getAdvancementData").invoke(general);
            for (Counter c : COUNTERS) {
                row.putInt(c.key(), (Integer) advancements.getClass().getMethod("get" + c.getter()).invoke(advancements));
            }
            Object dex = pokedexData.invoke(manager, player);
            Map<?, ?> species = (Map<?, ?>) dex.getClass().getMethod("getSpeciesRecords").invoke(dex);
            Method knowledge = null;
            for (Method m : dex.getClass().getMethods()) {
                if (m.getName().equals("getKnowledgeForSpecies") && m.getParameterCount() == 1) knowledge = m;
            }
            int caught = 0, legends = 0;
            if (knowledge != null) {
                for (Object id : species.keySet()) {
                    Object progress = knowledge.invoke(dex, id);
                    if (progress != null && "OWNED".equals(((Enum<?>) progress).name())) {
                        caught++;
                        if (legendIds.contains(id.toString())) legends++;
                    }
                }
            }
            row.putInt("dex", caught);
            row.putInt("legends", legends);
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    private static void readFile(Path file, CompoundTag row) {
        JsonObject advancements = new JsonObject();
        if (Files.exists(file)) {
            try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
                advancements = JsonFile.obj(GSON.fromJson(reader, JsonObject.class), "advancementData");
            } catch (Exception ignored) { }
        }
        for (Counter c : COUNTERS) {
            String key = "total" + c.getter().substring("Total".length());
            row.putInt(c.key(), advancements.has(key) ? advancements.get(key).getAsInt() : 0);
        }
    }

    /** Legendary and mythical species, by Cobblemon's labels. */
    private static Set<String> legends() {
        Set<String> out = new HashSet<>();
        try {
            ClassLoader loader = CobblemonRanking.class.getClassLoader();
            Class<?> list = Class.forName("com.cobblemon.mod.common.api.pokemon.PokemonSpecies", true, loader);
            Class<?> species = Class.forName("com.cobblemon.mod.common.pokemon.Species", true, loader);
            Method labels = species.getMethod("getLabels"), id = species.getMethod("getResourceIdentifier");
            for (Object s : (Iterable<?>) list.getMethod("getImplemented").invoke(null)) {
                for (Object label : (Iterable<?>) labels.invoke(s)) {
                    String l = label.toString();
                    if (l.equals("legendary") || l.equals("mythical")) {
                        out.add(id.invoke(s).toString());
                        break;
                    }
                }
            }
        } catch (Throwable t) {
            NekoroMultiplayer.LOGGER.warn("Could not read Cobblemon's legendary species for the Tab list", t);
        }
        return out;
    }

    /**
     * Species with at least one form caught ("OWNED") in a player's Pokedex file (plain NBT, gzip in case), and how
     * many of them are legendary or mythical.
     */
    private static int[] caughtSpecies(Path file) {
        if (Files.notExists(file)) return new int[2];
        CompoundTag root;
        try {
            root = NbtIo.read(file);
        } catch (Exception e) {
            try {
                root = NbtIo.readCompressed(file, NbtAccounter.unlimitedHeap());
            } catch (Exception ignored) {
                return new int[2];
            }
        }
        if (root == null) return new int[2];
        CompoundTag species = root.getCompound("speciesRecords");
        int caught = 0, legends = 0;
        for (String id : species.getAllKeys()) {
            CompoundTag forms = species.getCompound(id).getCompound("formRecords");
            for (String form : forms.getAllKeys()) {
                if ("OWNED".equals(forms.getCompound(form).getString("knowledge"))) {
                    caught++;
                    if (legendIds.contains(id)) legends++;
                    break;
                }
            }
        }
        return new int[]{caught, legends};
    }
}
