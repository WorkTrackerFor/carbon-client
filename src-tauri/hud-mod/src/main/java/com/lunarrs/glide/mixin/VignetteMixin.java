package com.lunarrs.glide.mixin;
import com.lunarrs.glide.Glide;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.hud.InGameHud;
import net.minecraft.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
/** Vignette module off = vanilla vignette off. */
@Mixin(InGameHud.class)
public class VignetteMixin {
    @Inject(method = "renderVignetteOverlay", at = @At("HEAD"), cancellable = true)
    private void glide$vignette(DrawContext ctx, Entity entity, CallbackInfo ci) {
        var cfg = Glide.State.CURRENT;
        if (cfg.enabled && !cfg.on("vignette")) ci.cancel();
    }
}
