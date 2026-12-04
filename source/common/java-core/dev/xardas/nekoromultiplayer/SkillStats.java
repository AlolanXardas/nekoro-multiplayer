package dev.xardas.nekoromultiplayer;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.stats.Stats;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

/**
 * Statistics that fit each Nekoro RPG skill, shown as extra columns of its Tab ranking (user, 2026-12-03). All come
 * from vanilla statistics, so they also count what happened before the mods were added. The client chooses which
 * ones it shows (client.json tab.skill_columns). Damage is in tenths of health points, distances in centimeters.
 */
public final class SkillStats {
    /** Every column the server sends for a skill. */
    public static final Map<String, List<String>> COLUMNS = Map.ofEntries(
            Map.entry("mining", List.of("mined")),
            Map.entry("woodcutting", List.of("chopped")),
            Map.entry("farming", List.of("harvested")),
            Map.entry("fishing", List.of("caught")),
            Map.entry("melee", List.of("kills", "dealt")),
            Map.entry("archery", List.of("shots")),
            Map.entry("defense", List.of("taken", "blocked", "deaths")),
            Map.entry("agility", List.of("distance", "sprinted", "swum", "jumps")),
            Map.entry("husbandry", List.of("bred")),
            Map.entry("enchanting", List.of("enchanted")));

    private static List<Block> logs, crops;

    private SkillStats() { }

    /** Puts the skill's columns into a ranking row. */
    public static void put(CompoundTag row, String skill, PlayerStats stats) {
        for (String column : COLUMNS.getOrDefault(skill, List.of())) row.putLong(column, value(column, stats));
    }

    static long value(String column, PlayerStats s) {
        return switch (column) {
            // the stone and deepslate Nekoro Random Drop drops from
            case "mined" -> mined(s, List.of(Blocks.STONE, Blocks.DEEPSLATE));
            // logs, and Dynamic Trees branches (one per felled tree)
            case "chopped" -> mined(s, logs());
            case "harvested" -> mined(s, crops());
            case "caught" -> s.custom(Stats.FISH_CAUGHT);
            case "kills" -> (long) s.custom(Stats.MOB_KILLS) + s.custom(Stats.PLAYER_KILLS);
            case "dealt" -> (long) s.custom(Stats.DAMAGE_DEALT) + s.custom(Stats.DAMAGE_DEALT_ABSORBED);
            case "taken" -> s.custom(Stats.DAMAGE_TAKEN);
            case "blocked" -> s.custom(Stats.DAMAGE_BLOCKED_BY_SHIELD);
            case "deaths" -> s.custom(Stats.DEATHS);
            case "shots" -> used(s, Items.BOW) + used(s, Items.CROSSBOW) + used(s, Items.TRIDENT);
            case "distance" -> (long) s.custom(Stats.WALK_ONE_CM) + s.custom(Stats.SPRINT_ONE_CM) + s.custom(Stats.CROUCH_ONE_CM)
                    + s.custom(Stats.SWIM_ONE_CM) + s.custom(Stats.WALK_ON_WATER_ONE_CM)
                    + s.custom(Stats.WALK_UNDER_WATER_ONE_CM) + s.custom(Stats.CLIMB_ONE_CM);
            case "sprinted" -> s.custom(Stats.SPRINT_ONE_CM);
            case "swum" -> (long) s.custom(Stats.SWIM_ONE_CM) + s.custom(Stats.WALK_UNDER_WATER_ONE_CM);
            case "jumps" -> s.custom(Stats.JUMP);
            case "bred" -> s.custom(Stats.ANIMALS_BRED);
            case "enchanted" -> s.custom(Stats.ENCHANT_ITEM);
            default -> 0;
        };
    }

    /** Kills of mobs and deaths by mobs (any entity but a player), kills of players and deaths by players. */
    public static void putFights(CompoundTag row, PlayerStats s) {
        long mobDeaths = 0;
        for (EntityType<?> type : BuiltInRegistries.ENTITY_TYPE) {
            if (type != EntityType.PLAYER) mobDeaths += s.get(Stats.ENTITY_KILLED_BY, type);
        }
        row.putLong("pve_w", s.custom(Stats.MOB_KILLS));
        row.putLong("pve_l", mobDeaths);
        row.putLong("pvp_w", s.custom(Stats.PLAYER_KILLS));
        row.putLong("pvp_l", s.get(Stats.ENTITY_KILLED_BY, EntityType.PLAYER));
    }

    private static long mined(PlayerStats s, List<Block> blocks) {
        long total = 0;
        for (Block block : blocks) total += s.get(Stats.BLOCK_MINED, block);
        return total;
    }

    private static int used(PlayerStats s, Item item) {
        return s.get(Stats.ITEM_USED, item);
    }

    private static synchronized List<Block> logs() {
        if (logs == null) {
            List<Block> out = new ArrayList<>();
            for (Block block : BuiltInRegistries.BLOCK) {
                if (isBranch(block.defaultBlockState()) || block.defaultBlockState().is(BlockTags.LOGS)) out.add(block);
            }
            logs = List.copyOf(out);
        }
        return logs;
    }

    private static synchronized List<Block> crops() {
        if (crops == null) {
            List<Block> out = new ArrayList<>();
            List<Block> extra = List.of(Blocks.MELON, Blocks.PUMPKIN, Blocks.COCOA, Blocks.NETHER_WART, Blocks.SUGAR_CANE);
            for (Block block : BuiltInRegistries.BLOCK) {
                if (block.defaultBlockState().is(BlockTags.CROPS) || extra.contains(block)) out.add(block);
            }
            crops = List.copyOf(out);
        }
        return crops;
    }

    private static final net.minecraft.tags.TagKey<Block> BRANCHES = net.minecraft.tags.TagKey.create(
            net.minecraft.core.registries.Registries.BLOCK, ResourceLocation.fromNamespaceAndPath("dynamictrees", "branches"));
    private static final net.minecraft.tags.TagKey<Block> STRIPPED_BRANCHES = net.minecraft.tags.TagKey.create(
            net.minecraft.core.registries.Registries.BLOCK, ResourceLocation.fromNamespaceAndPath("dynamictrees", "stripped_branches"));

    private static final ResourceLocation TRUNK_SHELL = ResourceLocation.fromNamespaceAndPath("dynamictrees", "trunk_shell");

    /**
     * A Dynamic Trees branch (its addons add theirs to the same tags) or the trunk shell around the middle branch of a
     * thick trunk (found 2026-12-04: big trees did not count, the player hits the shell); breaking one fells the tree.
     */
    public static boolean isBranch(net.minecraft.world.level.block.state.BlockState state) {
        return state.is(BRANCHES) || state.is(STRIPPED_BRANCHES)
                || TRUNK_SHELL.equals(BuiltInRegistries.BLOCK.getKey(state.getBlock()));
    }

    /** Tags are bound after the registries; the lists are made again after a reload. */
    public static synchronized void clear() {
        logs = null;
        crops = null;
    }
}
