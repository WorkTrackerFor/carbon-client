package com.lunarrs.glide.mixin;
import com.lunarrs.glide.Glide;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.util.math.MatrixStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
/** Hurt camera toggle; old animations also imply no hurt tilt (1.7 feel). */
@Mixin(GameRenderer.class)
public class HurtCamMixin {
    @Inject(method = "tiltViewWhenHurt", at = @At("HEAD"), cancellable = true)
    private void glide$tilt(MatrixStack matrices, float tickDelta, CallbackInfo ci) {
        var cfg = Glide.State.CURRENT;
        if (cfg.enabled && (!cfg.on("hurtCam") || cfg.on("oldAnimations"))) ci.cancel();
    }
}
