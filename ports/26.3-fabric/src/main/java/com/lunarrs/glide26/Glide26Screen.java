package com.lunarrs.glide26;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;

import net.minecraft.client.input.KeyEvent;

import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/** Minimal Carbon module GUI for 26.3: click rows to toggle, Esc closes.
 *  Jett restyle: dark translucent panel, teal accent, hover fill on the
 *  row under the mouse, diamond mark above the CARBON title. */
public class Glide26Screen extends Screen {
    private static final int PANEL = 0xC80A0B0D;
    private static final int CARD = 0xD613151A;
    private static final int HOVER = 0xD61B1F27;
    private static final int TEXT = 0xFFE8ECF2;
    private static final int MUTED = 0xFF7F8896;
    private static final int ACCENT = 0xFF3EE6C4;

    public Glide26Screen() { super(Component.literal("CARBON")); }

    private int panelX() { return width / 2 - 140; }
    private int panelY() { return height / 2 - 120; }
    private int rowY(int i) { return height / 2 - 90 + i * 20; }
    private int rowX() { return width / 2 - 120; }
    private int rowW() { return 240; }

    private boolean rowHovered(int i, int mouseX, int mouseY) {
        int ry = rowY(i);
        return mouseX >= rowX() && mouseX < rowX() + rowW()
                && mouseY >= ry - 2 && mouseY < ry + 15;
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        Font font = Minecraft.getInstance().font;
        g.fill(0, 0, width, height, 0x78000000);
        int x = panelX(), y = panelY();
        g.fill(x, y, x + 280, y + 310, PANEL);
        // tiny diamond mark above the title
        int cx = x + 18, ty = y + 4;
        g.fill(cx, ty, cx + 1, ty + 1, ACCENT);
        g.fill(cx - 1, ty + 1, cx + 1, ty + 2, ACCENT);
        g.fill(cx, ty + 2, cx + 1, ty + 3, ACCENT);
        g.text(font, "CARBON", x + 12, y + 10, ACCENT, true);
        var cfg = Glide26.State.CURRENT;
        for (int i = 0; i < Glide26.MODULES.length; i++) {
            String[] def = Glide26.MODULES[i];
            boolean on = cfg.on(def[0]);
            int ry = rowY(i);
            g.fill(rowX(), ry - 2, rowX() + rowW(), ry + 15,
                    rowHovered(i, mouseX, mouseY) ? HOVER : CARD);
            if (on) g.fill(rowX(), ry + 2, rowX() + 2, ry + 11, ACCENT);
            g.text(font, def[1], rowX() + 10, ry + 2, on ? TEXT : MUTED, true);
            String st = on ? "on" : "off";
            g.text(font, st, rowX() + rowW() - 8 - font.width(st), ry + 2, on ? ACCENT : MUTED, true);
        }
        String hint = "click to toggle · Esc close";
        g.text(font, hint, width / 2 - font.width(hint) / 2, y + 292, MUTED, true);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (event.button() != 0) return super.mouseClicked(event, doubleClick);
        for (int i = 0; i < Glide26.MODULES.length; i++) {
            int ry = rowY(i);
            if (event.x() >= rowX() && event.x() < rowX() + rowW()
                    && event.y() >= ry - 2 && event.y() < ry + 15) {
                String id = Glide26.MODULES[i][0];
                var cfg = Glide26.State.CURRENT;
                cfg.modules.put(id, !cfg.on(id));
                Glide26.State.save(cfg);
                return true;
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (event.key() == 41) { // SDL ESCAPE
            Minecraft.getInstance().setScreenAndShow(null);
            return true;
        }
        return super.keyPressed(event);
    }
}