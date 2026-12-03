package dev.xardas.nekoromultiplayer;

import java.net.URI;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;

/**
 * Welcome messages from server.json: "first_join" lines once for a new player, "every_join" lines at every join.
 * {player} = the player's name, {online} = players online; &a style color codes; links can be clicked.
 */
public final class Welcome {
    private static final Pattern LINK = Pattern.compile("https?://\\S+");

    private Welcome() { }

    public static void joined(ServerPlayer player) {
        MultiplayerConfig cfg = MultiplayerConfig.get();
        // a player who never left the server before is new (vanilla statistic, so it also works for old worlds)
        boolean first = player.getStats().getValue(Stats.CUSTOM.get(Stats.LEAVE_GAME)) == 0;
        if (first) send(player, cfg.welcomeFirstJoin);
        send(player, cfg.welcomeEveryJoin);
    }

    private static void send(ServerPlayer player, List<String> lines) {
        int online = player.server.getPlayerCount();
        for (String line : lines) {
            String text = line.replace("{player}", player.getGameProfile().getName()).replace("{online}", String.valueOf(online));
            player.sendSystemMessage(format(text));
        }
    }

    /** &-codes become formatting; links get a click event, the codes before them go on after them. */
    static Component format(String text) {
        String s = text.replaceAll("&([0-9a-fk-orA-FK-OR])", "§$1");
        MutableComponent out = Component.empty();
        Matcher m = LINK.matcher(s);
        int last = 0;
        String active = "";
        while (m.find()) {
            String before = s.substring(last, m.start());
            out.append(Component.literal(active + before));
            active = activeCodes(active + before);
            String url = m.group();
            MutableComponent link = Component.literal(url).withStyle(ChatFormatting.AQUA, ChatFormatting.UNDERLINE);
            try {
                URI.create(url);
                link = link.withStyle(st -> st.withClickEvent(new ClickEvent(ClickEvent.Action.OPEN_URL, url)));
            } catch (IllegalArgumentException ignored) {
                // not a valid address: shown, but not clickable
            }
            out.append(link);
            last = m.end();
        }
        out.append(Component.literal(active + s.substring(last)));
        return out;
    }

    /** The color and format codes still in force at the end of the text. */
    private static String activeCodes(String s) {
        StringBuilder active = new StringBuilder();
        for (int i = 0; i + 1 < s.length(); i++) {
            if (s.charAt(i) != '§') continue;
            ChatFormatting f = ChatFormatting.getByCode(s.charAt(i + 1));
            if (f == null) continue;
            if (f == ChatFormatting.RESET || f.isColor()) active.setLength(0);
            if (f != ChatFormatting.RESET) active.append('§').append(f.getChar());
        }
        return active.toString();
    }
}
