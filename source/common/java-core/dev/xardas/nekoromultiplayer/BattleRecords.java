package dev.xardas.nekoromultiplayer;

import java.io.Reader;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.LevelResource;

/**
 * Cobblemon battles of every player for the Tab list (user, 2026-12-03): PvE (wild Pokemon and NPC trainers) and PvP
 * wins and losses. Cobblemon itself only counts wins and has no draws; fleeing counts as nothing (user). Kept in <world>/data/nekoromultiplayer_battles.json. Cobblemon's events are reached by
 * reflection, so neither mod needs the other.
 */
public final class BattleRecords {
    public static final String[] KEYS = {"pve_w", "pve_l", "pvp_w", "pvp_l"};

    private static final Gson GSON = new Gson();
    private static final Map<UUID, int[]> COUNTS = new HashMap<>();
    private static MinecraftServer server;
    private static Path loadedFrom;
    private static boolean subscribed;
    private static Method actors, type, playerIds, winners, losers, wildCapture;

    private BattleRecords() { }

    /** At every server start; subscribes to Cobblemon's battle events once, when Cobblemon is installed. */
    public static synchronized void serverStarting(MinecraftServer started) {
        server = started;
        if (subscribed) return;
        subscribed = true;
        try {
            ClassLoader loader = BattleRecords.class.getClassLoader();
            Class<?> events = Class.forName("com.cobblemon.mod.common.api.events.CobblemonEvents", true, loader);
            Class<?> battle = Class.forName("com.cobblemon.mod.common.api.battles.model.PokemonBattle", true, loader);
            Class<?> actor = Class.forName("com.cobblemon.mod.common.api.battles.model.actor.BattleActor", true, loader);
            Class<?> victory = Class.forName("com.cobblemon.mod.common.api.events.battles.BattleVictoryEvent", true, loader);
            actors = battle.getMethod("getActors");
            type = actor.getMethod("getType");
            playerIds = actor.getMethod("getPlayerUUIDs");
            winners = victory.getMethod("getWinners");
            losers = victory.getMethod("getLosers");
            wildCapture = victory.getMethod("getWasWildCapture");
            Method victoryBattle = victory.getMethod("getBattle");
            subscribe(events.getField("BATTLE_VICTORY").get(null), event -> {
                try {
                    victory(victoryBattle.invoke(event), event);
                } catch (Throwable t) {
                    NekoroMultiplayer.LOGGER.warn("Could not count a Cobblemon battle", t);
                }
            });
        } catch (ClassNotFoundException e) {
            // no Cobblemon
        } catch (Throwable t) {
            NekoroMultiplayer.LOGGER.warn("Cobblemon found, but its battles cannot be counted for the Tab list", t);
        }
    }

    private static void subscribe(Object observable, Consumer<Object> listener) throws Exception {
        observable.getClass().getMethod("subscribe", Consumer.class).invoke(observable, listener);
    }

    private static void victory(Object battle, Object event) throws Exception {
        boolean pvp = pvp(battle);
        if ((Boolean) wildCapture.invoke(event)) {
            // a caught wild Pokemon ends the battle: a win for the players in it
            for (Object a : (Iterable<?>) actors.invoke(battle)) {
                if (isPlayer(a)) for (UUID id : ids(a)) add(id, 0);
            }
            return;
        }
        for (Object a : (List<?>) winners.invoke(event)) {
            if (isPlayer(a)) for (UUID id : ids(a)) add(id, pvp ? 2 : 0);
        }
        for (Object a : (List<?>) losers.invoke(event)) {
            if (isPlayer(a)) for (UUID id : ids(a)) add(id, pvp ? 3 : 1);
        }
    }

    /** A battle with two or more players. */
    private static boolean pvp(Object battle) throws Exception {
        int players = 0;
        for (Object a : (Iterable<?>) actors.invoke(battle)) if (isPlayer(a)) players++;
        return players >= 2;
    }

    private static boolean isPlayer(Object actor) throws Exception {
        return "PLAYER".equals(((Enum<?>) type.invoke(actor)).name());
    }

    private static Set<UUID> ids(Object actor) throws Exception {
        Set<UUID> out = new LinkedHashSet<>();
        for (Object id : (Iterable<?>) playerIds.invoke(actor)) out.add((UUID) id);
        return out;
    }

    private static synchronized void add(UUID id, int index) {
        if (server == null) return;
        ensureLoaded(server);
        COUNTS.computeIfAbsent(id, k -> new int[KEYS.length])[index]++;
        Path file = file(server);
        try {
            JsonObject root = new JsonObject();
            COUNTS.forEach((player, counts) -> {
                JsonObject o = new JsonObject();
                for (int i = 0; i < KEYS.length; i++) o.addProperty(KEYS[i], counts[i]);
                root.add(player.toString(), o);
            });
            Files.createDirectories(file.getParent());
            Files.writeString(file, GSON.toJson(root), StandardCharsets.UTF_8);
        } catch (Exception e) {
            NekoroMultiplayer.LOGGER.error("Could not write {}", file, e);
        }
    }

    /** The counts of a player (KEYS order), zeros when none. */
    public static synchronized int[] of(MinecraftServer from, UUID id) {
        ensureLoaded(from);
        int[] counts = COUNTS.get(id);
        return counts == null ? new int[KEYS.length] : counts.clone();
    }

    private static Path file(MinecraftServer from) {
        return from.getWorldPath(LevelResource.ROOT).resolve("data").resolve("nekoromultiplayer_battles.json");
    }

    private static void ensureLoaded(MinecraftServer from) {
        Path file = file(from);
        if (file.equals(loadedFrom)) return;
        COUNTS.clear();
        loadedFrom = file;
        if (Files.notExists(file)) return;
        try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            JsonObject root = GSON.fromJson(reader, JsonObject.class);
            root.entrySet().forEach(e -> {
                JsonObject o = e.getValue().getAsJsonObject();
                int[] counts = new int[KEYS.length];
                for (int i = 0; i < KEYS.length; i++) counts[i] = o.has(KEYS[i]) ? o.get(KEYS[i]).getAsInt() : 0;
                COUNTS.put(UUID.fromString(e.getKey()), counts);
            });
        } catch (Exception e) {
            NekoroMultiplayer.LOGGER.error("Could not read {}", file, e);
        }
    }
}
