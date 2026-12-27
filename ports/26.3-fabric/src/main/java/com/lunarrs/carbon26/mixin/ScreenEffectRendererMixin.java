package com.lunarrs.carbon26.mixin;

import com.lunarrs.carbon.Config;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.ScreenEffectRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Performance/visibility: push the burning overlay down so it blocks less of the view. */
@Mixin(ScreenEffectRenderer.class)
public class ScreenEffectRendererMixin {
    @Unique private static boolean carbon$pushed;

    @Inject(method = "submitFire", at = @At("HEAD"), require = 0)
    private static void carbon$lower(PoseStack pose, SubmitNodeCollector collector, TextureAtlasSprite sprite,
                                     CallbackInfo ci) {
        Config cfg = Config.CURRENT;
        carbon$pushed = cfg.enabled() && cfg.on("lowFire");
        if (!carbon$pushed) return;
        pose.pushPose();
        pose.translate(0f, -0.3f, 0f);
    }

    @Inject(method = "submitFire", at = @At("RETURN"), require = 0)
    private static void carbon$restore(PoseStack pose, SubmitNodeCollector collector, TextureAtlasSprite sprite,
                                       CallbackInfo ci) {
        if (carbon$pushed) pose.popPose();
        carbon$pushed = false;
    }
}
