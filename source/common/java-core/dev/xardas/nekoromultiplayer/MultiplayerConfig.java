package dev.xardas.nekoromultiplayer;

import java.nio.file.Path;

import com.google.gson.JsonObject;

/**
 * Settings from config/Nekoro/Multiplayer/server.json (works on the server) and client.json (the player's own game).
 * Ranks are in ranks.json, written by the /rank command.
 */
public final class MultiplayerConfig {
    private static volatile MultiplayerConfig current;

    // server.json
    public final boolean rankPrefix;
    public final String playerColors;
    public final int fixedPlayerColor;
    public final boolean tabListColors;
    public final boolean unsignedChat;
    public final boolean shareServerInfo;
    public final boolean shareStats;
    public final java.util.List<String> welcomeFirstJoin;
    public final java.util.List<String> welcomeEveryJoin;

    // client.json
    public final boolean chatTime;
    public final boolean chatHeads;
    public final boolean clientUnsignedChat;
    public final String timeFormat;
    public final int timeColor;
    public final boolean timeOnlyPlayerChat;
    public final boolean tabModes;

    private MultiplayerConfig(JsonObject server, JsonObject client) {
        JsonObject chat = JsonFile.obj(server, "chat");
        rankPrefix = JsonFile.bool(chat, "rank_prefix", true);
        playerColors = JsonFile.string(chat, "player_colors", "auto");
        fixedPlayerColor = "auto".equalsIgnoreCase(playerColors) || "none".equalsIgnoreCase(playerColors)
                ? 0xFFFFFF : JsonFile.color(playerColors, 0xFFFFFF);
        tabListColors = JsonFile.bool(chat, "tab_list_colors", true);
        unsignedChat = JsonFile.bool(chat, "unsigned_chat", true);
        JsonObject tab = JsonFile.obj(server, "tab");
        shareServerInfo = JsonFile.bool(tab, "share_server_info", true);
        shareStats = JsonFile.bool(tab, "share_stats", true);
        JsonObject welcome = JsonFile.obj(server, "welcome");
        welcomeFirstJoin = JsonFile.strings(welcome, "first_join");
        welcomeEveryJoin = JsonFile.strings(welcome, "every_join");

        JsonObject clientChat = JsonFile.obj(client, "chat");
        chatTime = JsonFile.bool(clientChat, "time", true);
        timeFormat = JsonFile.string(clientChat, "time_format", "HH:mm:ss");
        chatHeads = JsonFile.bool(clientChat, "heads", true);
        clientUnsignedChat = JsonFile.bool(clientChat, "unsigned_chat", true);
        timeColor = JsonFile.color(JsonFile.string(clientChat, "time_color", "#AAAAAA"), 0xAAAAAA);
        timeOnlyPlayerChat = JsonFile.bool(clientChat, "time_only_player_chat", false);
        JsonObject clientTab = JsonFile.obj(client, "tab");
        tabModes = JsonFile.bool(clientTab, "modes", true);
    }

    public static MultiplayerConfig get() {
        if (current == null) load();
        return current;
    }

    public static Path dir() {
        return Platform.INSTANCE.configDir().resolve("Nekoro").resolve("Multiplayer");
    }

    public static synchronized void load() {
        Path dir = dir();
        current = new MultiplayerConfig(JsonFile.read(dir.resolve("server.json"), DEFAULT_SERVER),
                JsonFile.read(dir.resolve("client.json"), DEFAULT_CLIENT));
    }

    private static final String DEFAULT_SERVER = """
            // Nekoro Multiplayer: settings of the server (in single player: of your world). /reload applies changes.
            // Ranks are made with the /rank command and kept in ranks.json.
            {
              "chat": {
                // "[Rank] " before the names of players with a rank that has a prefix
                "rank_prefix": true,
                // color of names of players without a rank: "auto" gives every player their own color,
                // "none" keeps the normal white, or one color for everybody like "#55FFFF" or "aqua"
                "player_colors": "auto",
                // the same colors and prefixes in the Tab player list
                "tab_list_colors": true,
                // player messages without Mojang's signatures (the server does not require them; names and heads stay)
                "unsigned_chat": true
              },
              "tab": {
                // TPS, tick times, mobs and chunks of each dimension (Tab, then the arrow keys)
                "share_server_info": true,
                // play time, deaths, kills and last visit of every player who ever joined
                "share_stats": true
              },
              "welcome": {
                // chat lines for a player who joins for the first time, one text per line, for example:
                // ["&6Welcome, {player}!", "&7This is a test server. Rules and news: https://example.com"]
                // {player} = the player's name, {online} = players online, &a &l ... = color and format codes
                // (the same as Minecraft's § codes), links starting with https:// can be clicked
                "first_join": [],
                // chat lines for every player at every join
                "every_join": []
              }
            }
            """;

    private static final String DEFAULT_CLIENT = """
            // Nekoro Multiplayer: settings of your own game.
            {
              "chat": {
                // the time before each chat message, in your computer's time zone
                "time": true,
                // HH:mm:ss = 21:05:30, HH:mm = 21:05, hh:mm a = 09:05 PM
                "time_format": "HH:mm:ss",
                "time_color": "#AAAAAA",
                // true: only messages written by players get the time, not server messages
                "time_only_player_chat": false,
                // the head of the player who wrote the message, after the time (remove the Chat Heads mod, or you get two)
                "heads": true,
                // do not sign your messages on servers that do not require it, and no gray bar beside unsigned messages
                "unsigned_chat": true
              },
              "tab": {
                // while Tab is held: left/right arrows switch between Players, Server and Stats, up/down scroll the list
                "modes": true
              }
            }
            """;
}
