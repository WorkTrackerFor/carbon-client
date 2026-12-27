package com.lunarrs.carbon26.mixin;

import com.lunarrs.carbon.Config;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.fog.FogData;
import net.minecraft.client.renderer.fog.FogRenderer;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.material.FogType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Performance: push distance fog out of sight. Water, lava, blindness and darkness keep theirs. */
@Mixin(FogRenderer.class)
public class FogRendererMixin {
    @Inject(method = "setupFog", at = @At("RETURN"), require = 0)
    private void carbon$fog(Camera camera, int renderDistance, DeltaTracker tracker, float partialTicks,
                            ClientLevel level, CallbackInfoReturnable<FogData> cir) {
        Config cfg = Config.CURRENT;
        if (!cfg.enabled() || !cfg.on("disableFog")) return;
        if (camera.getFluidInCamera() != FogType.NONE) return;
        Entity view = camera.entity();
        if (view instanceof LivingEntity living
                && (living.hasEffect(MobEffects.BLINDNESS) || living.hasEffect(MobEffects.DARKNESS))) return;
        FogData data = cir.getReturnValue();
        if (data == null) return;
        data.environmentalStart = 100_000f;
        data.environmentalEnd = 200_000f;
        data.renderDistanceStart = 100_000f;
        data.renderDistanceEnd = 200_000f;
        data.skyEnd = 200_000f;
        data.cloudEnd = 200_000f;
    }
}
