package com.lunarrs.glide.mixin;

import com.lunarrs.glide.Glide;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.block.enums.CameraSubmersionType;
import net.minecraft.client.render.BackgroundRenderer;
import net.minecraft.client.render.Camera;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.effect.StatusEffects;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Removes distance fog only. Water, lava, blindness and darkness keep theirs. */
@Mixin(BackgroundRenderer.class)
public class FogMixin {
    @Inject(method = "applyFog", at = @At("TAIL"), require = 0)
    private static void glide$fog(Camera camera, BackgroundRenderer.FogType type, float viewDistance,
                                  boolean thickFog, float tickDelta, CallbackInfo ci) {
        var cfg = Glide.State.CURRENT;
        if (!cfg.enabled || !cfg.on("disableFog")) return;
        if (type != BackgroundRenderer.FogType.FOG_TERRAIN
                || camera.getSubmersionType() != CameraSubmersionType.NONE) return;
        if (camera.getFocusedEntity() instanceof LivingEntity living
                && (living.hasStatusEffect(StatusEffects.BLINDNESS)
                        || living.hasStatusEffect(StatusEffects.DARKNESS))) return;
        RenderSystem.setShaderFogStart(100_000f);
        RenderSystem.setShaderFogEnd(200_000f);
    }
}
