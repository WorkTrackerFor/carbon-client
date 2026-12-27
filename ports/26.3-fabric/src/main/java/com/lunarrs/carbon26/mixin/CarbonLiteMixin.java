package com.lunarrs.carbon26.mixin;

import com.lunarrs.carbon.Config;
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
 *  the 26.x "world-render end hook". We queue carbon:carbon_lite there and push the
 *  live Saturation/Contrast/Vignette uniforms into the cached chain's std140 block.
 *  Purely screen-space; vanilla lighting and night vision pass through.
 *  Fail-soft: any shader/chain error disables the module once. */
@Mixin(GameRenderer.class)
public abstract class CarbonLiteMixin {
    private static final Identifier CARBON_LITE =
            Identifier.fromNamespaceAndPath("carbon", "carbon_lite");
    private static final String BLOCK = "CarbonLiteConfig";
    private static boolean carbon$failed;

    @Shadow private java.util.List<Identifier> requestedPostEffects;

    @Inject(method = "update", at = @At("TAIL"))
    private void carbon$carbonLite(DeltaTracker tracker, CallbackInfo ci) {
        if (carbon$failed) return;
        try {
            Config cfg = Config.CURRENT;
            if (!cfg.enabled()) return;
            boolean lite = cfg.on("carbonLite");
            boolean grade = cfg.on("saturation");
            if (!lite && !grade) return;
            Minecraft mc = Minecraft.getInstance();
            if (mc.level == null) return;
            float sat = lite ? (float) cfg.setting("carbonLite", "saturation", 1.12) : 1f;
            if (grade) sat *= (float) cfg.setting("saturation", "value", 1.2);
            float con = lite ? (float) cfg.setting("carbonLite", "contrast", 1.06) : 1f;
            float vig = lite ? (float) cfg.setting("carbonLite", "vignette", 0.14) : 0f;
            // neutral grade -> don't pay for a full-screen pass
            if (Math.abs(sat - 1f) < 0.001f && Math.abs(con - 1f) < 0.001f && vig < 0.001f) return;
            requestedPostEffects.add(CARBON_LITE);
            PostChain chain = mc.getShaderManager()
                    .getPostChain(CARBON_LITE, LevelTargetBundle.MAIN_TARGETS);
            if (chain == null) return;
            for (PostPass pass : ((PostChainAccessorMixin) chain).carbon$passes()) {
                GpuBuffer buf = ((PostPassAccessorMixin) pass).carbon$customUniforms().get(BLOCK);
                if (buf == null) continue;
                try (var view = buf.map(false, true)) {
                    Std140Builder b = Std140Builder.intoBuffer(view.data());
                    b.putFloat(sat);
                    b.putFloat(con);
                    b.putFloat(vig);
                }
            }
        } catch (Throwable t) {
            carbon$failed = true;
            System.err.println("[carbon26] CarbonLite disabled (shader error): " + t);
        }
    }
}