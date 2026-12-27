package com.lunarrs.carbon26.mixin;

import com.lunarrs.carbon.Config;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.Hud;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Vignette toggle and custom crosshair hand-off (drawn by GuiMixin). */
@Mixin(Hud.class)
public class HudMixin {
    @Inject(method = "extractVignette", at = @At("HEAD"), cancellable = true, require = 0)
    private void carbon$vignette(GuiGraphicsExtractor g, Entity entity, CallbackInfo ci) {
        Config cfg = Config.CURRENT;
        if (cfg.enabled() && !cfg.on("vignette")) ci.cancel();
    }

    @Inject(method = "extractCrosshair", at = @At("HEAD"), cancellable = true, require = 0)
    private void carbon$crosshair(GuiGraphicsExtractor g, DeltaTracker tracker, CallbackInfo ci) {
        Config cfg = Config.CURRENT;
        if (cfg.enabled() && cfg.on("crosshair")) ci.cancel();
    }
}
