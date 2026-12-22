package com.lunarrs.glide.mixin;

import com.lunarrs.glide.perf.AutoTune;
import net.minecraft.client.MinecraftClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Drives the AutoTune FPS sampler once per client tick (20 Hz). */
@Mixin(MinecraftClient.class)
public class AutoTuneTickMixin {
    @Inject(method = "tick", at = @At("TAIL"))
    private void glide$autoTuneTick(CallbackInfo ci) {
        AutoTune.onTick();
    }
}