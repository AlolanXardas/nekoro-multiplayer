package dev.xardas.nekoromultiplayer.client;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import dev.xardas.nekoromultiplayer.MultiplayerConfig;
import dev.xardas.nekoromultiplayer.Platform;
import dev.xardas.nekoromultiplayer.TabPayloads;

/**
 * Tab list modes: Players (the normal list), Server and Stats, then with Nekoro RPG the total level and one ranking
 * per skill. While Tab is held, the left/right arrow keys switch the mode and up/down scroll the list.
 */
public final class TabModes {
    private static final int PLAYERS = 0;
    private static final int[] ARROWS = {GLFW.GLFW_KEY_LEFT, GLFW.GLFW_KEY_RIGHT, GLFW.GLFW_KEY_UP, GLFW.GLFW_KEY_DOWN};
    private static final String[] NAMES = {"players", "server", "stats"};
    private static final int ROW = 10;
    private static final String POKEMON_SKILL = "taming";

    /** Index into modes(). */
    private static int mode = PLAYERS;
    private static int scroll;
    private static int requestTimer;
    private static boolean noServerMod;
    /** Data by the mode's number (TabPayloads.MODE_...). */
    private static final Map<Integer, CompoundTag> DATA = new HashMap<>();
    private static boolean rpgTried;
    private static java.lang.reflect.Method rpgShown, rpgAll;
    private static final int[] held = new int[ARROWS.length];

    private TabModes() { }

    public static void receive(int dataMode, CompoundTag data) {
        if (dataMode > 0) DATA.put(dataMode, data);
    }

    /** The mode numbers to switch through: Players, Server, Stats and, with Nekoro RPG, its rankings. */
    private static List<Integer> modes() {
        List<Integer> out = new ArrayList<>(List.of(PLAYERS, TabPayloads.MODE_SERVER, TabPayloads.MODE_STATS));
        List<String> shown = rpgSkills();
        // with Nekoro RPG the Pokemon columns are part of its Pokemon skill's ranking (user, 2026-12-03)
        if (cobblemon() && !shown.contains(POKEMON_SKILL)) out.add(TabPayloads.MODE_POKEMON);
        if (!shown.isEmpty()) {
            out.add(TabPayloads.MODE_RPG_TOTAL);
            List<String> all = rpgAllSkills();
            for (String id : shown) {
                int index = all.indexOf(id);
                if (index >= 0) out.add(TabPayloads.MODE_RPG_SKILL + index);
            }
        }
        return out;
    }

    private static int current() {
        List<Integer> modes = modes();
        if (mode >= modes.size()) mode = PLAYERS;
        return modes.get(mode);
    }

    private static Boolean cobblemon;

    /** Whether Cobblemon is installed (only looked up, not loaded). */
    private static boolean cobblemon() {
        if (cobblemon == null) {
            try {
                Class.forName("com.cobblemon.mod.common.Cobblemon", false, TabModes.class.getClassLoader());
                cobblemon = true;
            } catch (Throwable t) {
                cobblemon = false;
            }
        }
        return cobblemon;
    }

    @SuppressWarnings("unchecked")
    private static List<String> rpgSkills() {
        if (!rpgInit()) return List.of();
        try {
            return (List<String>) rpgShown.invoke(null);
        } catch (Exception e) {
            return List.of();
        }
    }

    @SuppressWarnings("unchecked")
    private static List<String> rpgAllSkills() {
        if (!rpgInit()) return List.of();
        try {
            return (List<String>) rpgAll.invoke(null);
        } catch (Exception e) {
            return List.of();
        }
    }

    /** Nekoro RPG's client API, through reflection (neither mod needs the other). */
    private static boolean rpgInit() {
        if (rpgTried) return rpgShown != null;
        rpgTried = true;
        try {
            ClassLoader loader = TabModes.class.getClassLoader();
            rpgShown = Class.forName("dev.xardas.nekororpg.api.RpgClientApi", true, loader).getMethod("shownSkills");
            rpgAll = Class.forName("dev.xardas.nekororpg.api.RpgApi", true, loader).getMethod("skillIds");
        } catch (Throwable t) {
            rpgShown = null;
        }
        return rpgShown != null;
    }

    private static Component modeName(int id) {
        if (id == TabPayloads.MODE_RPG_TOTAL) return Component.translatable("nekoromultiplayer.tab.skills_total");
        if (id == TabPayloads.MODE_POKEMON) return Component.translatable("nekoromultiplayer.tab.pokemon");
        if (id >= TabPayloads.MODE_RPG_SKILL) {
            List<String> all = rpgAllSkills();
            int index = id - TabPayloads.MODE_RPG_SKILL;
            return index < all.size() ? Component.translatable("nekororpg.skill." + all.get(index)) : Component.literal("?");
        }
        return Component.translatable("nekoromultiplayer.tab." + NAMES[id]);
    }

    /** Arrow keys while Tab is held, and asking the server for the shown mode's data. Called every client tick. */
    public static void tick() {
        Minecraft minecraft = Minecraft.getInstance();
        boolean tabDown = MultiplayerConfig.get().tabModes && minecraft.screen == null && minecraft.level != null
                && minecraft.options.keyPlayerList.isDown();
        if (!tabDown) {
            java.util.Arrays.fill(held, 0);
            requestTimer = 0;
            return;
        }
        long window = minecraft.getWindow().getWindow();
        for (int i = 0; i < ARROWS.length; i++) {
            if (!InputConstants.isKeyDown(window, ARROWS[i])) {
                held[i] = 0;
                continue;
            }
            held[i]++;
            // a press acts at once; holding up/down repeats after a moment
            boolean act = held[i] == 1 || (i >= 2 && held[i] > 8 && held[i] % 2 == 0);
            if (!act) continue;
            switch (i) {
                case 0 -> setMode(mode - 1);
                case 1 -> setMode(mode + 1);
                case 2 -> scroll = Math.max(0, scroll - 1);
                default -> scroll++;
            }
        }
        int id = current();
        if (id != PLAYERS && requestTimer-- <= 0) {
            requestTimer = 20;
            noServerMod = !Platform.INSTANCE.sendToServer(new TabPayloads.Request(id));
        }
    }

    private static void setMode(int newMode) {
        mode = Math.floorMod(newMode, modes().size());
        scroll = 0;
        requestTimer = 0;
    }

    /** "◀ Players ▶" at the top of the screen. */
    public static void renderModeBar(GuiGraphics graphics, int width) {
        if (!MultiplayerConfig.get().tabModes) return;
        Font font = Minecraft.getInstance().font;
        Component bar = Component.literal("◀ ").withStyle(ChatFormatting.GRAY)
                .append(modeName(current()).copy().withStyle(ChatFormatting.WHITE))
                .append(Component.literal(" ▶").withStyle(ChatFormatting.GRAY));
        int w = font.width(bar);
        graphics.fill(width / 2 - w / 2 - 3, 0, width / 2 + w / 2 + 3, 10, 0x80000000);
        graphics.drawString(font, bar, width / 2 - w / 2, 1, 0xFFFFFFFF, false);
    }

    /** Draws every mode but Players; false in Players mode, so the normal list is drawn. */
    public static boolean renderInstead(GuiGraphics graphics, int width) {
        int id = current();
        if (!MultiplayerConfig.get().tabModes || id == PLAYERS) return false;
        renderModeBar(graphics, width);
        Font font = Minecraft.getInstance().font;
        CompoundTag data = DATA.get(id);
        Component message = null;
        if (noServerMod) message = Component.translatable("nekoromultiplayer.tab.no_server_mod");
        else if (data == null) message = Component.translatable("nekoromultiplayer.tab.loading");
        else if (data.getBoolean("disabled")) message = Component.translatable("nekoromultiplayer.tab.disabled");
        if (message != null) {
            int w = font.width(message);
            graphics.fill(width / 2 - w / 2 - 4, 12, width / 2 + w / 2 + 4, 24, 0x80000000);
            graphics.drawString(font, message, width / 2 - w / 2, 14, 0xFFFFFFFF, false);
            return true;
        }
        List<Component[]> rows = id == TabPayloads.MODE_SERVER ? serverRows(data)
                : id == TabPayloads.MODE_STATS ? statsRows(data)
                : id == TabPayloads.MODE_POKEMON ? pokemonRows(data) : skillRows(data);
        drawTable(graphics, font, width, rows);
        return true;
    }

    /** First row is the header; columns are sized to their widest cell. */
    private static void drawTable(GuiGraphics graphics, Font font, int width, List<Component[]> rows) {
        int columns = rows.get(0).length;
        int[] widths = new int[columns];
        for (Component[] row : rows) {
            for (int c = 0; c < columns; c++) widths[c] = Math.max(widths[c], font.width(row[c]));
        }
        int gap = 12;
        int total = -gap;
        for (int w : widths) total += w + gap;
        int screenHeight = Minecraft.getInstance().getWindow().getGuiScaledHeight();
        int visible = Math.max(1, (screenHeight - 40) / ROW - 1);
        int bodyRows = rows.size() - 1;
        scroll = Math.max(0, Math.min(scroll, bodyRows - visible));
        int shown = Math.min(visible, bodyRows);
        int left = width / 2 - total / 2;
        int top = 13;
        int bottom = top + (shown + 1) * ROW + 1;
        graphics.fill(left - 4, top - 2, left + total + 4, bottom, 0x80000000);
        // thin lines between the columns, through the header and every row
        int lineX = left;
        for (int c = 0; c < columns - 1; c++) {
            lineX += widths[c] + gap;
            int x = lineX - gap / 2 - 1;
            graphics.fill(x, top - 2, x + 1, bottom, 0x60FFFFFF);
        }
        drawRow(graphics, font, rows.get(0), widths, left, top, gap);
        for (int i = 0; i < shown; i++) {
            int y = top + (i + 1) * ROW;
            graphics.fill(left - 2, y - 1, left + total + 2, y + ROW - 2, 0x20FFFFFF);
            drawRow(graphics, font, rows.get(1 + scroll + i), widths, left, y, gap);
        }
        if (bodyRows > visible) {
            String more = (scroll + 1) + "-" + (scroll + shown) + " / " + bodyRows + "  ▲▼";
            graphics.drawString(font, more, left + total - font.width(more), top + (shown + 1) * ROW + 2, 0xFFAAAAAA, true);
        }
    }

    private static void drawRow(GuiGraphics graphics, Font font, Component[] row, int[] widths, int left, int y, int gap) {
        int x = left;
        for (int c = 0; c < row.length; c++) {
            // every cell in the middle of its column
            int cx = x + (widths[c] - font.width(row[c])) / 2;
            graphics.drawString(font, row[c], cx, y, 0xFFFFFFFF, true);
            x += widths[c] + gap;
        }
    }

    private static List<Component[]> serverRows(CompoundTag data) {
        List<Component[]> rows = new ArrayList<>();
        rows.add(header("dimension", "tps", "ms", "entities", "chunks", "players"));
        double mspt = data.getDouble("mspt");
        int entities = 0, chunks = 0;
        for (Tag t : data.getList("levels", Tag.TAG_COMPOUND)) {
            entities += ((CompoundTag) t).getInt("entities");
            chunks += ((CompoundTag) t).getInt("chunks");
        }
        rows.add(new Component[]{Component.translatable("nekoromultiplayer.tab.whole_server").withStyle(ChatFormatting.BOLD),
                tps(mspt), ms(mspt), number(entities), number(chunks), number(data.getInt("players"))});
        for (Tag t : data.getList("levels", Tag.TAG_COMPOUND)) {
            CompoundTag l = (CompoundTag) t;
            double levelMs = l.getDouble("mspt");
            rows.add(new Component[]{Component.literal(dimensionName(l.getString("id"))), tps(levelMs), ms(levelMs),
                    number(l.getInt("entities")), number(l.getInt("chunks")), number(l.getInt("players"))});
        }
        return rows;
    }

    private static List<Component[]> statsRows(CompoundTag data) {
        List<CompoundTag> players = new ArrayList<>();
        for (Tag t : data.getList("rows", Tag.TAG_COMPOUND)) players.add((CompoundTag) t);
        players.sort(Comparator.<CompoundTag>comparingInt(p -> p.getBoolean("online") ? 0 : 1)
                .thenComparing(p -> -p.getLong("last_seen"))
                .thenComparing(p -> p.getString("name").toLowerCase(Locale.ROOT)));
        long now = data.getLong("now");
        List<Component[]> rows = new ArrayList<>();
        rows.add(header("player", "last_seen", "play_time", "pve", "pvp", "deaths", "deaths_per_hour"));
        for (CompoundTag p : players) {
            Component name = Component.literal(p.getString("name"));
            if (p.contains("color")) name = name.copy().withStyle(s -> s.withColor(p.getInt("color")));
            int ticks = p.getInt("play_time");
            int deaths = p.getInt("deaths");
            double hours = ticks / 72000.0;
            // PvE and PvP: kills and deaths against mobs and players; Deaths counts every death
            rows.add(new Component[]{name, lastSeen(p, now), Component.literal(duration(ticks)),
                    pair(p, "pve"), pair(p, "pvp"), withSymbol(Component.literal(compact(deaths)), "deaths"),
                    Component.literal(hours < 0.01 ? "-" : String.format(Locale.ROOT, "%.2f", deaths / hours))});
        }
        if (players.isEmpty()) rows.add(new Component[]{Component.literal("-"), Component.literal(""), Component.literal(""),
                Component.literal(""), Component.literal(""), Component.literal(""), Component.literal("")});
        return rows;
    }

    /**
     * Nekoro RPG: place, player, level (or total level) with the total XP in brackets, then the skill's statistic
     * columns (Taming: the Cobblemon columns); best first.
     */
    private static List<Component[]> skillRows(CompoundTag data) {
        String skill = data.getString("skill");
        List<String> extra = POKEMON_SKILL.equals(skill) && cobblemon() ? pokemonColumns()
                : MultiplayerConfig.get().skillColumns.getOrDefault(skill, List.of());
        List<CompoundTag> players = new ArrayList<>();
        for (Tag t : data.getList("rows", Tag.TAG_COMPOUND)) players.add((CompoundTag) t);
        players.sort(Comparator.<CompoundTag>comparingInt(p -> -p.getInt("level"))
                .thenComparingDouble(p -> -p.getDouble("xp"))
                .thenComparing(p -> p.getString("name").toLowerCase(Locale.ROOT)));
        List<Component[]> rows = new ArrayList<>();
        List<String> keys = new ArrayList<>(List.of("rank", "player", "level"));
        keys.addAll(extra);
        rows.add(header(keys.toArray(String[]::new)));
        // the total level is colored by the average level of the shown skills
        int skills = current() == TabPayloads.MODE_RPG_TOTAL ? Math.max(1, rpgSkills().size()) : 1;
        int place = 0;
        for (CompoundTag p : players) {
            place++;
            int level = p.getInt("level");
            Component[] row = new Component[keys.size()];
            row[0] = Component.literal(place + ".").withStyle(medal(place));
            row[1] = playerName(p);
            // the level, then all XP ever earned in the skill, shortened: "12 (35k)" (user, 2026-12-04)
            row[2] = Component.literal(Integer.toString(level)).withStyle(s -> s.withColor(levelColor((double) level / skills)))
                    .append(Component.literal(" (" + compact(p.getDouble("xp")) + ")").withStyle(ChatFormatting.GRAY));
            for (int i = 0; i < extra.size(); i++) row[3 + i] = cell(extra.get(i), p);
            rows.add(row);
        }
        if (players.isEmpty()) {
            Component[] row = new Component[keys.size()];
            java.util.Arrays.fill(row, Component.literal(""));
            row[0] = Component.literal("-");
            rows.add(row);
        }
        return rows;
    }

    private static final List<String> KNOWN_COLUMNS = List.of("dex", "caught", "shiny", "legends", "pve", "pvp", "hatched",
            "evolved", "traded", "wins", "pvp_wins");

    /** The Cobblemon columns chosen in client.json (unknown names left out). */
    private static List<String> pokemonColumns() {
        List<String> out = new ArrayList<>();
        for (String c : MultiplayerConfig.get().pokemonColumns) if (KNOWN_COLUMNS.contains(c) && !out.contains(c)) out.add(c);
        return out;
    }

    /** One cell of a ranking: Cobblemon counters, PvE/PvP pairs, damage in hearts, distances, counts. */
    private static Component cell(String column, CompoundTag p) {
        if (column.equals("pve") || column.equals("pvp")) return pair(p, column);
        long value = p.getLong(column);
        return switch (column) {
            // shinies in gold, so they stand out
            case "shiny" -> value > 0 ? withSymbol(Component.literal(compact(value)).withStyle(ChatFormatting.GOLD), column)
                    : Component.literal("0");
            // legendary and mythical species, a star like shinies but purple
            case "legends" -> value > 0 ? withSymbol(Component.literal(compact(value)).withStyle(ChatFormatting.LIGHT_PURPLE), column)
                    : Component.literal("0");
            // damage statistics are in tenths of health points; a heart is two
            case "dealt", "taken", "blocked" -> withSymbol(Component.literal(compact(value / 20.0)), column);
            case "distance", "sprinted", "swum" -> Component.literal(distance(value));
            default -> withSymbol(Component.literal(compact(value)), column);
        };
    }

    /**
     * Small colored signs after some numbers (user, 2026-12-03: he liked the red heart and wants to see more). All are
     * characters of Minecraft's font, no textures.
     */
    private static final Map<String, Component> SYMBOLS = Map.ofEntries(
            Map.entry("dealt", Component.literal("\u2764").withStyle(ChatFormatting.RED)),            // heart
            Map.entry("taken", Component.literal("\u2764").withStyle(ChatFormatting.RED)),
            Map.entry("blocked", Component.literal("\u26E8").withStyle(ChatFormatting.AQUA)),         // shield
            Map.entry("kills", Component.literal("\u2694").withStyle(ChatFormatting.GOLD)),           // crossed swords
            Map.entry("deaths", Component.literal("\u2620").withStyle(ChatFormatting.GRAY)),          // skull
            Map.entry("mined", Component.literal("\u26CF").withStyle(ChatFormatting.GRAY)),           // pickaxe
            Map.entry("chopped", Component.literal("\u2663").withStyle(ChatFormatting.DARK_GREEN)),   // tree
            Map.entry("harvested", Component.literal("\u273F").withStyle(ChatFormatting.YELLOW)),     // flower
            Map.entry("shots", Component.literal("\u27B6").withStyle(ChatFormatting.WHITE)),          // arrow
            Map.entry("jumps", Component.literal("\u2191").withStyle(ChatFormatting.WHITE)),          // up arrow
            Map.entry("bred", Component.literal("\u2665").withStyle(ChatFormatting.LIGHT_PURPLE)),    // small heart
            Map.entry("enchanted", Component.literal("\u2726").withStyle(ChatFormatting.LIGHT_PURPLE)), // sparkle
            Map.entry("shiny", Component.literal("\u2605").withStyle(ChatFormatting.GOLD)),           // star
            Map.entry("legends", Component.literal("\u2605").withStyle(ChatFormatting.LIGHT_PURPLE)));

    private static Component withSymbol(net.minecraft.network.chat.MutableComponent number, String column) {
        Component symbol = SYMBOLS.get(column);
        return symbol == null ? number : number.append(Component.literal(" ")).append(symbol.copy());
    }

    /** wins:losses in green and red (columns name_w and name_l). */
    private static Component pair(CompoundTag p, String name) {
        return Component.literal(compact(p.getLong(name + "_w"))).withStyle(ChatFormatting.GREEN)
                .append(Component.literal(":").withStyle(ChatFormatting.GRAY))
                .append(Component.literal(compact(p.getLong(name + "_l"))).withStyle(ChatFormatting.RED));
    }

    private static final String[] UNITS = {"", "k", "M", "B", "T"};

    /** 999, 1.2k, 35k, 1.2M, 35M ... rounded down, so nobody is shown more than they have. */
    static String compact(double value) {
        if (value < 0) return "-" + compact(-value);
        int unit = 0;
        while (value >= 1000 && unit < UNITS.length - 1) {
            value /= 1000;
            unit++;
        }
        if (unit == 0) return Long.toString((long) Math.floor(value));
        double shown = value < 10 ? Math.floor(value * 10) / 10 : Math.floor(value);
        String text = shown == Math.floor(shown) ? Long.toString((long) shown) : String.format(Locale.ROOT, "%.1f", shown);
        return text + UNITS[unit];
    }

    /** Centimeters as meters or kilometers. */
    private static String distance(long cm) {
        double meters = cm / 100.0;
        return meters < 1000 ? compact(meters) + " m" : compact(meters / 1000) + " km";
    }

    /** Cobblemon without Nekoro RPG: place, player and the counters; the most species in the Dex first. */
    private static List<Component[]> pokemonRows(CompoundTag data) {
        List<CompoundTag> players = new ArrayList<>();
        for (Tag t : data.getList("rows", Tag.TAG_COMPOUND)) players.add((CompoundTag) t);
        players.sort(Comparator.<CompoundTag>comparingInt(p -> -p.getInt("dex"))
                .thenComparingInt(p -> -p.getInt("caught"))
                .thenComparing(p -> p.getString("name").toLowerCase(Locale.ROOT)));
        List<Component[]> rows = new ArrayList<>();
        List<String> columns = pokemonColumns();
        String[] header = new String[columns.size() + 2];
        header[0] = "rank";
        header[1] = "player";
        for (int i = 0; i < columns.size(); i++) header[i + 2] = columns.get(i);
        rows.add(header(header));
        int place = 0;
        for (CompoundTag p : players) {
            place++;
            Component[] row = new Component[header.length];
            row[0] = Component.literal(place + ".").withStyle(medal(place));
            row[1] = playerName(p);
            for (int i = 0; i < columns.size(); i++) row[i + 2] = cell(columns.get(i), p);
            rows.add(row);
        }
        if (players.isEmpty()) {
            Component[] row = new Component[header.length];
            java.util.Arrays.fill(row, Component.literal(""));
            row[0] = Component.literal("-");
            rows.add(row);
        }
        return rows;
    }

    /** The player's name in their rank color, with a green dot when online. */
    private static Component playerName(CompoundTag p) {
        Component name = Component.literal(p.getString("name"));
        if (p.contains("color")) name = name.copy().withStyle(s -> s.withColor(p.getInt("color")));
        if (p.getBoolean("online")) name = name.copy().append(Component.literal(" ●").withStyle(ChatFormatting.GREEN));
        return name;
    }

    private static ChatFormatting medal(int place) {
        return place == 1 ? ChatFormatting.GOLD : place == 2 ? ChatFormatting.WHITE
                : place == 3 ? ChatFormatting.RED : ChatFormatting.GRAY;
    }

    private static final int[] LEVEL_COLORS = {0x55FF55, 0xFFFF55, 0xFFAA00, 0xFF5555};

    /** Level 1 green through yellow and orange to red at 100; above 100 purple; 0 gray. */
    private static int levelColor(double level) {
        if (level <= 0) return 0xAAAAAA;
        if (level > 100) return 0xC070FF;
        double pos = (Math.min(100, level) - 1) / 99.0 * (LEVEL_COLORS.length - 1);
        int i = Math.min(LEVEL_COLORS.length - 2, (int) pos);
        double t = pos - i;
        int a = LEVEL_COLORS[i], b = LEVEL_COLORS[i + 1];
        int r = (int) Math.round(((a >> 16) & 0xFF) * (1 - t) + ((b >> 16) & 0xFF) * t);
        int g = (int) Math.round(((a >> 8) & 0xFF) * (1 - t) + ((b >> 8) & 0xFF) * t);
        int bl = (int) Math.round((a & 0xFF) * (1 - t) + (b & 0xFF) * t);
        return (r << 16) | (g << 8) | bl;
    }

    private static Component[] header(String... keys) {
        Component[] row = new Component[keys.length];
        for (int i = 0; i < keys.length; i++) {
            row[i] = Component.translatable("nekoromultiplayer.tab.column." + keys[i]).withStyle(ChatFormatting.GRAY);
        }
        return row;
    }

    private static Component number(int value) {
        return Component.literal(Integer.toString(value));
    }

    private static Component tps(double mspt) {
        double tps = mspt <= 0 ? 20 : Math.min(20, 1000 / mspt);
        ChatFormatting color = tps >= 19.5 ? ChatFormatting.GREEN : tps >= 15 ? ChatFormatting.YELLOW : ChatFormatting.RED;
        return Component.literal(String.format(Locale.ROOT, "%.1f", tps)).withStyle(color);
    }

    private static Component ms(double mspt) {
        ChatFormatting color = mspt <= 40 ? ChatFormatting.GREEN : mspt <= 50 ? ChatFormatting.YELLOW : ChatFormatting.RED;
        return Component.literal(String.format(Locale.ROOT, "%.1f", mspt)).withStyle(color);
    }

    private static Component lastSeen(CompoundTag p, long now) {
        if (p.getBoolean("online")) return Component.translatable("nekoromultiplayer.tab.online").withStyle(ChatFormatting.GREEN);
        long seen = p.getLong("last_seen");
        if (seen <= 0) return Component.literal("-");
        long minutes = Math.max(0, (now - seen) / 60000);
        String ago = minutes < 1 ? "<1 min" : minutes < 60 ? minutes + " min"
                : minutes < 60 * 24 ? (minutes / 60) + " h" : (minutes / 1440) + " d";
        return Component.translatable("nekoromultiplayer.tab.ago", ago);
    }

    /** Play time: 45 min, then hours (1.1 h, 15 h), then days (1.5 d, 12 d); rounded down (user, 2026-12-04). */
    private static String duration(int ticks) {
        long minutes = ticks / 1200L;
        if (minutes < 60) return minutes + " min";
        double hours = minutes / 60.0;
        if (hours < 24) return shortNumber(hours) + " h";
        return shortNumber(hours / 24) + " d";
    }

    /** One decimal below 10 (1.1), whole numbers above (15), rounded down. */
    private static String shortNumber(double value) {
        if (value >= 10) return Long.toString((long) Math.floor(value));
        double shown = Math.floor(value * 10) / 10;
        return shown == Math.floor(shown) ? Long.toString((long) shown) : String.format(Locale.ROOT, "%.1f", shown);
    }

    /** minecraft:the_nether → The Nether; other mods' dimensions the same way. */
    private static String dimensionName(String id) {
        String path = id.substring(id.indexOf(':') + 1);
        path = path.substring(path.lastIndexOf('/') + 1);
        StringBuilder out = new StringBuilder();
        for (String word : path.split("_")) {
            if (word.isEmpty()) continue;
            if (!out.isEmpty()) out.append(' ');
            out.append(Character.toUpperCase(word.charAt(0))).append(word.substring(1));
        }
        return out.toString();
    }
}
