package com.lunarrs.carbon26.mixin;

import com.lunarrs.carbon26.perf.AutoTune;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.WeatherEffectRenderer;
import net.minecraft.client.renderer.state.level.WeatherRenderState;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** AutoTune level 2+: hide rain and snow. */
@Mixin(WeatherEffectRenderer.class)
public class WeatherEffectRendererMixin {
    @Inject(method = "extractRenderState", at = @At("HEAD"), cancellable = true, require = 0)
    private void carbon$weather(ClientLevel level, float partialTicks, Vec3 cameraPos,
                                WeatherRenderState state, CallbackInfo ci) {
        if (AutoTune.weatherHidden) ci.cancel();
    }
}
