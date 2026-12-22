package com.lunarrs.glide.mixin;
import com.lunarrs.glide.Glide;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.hud.InGameHud;
import net.minecraft.client.render.RenderTickCounter;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
/** Custom crosshair replaces vanilla when enabled. */
@Mixin(InGameHud.class)
public class CrosshairMixin {
    @Inject(method = "renderCrosshair", at = @At("HEAD"), cancellable = true)
    private void glide$crosshair(DrawContext ctx, RenderTickCounter counter, CallbackInfo ci) {
        var cfg = Glide.State.CURRENT;
        if (cfg.enabled && cfg.on("crosshair")) ci.cancel();
    }
}
