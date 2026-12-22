package com.lunarrs.glide.mixin;

import com.lunarrs.glide.perf.AutoTune;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.RenderTickCounter;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Counts rendered frames for the AutoTune FPS sampler. */
@Mixin(GameRenderer.class)
public class AutoTuneFrameMixin {
    @Inject(method = "render", at = @At("TAIL"))
    private void glide$autoTuneFrame(RenderTickCounter tickCounter, boolean renderHand, CallbackInfo ci) {
        AutoTune.frames++;
    }
}