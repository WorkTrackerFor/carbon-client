package com.lunarrs.glide.mixin;

import com.lunarrs.glide.Glide;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.util.InputUtil;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Hold C to zoom. Done on the computed FOV: the option itself stops at 30. */
@Mixin(GameRenderer.class)
public class ZoomMixin {
    @Inject(method = "getFov", at = @At("RETURN"), cancellable = true)
    private void glide$zoom(Camera camera, float tickDelta, boolean changingFov,
                            CallbackInfoReturnable<Double> cir) {
        var cfg = Glide.State.CURRENT;
        if (!changingFov || !cfg.enabled || !cfg.on("zoom")) return;
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.currentScreen != null || !InputUtil.isKeyPressed(mc.getWindow().getHandle(), 67)) return;
        cir.setReturnValue(Math.min(cir.getReturnValueD(), cfg.setting("zoom", "zoomFov", 25)));
    }
}
