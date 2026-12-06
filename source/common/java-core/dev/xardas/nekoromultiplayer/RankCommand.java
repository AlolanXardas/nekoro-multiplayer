package dev.xardas.nekoromultiplayer;

import java.util.Collection;
import java.util.List;

import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.GameProfileArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

/**
 * rank create <name> <color: red or FF8800> [prefix], rank delete <name>, rank set <players> <rank>, rank clear <players>,
 * rank list, as /n rank and /nekoro multiplayer rank. Needs operator rights (level 2).
 */
public final class RankCommand {
    private static final SuggestionProvider<CommandSourceStack> RANK_NAMES =
            (context, builder) -> SharedSuggestionProvider.suggest(Ranks.ranks().keySet(), builder);
    private static final SuggestionProvider<CommandSourceStack> COLORS = (context, builder) -> SharedSuggestionProvider.suggest(
            List.of("red", "gold", "yellow", "green", "aqua", "blue", "light_purple", "white", "gray", "FF8800"), builder);

    private RankCommand() { }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        NekoroCommands.register(dispatcher, "multiplayer", "rank", false, name -> Commands.literal(name).requires(source -> source.hasPermission(2))
                .then(Commands.literal("create")
                        .then(Commands.argument("name", StringArgumentType.word())
                                .then(Commands.argument("color", StringArgumentType.string()).suggests(COLORS)
                                        .executes(c -> create(c, true))
                                        .then(Commands.argument("prefix", BoolArgumentType.bool())
                                                .executes(c -> create(c, BoolArgumentType.getBool(c, "prefix")))))))
                .then(Commands.literal("delete")
                        .then(Commands.argument("name", StringArgumentType.word()).suggests(RANK_NAMES)
                                .executes(RankCommand::delete)))
                .then(Commands.literal("set")
                        .then(Commands.argument("players", GameProfileArgument.gameProfile())
                                .then(Commands.argument("rank", StringArgumentType.word()).suggests(RANK_NAMES)
                                        .executes(c -> set(c, StringArgumentType.getString(c, "rank"))))))
                .then(Commands.literal("clear")
                        .then(Commands.argument("players", GameProfileArgument.gameProfile())
                                .executes(c -> set(c, null))))
                .then(Commands.literal("list").executes(RankCommand::list)));
    }

    private static int create(CommandContext<CommandSourceStack> c, boolean prefix) {
        String name = StringArgumentType.getString(c, "name");
        int color = JsonFile.color(StringArgumentType.getString(c, "color"), -1);
        if (color < 0) {
            c.getSource().sendFailure(Component.literal("Unknown color. Use a name like red or a hex color like FF8800."));
            return 0;
        }
        Ranks.putRank(name, color, prefix);
        refreshAll(c.getSource());
        c.getSource().sendSuccess(() -> Component.literal("Rank ").append(Component.literal(name).withColor(color))
                .append(" saved."), true);
        return 1;
    }

    private static int delete(CommandContext<CommandSourceStack> c) {
        String name = StringArgumentType.getString(c, "name");
        if (!Ranks.deleteRank(name)) {
            c.getSource().sendFailure(Component.literal("There is no rank " + name + "."));
            return 0;
        }
        refreshAll(c.getSource());
        c.getSource().sendSuccess(() -> Component.literal("Rank " + name + " deleted."), true);
        return 1;
    }

    private static int set(CommandContext<CommandSourceStack> c, String rank) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        if (rank != null && !Ranks.ranks().containsKey(rank)) {
            c.getSource().sendFailure(Component.literal("There is no rank " + rank + ". Make it with /n rank create first."));
            return 0;
        }
        Collection<GameProfile> profiles = GameProfileArgument.getGameProfiles(c, "players");
        for (GameProfile profile : profiles) Ranks.setRank(profile.getId(), profile.getName(), rank);
        refreshAll(c.getSource());
        int count = profiles.size();
        c.getSource().sendSuccess(() -> Component.literal(rank == null
                ? "Rank removed from " + count + " player(s)." : "Rank " + rank + " given to " + count + " player(s)."), true);
        return count;
    }

    private static int list(CommandContext<CommandSourceStack> c) {
        var ranks = Ranks.ranks();
        if (ranks.isEmpty()) {
            c.getSource().sendSuccess(() -> Component.literal("No ranks yet. Make one with /n rank create <name> <color>."), false);
            return 0;
        }
        var players = Ranks.players();
        for (Ranks.Rank rank : ranks.values()) {
            StringBuilder names = new StringBuilder();
            players.forEach((id, r) -> {
                if (r.equals(rank.name())) names.append(names.isEmpty() ? "" : ", ").append(Ranks.nameOf(id));
            });
            c.getSource().sendSuccess(() -> Component.literal(rank.name()).withColor(rank.color())
                    .append(Component.literal(": " + (names.isEmpty() ? "nobody" : names)).withColor(0xAAAAAA)), false);
        }
        return ranks.size();
    }

    private static void refreshAll(CommandSourceStack source) {
        List<ServerPlayer> online = source.getServer().getPlayerList().getPlayers();
        Ranks.refreshTabList(source.getServer(), online);
    }
}
