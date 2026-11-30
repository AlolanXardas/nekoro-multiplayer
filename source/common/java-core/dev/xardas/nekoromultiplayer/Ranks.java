package dev.xardas.nekoromultiplayer;

import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.TextColor;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

/** Ranks with a colour (and a prefix), given to players with /rank. Kept in config/Nekoro/Multiplayer/ranks.json. */
public final class Ranks {
    public record Rank(String name, int color, boolean prefix) { }

    /** Distinct colours for players without a rank (player_colors: "auto"). */
    private static final int[] AUTO_COLORS = {
            0x55FFFF, 0xFFAA00, 0x55FF55, 0xFF55FF, 0x5599FF, 0xFFFF55, 0xFF7F50, 0x9B7BFF,
            0x7FFFD4, 0xFF8FB0, 0xB0E050, 0x40C0C0, 0xE0A060, 0xC080FF, 0x80C0FF, 0xF0E68C
    };
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private static final Map<String, Rank> RANKS = new LinkedHashMap<>();
    private static final Map<UUID, String> PLAYERS = new LinkedHashMap<>();
    private static final Map<UUID, String> NAMES = new LinkedHashMap<>();

    private Ranks() { }

    private static Path file() {
        return MultiplayerConfig.dir().resolve("ranks.json");
    }

    public static synchronized void load() {
        RANKS.clear();
        PLAYERS.clear();
        NAMES.clear();
        Path file = file();
        if (Files.notExists(file)) return;
        try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            JsonObject root = GSON.fromJson(reader, JsonObject.class);
            JsonFile.obj(root, "ranks").entrySet().forEach(e -> {
                JsonObject r = e.getValue().getAsJsonObject();
                RANKS.put(e.getKey(), new Rank(e.getKey(), JsonFile.color(JsonFile.string(r, "color", "white"), 0xFFFFFF),
                        JsonFile.bool(r, "prefix", true)));
            });
            JsonFile.obj(root, "players").entrySet().forEach(e -> {
                JsonObject p = e.getValue().getAsJsonObject();
                UUID id = UUID.fromString(e.getKey());
                PLAYERS.put(id, JsonFile.string(p, "rank", ""));
                NAMES.put(id, JsonFile.string(p, "name", ""));
            });
        } catch (Exception e) {
            NekoroMultiplayer.LOGGER.error("Could not read {}", file, e);
        }
    }

    private static synchronized void save() {
        JsonObject root = new JsonObject();
        JsonObject ranks = new JsonObject();
        RANKS.values().forEach(r -> {
            JsonObject o = new JsonObject();
            o.addProperty("color", String.format("#%06X", r.color()));
            o.addProperty("prefix", r.prefix());
            ranks.add(r.name(), o);
        });
        JsonObject players = new JsonObject();
        PLAYERS.forEach((id, rank) -> {
            JsonObject o = new JsonObject();
            o.addProperty("name", NAMES.getOrDefault(id, ""));
            o.addProperty("rank", rank);
            players.add(id.toString(), o);
        });
        root.add("ranks", ranks);
        root.add("players", players);
        try {
            Files.createDirectories(file().getParent());
            Files.writeString(file(), GSON.toJson(root), StandardCharsets.UTF_8);
        } catch (Exception e) {
            NekoroMultiplayer.LOGGER.error("Could not write {}", file(), e);
        }
    }

    public static synchronized Map<String, Rank> ranks() {
        return Map.copyOf(RANKS);
    }

    public static synchronized Map<UUID, String> players() {
        return Map.copyOf(PLAYERS);
    }

    public static synchronized String nameOf(UUID id) {
        return NAMES.getOrDefault(id, id.toString());
    }

    public static synchronized Rank rankOf(UUID id) {
        String name = PLAYERS.get(id);
        return name == null ? null : RANKS.get(name);
    }

    public static synchronized void putRank(String name, int color, boolean prefix) {
        RANKS.put(name, new Rank(name, color, prefix));
        save();
    }

    public static synchronized boolean deleteRank(String name) {
        if (RANKS.remove(name) == null) return false;
        PLAYERS.values().removeIf(name::equals);
        save();
        return true;
    }

    public static synchronized void setRank(UUID id, String playerName, String rank) {
        if (rank == null) {
            PLAYERS.remove(id);
            NAMES.remove(id);
        } else {
            PLAYERS.put(id, rank);
            NAMES.put(id, playerName);
        }
        save();
    }

    /** The player's name with the rank's colour and prefix, or the player's own colour. Server side only. */
    public static Component decorate(Player player, Component name) {
        TextColor existing = name.getStyle().getColor();
        if (existing != null) return name;  // a team or another mod already coloured it
        MultiplayerConfig config = MultiplayerConfig.get();
        Rank rank = rankOf(player.getUUID());
        MutableComponent out = Component.empty();
        if (rank != null) {
            if (rank.prefix() && config.rankPrefix) {
                out.append(Component.literal("[" + rank.name() + "] ").withStyle(s -> s.withColor(rank.color())));
            }
            return out.append(name.copy().withStyle(s -> s.withColor(rank.color())));
        }
        if ("none".equalsIgnoreCase(config.playerColors)) return name;
        int color = "auto".equalsIgnoreCase(config.playerColors)
                ? AUTO_COLORS[Math.floorMod(player.getUUID().hashCode(), AUTO_COLORS.length)]
                : config.fixedPlayerColor;
        return name.copy().withStyle(s -> s.withColor(color));
    }

    /** Sends everybody the new names of these players for the Tab list. */
    public static void refreshTabList(MinecraftServer server, java.util.Collection<ServerPlayer> players) {
        if (players.isEmpty()) return;
        server.getPlayerList().broadcastAll(new ClientboundPlayerInfoUpdatePacket(
                java.util.EnumSet.of(ClientboundPlayerInfoUpdatePacket.Action.UPDATE_DISPLAY_NAME), players));
    }
}
