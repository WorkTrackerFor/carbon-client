package com.lunarrs.glide.gui;

import com.lunarrs.ui.Canvas;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.util.Identifier;

import java.io.InputStream;

/** Real-pixel drawing: begin() undoes the GUI scale, end() restores it. */
public final class Canvas21 implements Canvas {
    private static final Identifier ATLAS = Identifier.of("glide", "carbon_ui_atlas");
    private static boolean loaded;
    private final DrawContext ctx;

    private Canvas21(DrawContext ctx) { this.ctx = ctx; }

    public static Canvas21 begin(DrawContext ctx) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (!loaded) {
            loaded = true;
            try (InputStream in = Canvas21.class.getResourceAsStream("/carbonui/atlas.png")) {
                mc.getTextureManager().registerTexture(ATLAS, new NativeImageBackedTexture(NativeImage.read(in)));
            } catch (Exception e) {
                System.err.println("[carbon] UI atlas failed to load: " + e);
            }
        }
        float inv = (float) (1.0 / mc.getWindow().getScaleFactor());
        ctx.getMatrices().push();
        ctx.getMatrices().scale(inv, inv, 1f);
        return new Canvas21(ctx);
    }

    public void end() { ctx.getMatrices().pop(); }

    @Override public void fill(int x1, int y1, int x2, int y2, int argb) { ctx.fill(x1, y1, x2, y2, argb); }

    @Override public void image(int x, int y, int u, int v, int w, int h, int argb) {
        RenderSystem.enableBlend();
        ctx.setShaderColor((argb >> 16 & 255) / 255f, (argb >> 8 & 255) / 255f,
                (argb & 255) / 255f, (argb >>> 24) / 255f);
        ctx.drawTexture(ATLAS, x, y, (float) u, (float) v, w, h, ATLAS_W, ATLAS_H);
        ctx.setShaderColor(1f, 1f, 1f, 1f);
    }
}
