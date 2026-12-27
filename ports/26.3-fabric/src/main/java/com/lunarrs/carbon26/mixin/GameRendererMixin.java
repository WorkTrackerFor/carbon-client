package com.lunarrs.carbon26.mixin;

import com.lunarrs.carbon.Config;
import com.lunarrs.carbon26.perf.AutoTune;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Hurt camera toggle and the AutoTune frame counter. */
@Mixin(GameRenderer.class)
public class GameRendererMixin {
    @Inject(method = "bobHurt", at = @At("HEAD"), cancellable = true, require = 0)
    private void carbon$hurtCam(CameraRenderState state, PoseStack pose, CallbackInfo ci) {
        Config cfg = Config.CURRENT;
        if (cfg.enabled() && !cfg.on("hurtCam")) ci.cancel();
    }

    @Inject(method = "render", at = @At("TAIL"), require = 0)
    private void carbon$frame(CallbackInfo ci) {
        AutoTune.frames++;
    }
}
