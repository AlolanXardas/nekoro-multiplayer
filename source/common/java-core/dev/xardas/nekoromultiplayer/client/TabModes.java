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

    /** Draws the Server or Stats mode; false in Players mode, so the normal list is drawn. */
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
                : id == TabPayloads.MODE_STATS ? statsRows(data) : skillRows(data);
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
        rows.add(new Component[]{Component.translatable("nekoromultiplayer.tab.whole_server").withStyle(ChatFormatting.BOLD),
                tps(mspt), ms(mspt), Component.literal(""), Component.literal(""), number(data.getInt("players"))});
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
        rows.add(header("player", "last_seen", "play_time", "deaths", "deaths_per_hour", "mob_kills", "player_kills"));
        for (CompoundTag p : players) {
            Component name = Component.literal(p.getString("name"));
            if (p.contains("color")) name = name.copy().withStyle(s -> s.withColor(p.getInt("color")));
            int ticks = p.getInt("play_time");
            int deaths = p.getInt("deaths");
            double hours = ticks / 72000.0;
            rows.add(new Component[]{name, lastSeen(p, now), Component.literal(duration(ticks)), number(deaths),
                    Component.literal(hours < 0.01 ? "-" : String.format(Locale.ROOT, "%.2f", deaths / hours)),
                    number(p.getInt("mob_kills")), number(p.getInt("player_kills"))});
        }
        if (players.isEmpty()) rows.add(new Component[]{Component.literal("-"), Component.literal(""), Component.literal(""),
                Component.literal(""), Component.literal(""), Component.literal(""), Component.literal("")});
        return rows;
    }

    /** Nekoro RPG: place, player, level (or total level), XP; best first. */
    private static List<Component[]> skillRows(CompoundTag data) {
        List<CompoundTag> players = new ArrayList<>();
        for (Tag t : data.getList("rows", Tag.TAG_COMPOUND)) players.add((CompoundTag) t);
        players.sort(Comparator.<CompoundTag>comparingInt(p -> -p.getInt("level"))
                .thenComparingDouble(p -> -p.getDouble("xp"))
                .thenComparing(p -> p.getString("name").toLowerCase(Locale.ROOT)));
        List<Component[]> rows = new ArrayList<>();
        rows.add(header("rank", "player", "level", "xp"));
        // the total level is colored by the average level of the shown skills
        int skills = current() == TabPayloads.MODE_RPG_TOTAL ? Math.max(1, rpgSkills().size()) : 1;
        int place = 0;
        for (CompoundTag p : players) {
            place++;
            Component name = Component.literal(p.getString("name"));
            if (p.contains("color")) name = name.copy().withStyle(s -> s.withColor(p.getInt("color")));
            if (p.getBoolean("online")) name = name.copy().append(Component.literal(" \u25CF").withStyle(ChatFormatting.GREEN));
            ChatFormatting medal = place == 1 ? ChatFormatting.GOLD : place == 2 ? ChatFormatting.WHITE
                    : place == 3 ? ChatFormatting.RED : ChatFormatting.GRAY;
            int level = p.getInt("level");
            rows.add(new Component[]{Component.literal(place + ".").withStyle(medal), name,
                    Component.literal(Integer.toString(level)).withStyle(s -> s.withColor(levelColor((double) level / skills))),
                    Component.literal(String.format(Locale.ROOT, "%,d", (long) Math.floor(p.getDouble("xp"))))});
        }
        if (players.isEmpty()) rows.add(new Component[]{Component.literal("-"), Component.literal(""),
                Component.literal(""), Component.literal("")});
        return rows;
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
                : minutes < 60 * 48 ? (minutes / 60) + " h" : (minutes / 1440) + " d";
        return Component.translatable("nekoromultiplayer.tab.ago", ago);
    }

    private static String duration(int ticks) {
        long minutes = ticks / 1200L;
        if (minutes < 60) return minutes + " min";
        long hours = minutes / 60;
        if (hours < 48) return hours + " h " + (minutes % 60) + " min";
        return (hours / 24) + " d " + (hours % 24) + " h";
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
