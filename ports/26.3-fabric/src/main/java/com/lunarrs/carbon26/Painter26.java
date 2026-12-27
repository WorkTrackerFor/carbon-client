package com.lunarrs.carbon26;

import com.lunarrs.carbon.Painter;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

public final class Painter26 implements Painter {
    private final GuiGraphicsExtractor g;
    private final Font font;

    public Painter26(GuiGraphicsExtractor g, Font font) {
        this.g = g;
        this.font = font;
    }

    @Override public void fill(int x1, int y1, int x2, int y2, int argb) { g.fill(x1, y1, x2, y2, argb); }
    @Override public void text(String s, int x, int y, int argb) { g.text(font, s, x, y, argb, true); }
    @Override public int width(String s) { return font.width(s); }
}
