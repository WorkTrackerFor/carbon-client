package com.lunarrs.glide189;

import com.lunarrs.ui.Canvas;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.util.ResourceLocation;

import javax.imageio.ImageIO;
import java.io.InputStream;

/** Real-pixel drawing: begin() undoes the GUI scale, end() restores it. */
final class Canvas189 implements Canvas {
    private static ResourceLocation atlas;
    private static boolean loaded;

    static Canvas189 begin() {
        Minecraft mc = Minecraft.getMinecraft();
        if (!loaded) {
            loaded = true;
            try (InputStream in = Canvas189.class.getResourceAsStream("/carbonui/atlas.png")) {
                atlas = mc.getTextureManager().getDynamicTextureLocation("carbon_ui",
                        new DynamicTexture(ImageIO.read(in)));
            } catch (Exception e) {
                System.err.println("[carbon] UI atlas failed to load: " + e);
            }
        }
        float inv = 1f / new ScaledResolution(mc).getScaleFactor();
        GlStateManager.pushMatrix();
        GlStateManager.scale(inv, inv, 1f);
        return new Canvas189();
    }

    void end() {
        GlStateManager.color(1f, 1f, 1f, 1f);
        GlStateManager.popMatrix();
    }

    @Override public void fill(int x1, int y1, int x2, int y2, int argb) { Gui.drawRect(x1, y1, x2, y2, argb); }

    @Override public void image(int x, int y, int u, int v, int w, int h, int argb) {
        if (atlas == null) return;
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
        GlStateManager.color((argb >> 16 & 255) / 255f, (argb >> 8 & 255) / 255f,
                (argb & 255) / 255f, (argb >>> 24) / 255f);
        Minecraft.getMinecraft().getTextureManager().bindTexture(atlas);
        Gui.drawModalRectWithCustomSizedTexture(x, y, u, v, w, h, ATLAS_W, ATLAS_H);
    }
}
