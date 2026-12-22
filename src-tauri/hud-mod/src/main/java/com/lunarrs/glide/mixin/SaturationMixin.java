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
/** Saturation post-pass over the 3D scene (HUD unaffected). Fail-soft: any
 *  shader/processor error disables the module once instead of crashing. */
@Mixin(GameRenderer.class)
public class SaturationMixin {
    private static PostEffectProcessor glide$processor;
    private static int glide$w = -1, glide$h = -1;
    private static boolean glide$failed;

    @Inject(method = "renderWorld", at = @At("TAIL"))
    private void glide$saturate(RenderTickCounter counter, CallbackInfo ci) {
        if (glide$failed) return;
        var cfg = Glide.State.CURRENT;
        if (!cfg.enabled || !cfg.on("saturation") || cfg.on("carbonLite")) return; // carbonLite subsumes saturation
        float value = (float) cfg.setting("saturation", "value", 1.2);
        // 1.0 changes nothing, so don't pay for a full-screen pass
        if (Math.abs(value - 1f) < 0.001f) return;
        MinecraftClient mc = MinecraftClient.getInstance();
        try {
            if (glide$processor == null) {
                glide$processor = new PostEffectProcessor(mc.getTextureManager(),
                        mc.getResourceManager(), mc.getFramebuffer(),
                        Identifier.of("glide", "shaders/post/saturation.json"));
            }
            var fb = mc.getFramebuffer();
            if (fb.textureWidth != glide$w || fb.textureHeight != glide$h) {
                glide$w = fb.textureWidth; glide$h = fb.textureHeight;
                glide$processor.setupDimensions(glide$w, glide$h);
            }
            glide$processor.setUniforms("Saturation", value);
            RenderSystem.disableBlend();
            RenderSystem.disableDepthTest();
            RenderSystem.resetTextureMatrix();
            glide$processor.render(counter.getTickDelta(false));
            // the pass leaves no framebuffer bound; the HUD draws into this one
            mc.getFramebuffer().beginWrite(true);
        } catch (Throwable t) {
            glide$failed = true;
            cfg.modules.put("saturation", false);
            mc.getFramebuffer().beginWrite(true);
            System.err.println("[glide] saturation disabled (shader error): " + t);
        }
    }
}
