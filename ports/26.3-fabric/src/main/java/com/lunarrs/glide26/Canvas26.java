package com.lunarrs.glide26;

import com.lunarrs.ui.Canvas;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;

import java.io.InputStream;

/** Real-pixel drawing: begin() undoes the GUI scale, end() restores it. */
public final class Canvas26 implements Canvas {
    private static final Identifier ATLAS = Identifier.fromNamespaceAndPath("glide", "carbon_ui_atlas");
    private static boolean loaded;
    private final GuiGraphicsExtractor g;

    private Canvas26(GuiGraphicsExtractor g) { this.g = g; }

    public static Canvas26 begin(GuiGraphicsExtractor g) {
        Minecraft mc = Minecraft.getInstance();
        if (!loaded) {
            loaded = true;
            try (InputStream in = Canvas26.class.getResourceAsStream("/carbonui/atlas.png")) {
                NativeImage image = NativeImage.read(in);
                mc.getTextureManager().register(ATLAS, new DynamicTexture(() -> "carbon ui", image));
            } catch (Exception e) {
                System.err.println("[carbon] UI atlas failed to load: " + e);
            }
        }
        float inv = 1f / (float) mc.getWindow().getGuiScale();
        g.pose().pushMatrix();
        g.pose().scale(inv, inv);
        return new Canvas26(g);
    }

    public void end() { g.pose().popMatrix(); }

    @Override public void fill(int x1, int y1, int x2, int y2, int argb) { g.fill(x1, y1, x2, y2, argb); }

    @Override public void image(int x, int y, int u, int v, int w, int h, int argb) {
        g.blit(RenderPipelines.GUI_TEXTURED, ATLAS, x, y, (float) u, (float) v, w, h, ATLAS_W, ATLAS_H, argb);
    }
}
