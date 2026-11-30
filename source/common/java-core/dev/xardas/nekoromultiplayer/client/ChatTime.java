package dev.xardas.nekoromultiplayer.client;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.GuiMessage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.PlayerFaceRenderer;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.network.chat.Component;

import dev.xardas.nekoromultiplayer.MultiplayerConfig;
import dev.xardas.nekoromultiplayer.NekoroMultiplayer;

/**
 * Chat lines as "21:05 | [head] <Name> message": the time in the player's own time zone, and the sender's head for
 * messages written by players (the sender comes from the game, not guessed from the text).
 */
public final class ChatTime {
    /** Where a message's head is drawn: the sender's skin and the x position in the line. */
    public record Head(PlayerSkin skin, int x) { }

    private static final String HEAD_SPACE = "   ";
    private static final Map<GuiMessage, Head> MESSAGES = new WeakHashMap<>();
    private static final Map<GuiMessage.Line, Head> LINES = new WeakHashMap<>();

    private static String cachedPattern;
    private static DateTimeFormatter formatter;
    private static UUID sender;
    private static Head pending;
    private static Head current;
    private static boolean firstLine;

    private ChatTime() { }

    /** Set by ChatListenerMixin around showing a player's message. */
    public static void setSender(UUID id) {
        sender = id;
    }

    public static Component prefix(Component message, boolean fromPlayer) {
        MultiplayerConfig config = MultiplayerConfig.get();
        pending = null;
        boolean time = config.chatTime && !(config.timeOnlyPlayerChat && !fromPlayer);
        boolean head = config.chatHeads && sender != null;
        if (!time && !head) return message;
        Component out = Component.empty();
        String timeText = "";
        if (time) {
            timeText = LocalTime.now().format(formatter(config.timeFormat)) + " | ";
            ((net.minecraft.network.chat.MutableComponent) out).append(
                    Component.literal(timeText).withStyle(s -> s.withColor(config.timeColor)));
        }
        if (head) {
            int x = Minecraft.getInstance().font.width(timeText) + 1;
            pending = new Head(skin(sender), x);
            ((net.minecraft.network.chat.MutableComponent) out).append(HEAD_SPACE);
        }
        return ((net.minecraft.network.chat.MutableComponent) out).append(message);
    }

    private static PlayerSkin skin(UUID id) {
        ClientPacketListener connection = Minecraft.getInstance().getConnection();
        PlayerInfo info = connection == null ? null : connection.getPlayerInfo(id);
        return info != null ? info.getSkin() : DefaultPlayerSkin.get(id);
    }

    /** A chat message was stored: it keeps the head prepared for it. */
    public static void messageCreated(GuiMessage message) {
        if (pending != null) MESSAGES.put(message, pending);
        pending = null;
    }

    /** A stored message is split into lines (also again when the chat is resized); its first line gets the head. */
    public static void startLines(GuiMessage message) {
        current = MESSAGES.get(message);
        firstLine = true;
    }

    public static void lineCreated(GuiMessage.Line line) {
        if (current != null && firstLine) LINES.put(line, current);
        firstLine = false;
    }

    /** Draws the head of a line, fading with the chat text. */
    public static void renderHead(GuiGraphics graphics, GuiMessage.Line line, int y, int color) {
        Head head = LINES.get(line);
        if (head == null || !MultiplayerConfig.get().chatHeads) return;
        float alpha = ((color >>> 24) & 0xFF) / 255f;
        if (alpha <= 0.02f) return;
        RenderSystem.enableBlend();
        graphics.setColor(1, 1, 1, alpha);
        PlayerFaceRenderer.draw(graphics, head.skin(), head.x(), y, 8);
        graphics.setColor(1, 1, 1, 1);
    }

    private static DateTimeFormatter formatter(String pattern) {
        if (!pattern.equals(cachedPattern)) {
            try {
                formatter = DateTimeFormatter.ofPattern(pattern);
            } catch (IllegalArgumentException e) {
                NekoroMultiplayer.LOGGER.warn("Invalid time_format \"{}\" in client.json, using HH:mm", pattern);
                formatter = DateTimeFormatter.ofPattern("HH:mm");
            }
            cachedPattern = pattern;
        }
        return formatter;
    }
}
