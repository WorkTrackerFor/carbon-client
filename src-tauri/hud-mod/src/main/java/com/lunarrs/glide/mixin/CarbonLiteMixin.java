package com.lunarrs.glide.mixin;
import com.lunarrs.glide.Glide;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.PostEffectProcessor;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.util.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
/** CarbonLite: one low-end grade pass (saturation / contrast / soft vignette)
 *  over the 3D scene; the HUD draws after, so it is untouched. Purely
 *  screen-space — vanilla lighting and night-vision gamma pass through,
 *  unlike gbuffer shaderpacks that re-tonemap and wash night vision out.
 *  Fail-soft: any shader/processor error disables the module once. */
@Mixin(GameRenderer.class)
public class CarbonLiteMixin {
    private static PostEffectProcessor glide$processor;
    private static int glide$w = -1, glide$h = -1;
    private static boolean glide$failed;

    @Inject(method = "renderWorld", at = @At("TAIL"))
    private void glide$carbonLite(RenderTickCounter counter, CallbackInfo ci) {
        if (glide$failed) return;
        var cfg = Glide.State.CURRENT;
        if (!cfg.enabled || !cfg.on("carbonLite")) return;
        float sat = (float) cfg.setting("carbonLite", "saturation", 1.12);
        float con = (float) cfg.setting("carbonLite", "contrast", 1.06);
        float vig = (float) cfg.setting("carbonLite", "vignette", 0.14);
        // neutral grade -> don't pay for a full-screen pass
        if (Math.abs(sat - 1f) < 0.001f && Math.abs(con - 1f) < 0.001f && vig < 0.001f) return;
        MinecraftClient mc = MinecraftClient.getInstance();
        try {
            if (glide$processor == null) {
                glide$processor = new PostEffectProcessor(mc.getTextureManager(),
                        mc.getResourceManager(), mc.getFramebuffer(),
                        Identifier.of("glide", "shaders/post/carbon_lite.json"));
            }
            var fb = mc.getFramebuffer();
            if (fb.textureWidth != glide$w || fb.textureHeight != glide$h) {
                glide$w = fb.textureWidth; glide$h = fb.textureHeight;
                glide$processor.setupDimensions(glide$w, glide$h);
            }
            glide$processor.setUniforms("Saturation", sat);
            glide$processor.setUniforms("Contrast", con);
            glide$processor.setUniforms("Vignette", vig);
            RenderSystem.disableBlend();
            RenderSystem.disableDepthTest();
            RenderSystem.resetTextureMatrix();
            glide$processor.render(counter.getTickDelta(false));
            // the pass leaves no framebuffer bound; the HUD draws into this one
            mc.getFramebuffer().beginWrite(true);
        } catch (Throwable t) {
            glide$failed = true;
            cfg.modules.put("carbonLite", false);
            mc.getFramebuffer().beginWrite(true);
            System.err.println("[glide] CarbonLite disabled (shader error): " + t);
        }
    }
}