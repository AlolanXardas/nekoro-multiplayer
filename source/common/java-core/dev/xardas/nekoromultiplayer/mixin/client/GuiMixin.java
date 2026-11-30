package dev.xardas.nekoromultiplayer.mixin.client;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import dev.xardas.nekoromultiplayer.MultiplayerConfig;

/** The game hides the Tab list in single player when you are alone; with Tab modes on it is shown there too. */
@Mixin(Gui.class)
public abstract class GuiMixin {
    @WrapOperation(method = "renderTabList", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Minecraft;isLocalServer()Z"))
    private boolean nekoromultiplayer$tabInSinglePlayer(Minecraft minecraft, Operation<Boolean> original) {
        return !MultiplayerConfig.get().tabModes && original.call(minecraft);
    }
}
