package dev.xardas.nekoromultiplayer.mixin.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.PlayerTabOverlay;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.Scoreboard;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import dev.xardas.nekoromultiplayer.client.TabModes;

/** Other Tab modes replace the player list; every mode shows its name and the arrows at the top. */
@Mixin(PlayerTabOverlay.class)
public abstract class PlayerTabOverlayMixin {
    @Inject(method = "render", at = @At("HEAD"), cancellable = true)
    private void nekoromultiplayer$otherMode(GuiGraphics graphics, int width, Scoreboard scoreboard, Objective objective, CallbackInfo ci) {
        if (TabModes.renderInstead(graphics, width)) ci.cancel();
    }

    @Inject(method = "render", at = @At("TAIL"))
    private void nekoromultiplayer$modeBar(GuiGraphics graphics, int width, Scoreboard scoreboard, Objective objective, CallbackInfo ci) {
        TabModes.renderModeBar(graphics, width);
    }
}
