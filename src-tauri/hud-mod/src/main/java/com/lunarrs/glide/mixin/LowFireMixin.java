package com.lunarrs.glide.mixin;

import com.lunarrs.glide.Glide;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.hud.InGameOverlayRenderer;
import net.minecraft.client.util.math.MatrixStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Pushes the burning overlay down so it blocks less of the view. */
@Mixin(InGameOverlayRenderer.class)
public class LowFireMixin {
    @Unique private static boolean glide$pushed;

    @Inject(method = "renderFireOverlay", at = @At("HEAD"), require = 0)
    private static void glide$lower(MinecraftClient client, MatrixStack matrices, CallbackInfo ci) {
        var cfg = Glide.State.CURRENT;
        glide$pushed = cfg.enabled && cfg.on("lowFire");
        if (!glide$pushed) return;
        matrices.push();
        matrices.translate(0f, -0.3f, 0f);
    }

    @Inject(method = "renderFireOverlay", at = @At("RETURN"), require = 0)
    private static void glide$restore(MinecraftClient client, MatrixStack matrices, CallbackInfo ci) {
        if (glide$pushed) matrices.pop();
        glide$pushed = false;
    }
}
