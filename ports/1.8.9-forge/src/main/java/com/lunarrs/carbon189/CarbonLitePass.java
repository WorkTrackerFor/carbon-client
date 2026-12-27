package com.lunarrs.carbon189;

import com.lunarrs.carbon.Config;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.shader.Framebuffer;
import net.minecraft.client.shader.Shader;
import net.minecraft.client.shader.ShaderUniform;
import net.minecraft.client.util.JsonException;
import org.lwjgl.opengl.GL13;
import org.lwjgl.util.vector.Matrix4f;

import java.io.IOException;

/**
 * CarbonLite low-end shader module: one screen-space post pass at the end of
 * world render (Forge RenderWorldLastEvent), implemented on 1.8.9's vanilla
 * shader API (net.minecraft.client.shader.*). 1.8.9 has NO PostEffectProcessor
 * and NO ShaderIndex/ShaderGroup attribute units — the vanilla Shader class
 * draws its own full-screen quad (Tessellator, POSITION_COLOR) through
 * ProjMat, binds the input framebuffer texture as "DiffuseSampler", and the
 * vertex shader derives screen UVs from Position/OutSize (vanilla blit.vsh
 * convention, #version 120 / gl_TexCoord-free).
 *
 * Shader files (resolved by ShaderManager/ShaderLoader under the hardcoded
 * minecraft namespace "shaders/program/<name>"):
 *   assets/minecraft/shaders/program/carbon/carbon_lite.{json,vsh,fsh}
 */
public final class CarbonLitePass {
    private static final String PROGRAM = "carbon/carbon_lite";

    private Shader shader;
    /** Scratch target so the pass never samples and writes mc's framebuffer at once. */
    private Framebuffer copy;
    private boolean broken;

    public void renderWorldLast(Minecraft mc, float partialTicks) {
        Config cfg = Config.CURRENT;
        if (!cfg.enabled() || broken) return;
        boolean lite = cfg.on("carbonLite");
        boolean grade = cfg.on("saturation");
        if (!lite && !grade) return;

        double sat = lite ? cfg.setting("carbonLite", "saturation", 1.12) : 1.0;
        if (grade) sat *= cfg.setting("saturation", "value", 1.2);
        double con = lite ? cfg.setting("carbonLite", "contrast", 1.06) : 1.0;
        double vig = lite ? cfg.setting("carbonLite", "vignette", 0.14) : 0.0;
        // Neutral early-out: ~defaults are a visual no-op.
        if (Math.abs(sat - 1.0) < 1.0E-4 && Math.abs(con - 1.0) < 1.0E-4 && Math.abs(vig) < 1.0E-4) return;

        try {
            int w = mc.displayWidth, h = mc.displayHeight;
            if (w <= 0 || h <= 0) return;
            ensure(mc, w, h);
            if (copy.framebufferWidth != w || copy.framebufferHeight != h)
                copy.createBindFramebuffer(w, h);

            // Screen-space matrix, identical to vanilla ShaderGroup.resetProjectionMatrix.
            Matrix4f proj = new Matrix4f();
            proj.m00 = 2.0F / (float) w;
            proj.m11 = 2.0F / (float) (-h);
            proj.m22 = -0.0020001999F;
            proj.m33 = 1.0F;
            proj.m03 = -1.0F;
            proj.m13 = 1.0F;
            proj.m23 = -1.0001999F;
            shader.setProjectionMatrix(proj);

            setUniform("Saturation", (float) sat);
            setUniform("Contrast", (float) con);
            setUniform("Vignette", (float) vig);

            // Save modelview+projection: the copy-back below leaves ortho/translate state.
            GlStateManager.matrixMode(5888); // GL_MODELVIEW
            GlStateManager.pushMatrix();
            GlStateManager.matrixMode(5889); // GL_PROJECTION
            GlStateManager.pushMatrix();

            // in = scene FBO (mc.getFramebuffer()), out = scratch copy FBO.
            shader.loadShader(partialTicks);

            // Copy the result back into the scene framebuffer so the final
            // screen blit (Framebuffer.framebufferRender) and the HUD see it.
            Framebuffer main = mc.getFramebuffer();
            main.bindFramebuffer(false);
            copy.framebufferRender(main.framebufferWidth, main.framebufferHeight);

            GlStateManager.popMatrix();       // restore GL_PROJECTION
            GlStateManager.matrixMode(5888);  // GL_MODELVIEW
            GlStateManager.popMatrix();       // restore GL_MODELVIEW

            // Restore GL state the pass leaves behind: FBO 0 bound, program 0,
            // texture0 unit rebound, depth/alpha off, blend off, copy-sized viewport.
            GlStateManager.viewport(0, 0, w, h);
            main.bindFramebuffer(true);
            GlStateManager.enableDepth();
            GlStateManager.enableAlpha();
            GlStateManager.disableBlend();
            GL13.glActiveTexture(GL13.GL_TEXTURE0);
            GlStateManager.bindTexture(0);
        } catch (Throwable t) {
            broken = true;
            System.err.println("[carbon189] CarbonLite pass failed, disabling module: " + t);
            if (cfg.on("carbonLite")) cfg.toggle("carbonLite");
            if (cfg.on("saturation")) cfg.toggle("saturation");
        }
    }

    private void ensure(Minecraft mc, int w, int h) throws JsonException, IOException {
        if (shader != null && copy != null) return;
        copy = new Framebuffer(w, h, true);
        copy.setFramebufferColor(0.0F, 0.0F, 0.0F, 0.0F);
        copy.createBindFramebuffer(w, h);
        shader = new Shader(mc.getResourceManager(), PROGRAM, mc.getFramebuffer(), copy);
    }

    private void setUniform(String name, float v) {
        ShaderUniform u = shader.getShaderManager().getShaderUniform(name);
        if (u != null) u.set(v);
    }
}