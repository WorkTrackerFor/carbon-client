package com.lunarrs.glide26.mixin;

import com.lunarrs.glide26.Glide26;
import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LevelTargetBundle;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.client.renderer.PostPass;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** CarbonLite for 26.x: the post-effect pipeline moved from PostEffectProcessor
 *  (renderWorld tail) to the framegraph PostChain system. GameRenderer.update()
 *  rebuilds requestedPostEffects each frame (vanilla adds END_OF_FRAME_POST_EFFECT
 *  plus player effects), extract() copies them into GameRenderState, and render()
 *  applies the chains after renderLevel()/blitEntityOutline() and before the GUI —
 *  the 26.x "world-render end hook". We queue glide:carbon_lite there and push the
 *  live Saturation/Contrast/Vignette uniforms into the cached chain's std140 block.
 *  Purely screen-space; vanilla lighting and night vision pass through.
 *  Fail-soft: any shader/chain error disables the module once. */
@Mixin(GameRenderer.class)
public abstract class CarbonLiteMixin {
    private static final Identifier CARBON_LITE =
            Identifier.fromNamespaceAndPath("glide", "carbon_lite");
    private static final String BLOCK = "CarbonLiteConfig";
    private static boolean glide$failed;

    @Shadow private java.util.List<Identifier> requestedPostEffects;

    @Inject(method = "update", at = @At("TAIL"))
    private void glide$carbonLite(DeltaTracker tracker, CallbackInfo ci) {
        if (glide$failed) return;
        try {
            var cfg = Glide26.State.CURRENT;
            if (!cfg.enabled || !cfg.on("carbonLite")) return;
            Minecraft mc = Minecraft.getInstance();
            if (mc.level == null) return;
            float sat = (float) cfg.setting("carbonLite", "saturation", 1.12);
            float con = (float) cfg.setting("carbonLite", "contrast", 1.06);
            float vig = (float) cfg.setting("carbonLite", "vignette", 0.14);
            // neutral grade -> don't pay for a full-screen pass
            if (Math.abs(sat - 1f) < 0.001f && Math.abs(con - 1f) < 0.001f && vig < 0.001f) return;
            requestedPostEffects.add(CARBON_LITE);
            PostChain chain = mc.getShaderManager()
                    .getPostChain(CARBON_LITE, LevelTargetBundle.MAIN_TARGETS);
            if (chain == null) return;
            for (PostPass pass : ((PostChainAccessorMixin) chain).glide$passes()) {
                GpuBuffer buf = ((PostPassAccessorMixin) pass).glide$customUniforms().get(BLOCK);
                if (buf == null) continue;
                try (var view = buf.map(false, true)) {
                    Std140Builder b = Std140Builder.intoBuffer(view.data());
                    b.putFloat(sat);
                    b.putFloat(con);
                    b.putFloat(vig);
                }
            }
        } catch (Throwable t) {
            glide$failed = true;
            Glide26.State.CURRENT.modules.put("carbonLite", false);
            System.err.println("[glide26] CarbonLite disabled (shader error): " + t);
        }
    }
}