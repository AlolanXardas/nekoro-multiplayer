package dev.xardas.nekoromultiplayer.mixin;

import java.util.function.BooleanSupplier;

import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import dev.xardas.nekoromultiplayer.LevelTimes;

/** Measures how long each dimension's tick takes (Server mode of the Tab list). */
@Mixin(ServerLevel.class)
public abstract class ServerLevelMixin {
    @Unique private long nekoromultiplayer$tickStart;

    @Inject(method = "tick", at = @At("HEAD"))
    private void nekoromultiplayer$start(BooleanSupplier hasTime, CallbackInfo ci) {
        this.nekoromultiplayer$tickStart = System.nanoTime();
    }

    @Inject(method = "tick", at = @At("RETURN"))
    private void nekoromultiplayer$end(BooleanSupplier hasTime, CallbackInfo ci) {
        LevelTimes.record(((ServerLevel) (Object) this).dimension(), System.nanoTime() - this.nekoromultiplayer$tickStart);
    }
}
