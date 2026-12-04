package dev.xardas.nekoromultiplayer.mixin;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import dev.xardas.nekoromultiplayer.SkillStats;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerPlayerGameMode;
import net.minecraft.stats.Stats;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Dynamic Trees fells a tree without the vanilla "mined" statistic of its branch (found 2026-12-03: no branch in the
 * user's stats file), so the Woodcutting ranking's Chopped column counted no trees. When a player breaks a branch and
 * the statistic did not grow, it is added here: one per felled tree.
 */
@Mixin(ServerPlayerGameMode.class)
public abstract class ServerPlayerGameModeMixin {
    @Shadow
    protected ServerLevel level;

    @Shadow
    @Final
    protected ServerPlayer player;

    @Unique
    private BlockState nekoromultiplayer$branch;

    @Unique
    private int nekoromultiplayer$minedBefore;

    @Inject(method = "destroyBlock", at = @At("HEAD"))
    private void nekoromultiplayer$beforeBreak(BlockPos pos, CallbackInfoReturnable<Boolean> cir) {
        BlockState state = level.getBlockState(pos);
        nekoromultiplayer$branch = SkillStats.isBranch(state) ? state : null;
        if (nekoromultiplayer$branch != null) {
            nekoromultiplayer$minedBefore = player.getStats().getValue(Stats.BLOCK_MINED.get(state.getBlock()));
        }
    }

    @Inject(method = "destroyBlock", at = @At("RETURN"))
    private void nekoromultiplayer$afterBreak(BlockPos pos, CallbackInfoReturnable<Boolean> cir) {
        BlockState branch = nekoromultiplayer$branch;
        nekoromultiplayer$branch = null;
        if (branch == null || player.isCreative() || player.isSpectator()) return;
        // broken: the call says so, or the branch is gone (the tree fell)
        boolean broken = cir.getReturnValueZ() || level.getBlockState(pos) != branch;
        if (!broken) return;
        if (player.getStats().getValue(Stats.BLOCK_MINED.get(branch.getBlock())) == nekoromultiplayer$minedBefore) {
            player.awardStat(Stats.BLOCK_MINED.get(branch.getBlock()));
        }
    }
}
