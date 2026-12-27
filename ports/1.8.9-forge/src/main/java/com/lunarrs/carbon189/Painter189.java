package com.lunarrs.carbon189;

import com.lunarrs.carbon.Painter;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;

final class Painter189 implements Painter {
    private final Minecraft mc = Minecraft.getMinecraft();

    @Override public void fill(int x1, int y1, int x2, int y2, int argb) { Gui.drawRect(x1, y1, x2, y2, argb); }
    @Override public void text(String s, int x, int y, int argb) { mc.fontRendererObj.drawStringWithShadow(s, x, y, argb); }
    @Override public int width(String s) { return mc.fontRendererObj.getStringWidth(s); }
}
