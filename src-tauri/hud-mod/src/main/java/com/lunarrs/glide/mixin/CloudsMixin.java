package com.lunarrs.glide.mixin;

import com.lunarrs.glide.Glide;
import net.minecraft.client.render.WorldRenderer;
import net.minecraft.client.util.math.MatrixStack;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Priority above Sodium's, which replaces the cloud renderer. */
@Mixin(value = WorldRenderer.class, priority = 1500)
public class CloudsMixin {
    @Inject(method = "renderClouds(Lnet/minecraft/client/util/math/MatrixStack;Lorg/joml/Matrix4f;Lorg/joml/Matrix4f;FDDD)V",
            at = @At("HEAD"), cancellable = true, require = 0)
    private void glide$clouds(MatrixStack matrices, Matrix4f view, Matrix4f projection, float tickDelta,
                              double x, double y, double z, CallbackInfo ci) {
        var cfg = Glide.State.CURRENT;
        if (cfg.enabled && cfg.on("noClouds")) ci.cancel();
    }
}
