package com.lunarrs.glide.mixin;

import com.lunarrs.glide.hud.GlideHud;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.hud.InGameHud;
import net.minecraft.client.render.RenderTickCounter;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Thin injector; all HUD logic lives in GlideHud so this class stays a
 *  pure mixin (no non-private members for the transformer to merge). */
@Mixin(InGameHud.class)
public class GlideMixin {
    @Inject(method = "render", at = @At("TAIL"))
    private void glide$render(DrawContext ctx, RenderTickCounter counter, CallbackInfo ci) {
        GlideHud.render(ctx, MinecraftClient.getInstance());
    }
}
