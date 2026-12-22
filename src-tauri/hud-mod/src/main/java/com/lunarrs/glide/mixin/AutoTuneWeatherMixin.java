package com.lunarrs.glide.mixin;

import com.lunarrs.glide.perf.AutoTune;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.WorldRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Hides rain and snow while AutoTune is at level 2+. */
@Mixin(WorldRenderer.class)
public class AutoTuneWeatherMixin {
    @Inject(method = "renderWeather", at = @At("HEAD"), cancellable = true)
    private void glide$autoTuneWeather(LightmapTextureManager lightmap, float tickDelta,
                                       double camX, double camY, double camZ, CallbackInfo ci) {
        if (AutoTune.weatherHidden) ci.cancel();
    }
}