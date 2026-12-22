package com.lunarrs.glide189;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;

import java.io.IOException;

/**
 * Carbon module GUI for 1.8.9: toggle buttons, Esc closes.
 * Jett-style skin: square, matte, teal — flat panel fill, card buttons with a
 * 1px teal border, hover swap + accent text. Hit-testing is the stock
 * buttonList/actionPerformed flow.
 */
public class GlideGui189 extends GuiScreen {
    static final int PANEL = 0xC80A0B0D;
    static final int CARD = 0xD613151A;
    static final int CARD_HOV = 0xD61B1F27;
    static final int ACCENT = 0xFF3EE6C4;
    static final int TEXT = 0xFFE8ECF2;
    static final int MUTED = 0xFF7F8896;

    private static final String[][] ROWS = {
        { "fps", "FPS" }, { "ping", "Ping" }, { "coords", "Coordinates" },
        { "clock", "Clock" }, { "cps", "CPS" }, { "keystrokes", "Keystrokes" },
        { "damageTint", "Damage tint" }, { "carbonLite", "CarbonLite Shader" },
        { "crosshair", "Custom crosshair" }, { "fullbright", "Fullbright" },
        { "fovChanger", "FOV changer" }, { "zoom", "Zoom (C)" },
        { "toggleSprint", "Toggle sprint" },
    };

    private int titleY;

    @Override
    public void initGui() {
        buttonList.clear();
        int x = width / 2 - 100;
        int startY = height / 2 - (ROWS.length * 24) / 2;
        titleY = startY - 26;
        for (int i = 0; i < ROWS.length; i++) {
            String id = ROWS[i][0];
            boolean on = State189.CURRENT.on(id);
            buttonList.add(new JettButton(i, x, startY + i * 24, 200, 20,
                    ROWS[i][1] + ": " + (on ? "ON" : "OFF")));
        }
    }

    @Override
    protected void actionPerformed(GuiButton button) throws IOException {
        if (button.id < 0 || button.id >= ROWS.length) return;
        String id = ROWS[button.id][0];
        State189 cfg = State189.CURRENT;
        cfg.modules.put(id, !cfg.on(id));
        State189.save(cfg);
        initGui();
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        // Matte panel backdrop (replaces the vanilla dirt background).
        Gui.drawRect(0, 0, width, height, PANEL);
        // Tiny diamond mark above the title.
        int cx = width / 2;
        for (int i = 0; i < 5; i++) {
            int half = i < 2 ? i : 4 - i;
            Gui.drawRect(cx - half, titleY - 14 + i, cx + half + 1, titleY - 13 + i, ACCENT);
        }
        drawCenteredString(fontRendererObj, "CARBON", cx, titleY, ACCENT);
        drawCenteredString(fontRendererObj, "GLIDE 1.8.9", cx, titleY + 12, MUTED);
        super.drawScreen(mouseX, mouseY, partialTicks);
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }

    /** Square toggle button: CARD fill, teal border; hover CARD_HOV + accent text. */
    static class JettButton extends GuiButton {
        JettButton(int id, int x, int y, int w, int h, String label) {
            super(id, x, y, w, h, label);
        }

        @Override
        public void drawButton(Minecraft mc, int mouseX, int mouseY) {
            if (!visible) return;
            boolean hov = mouseX >= xPosition && mouseX < xPosition + width && mouseY >= yPosition && mouseY < yPosition + height;
            Gui.drawRect(xPosition, yPosition, xPosition + width, yPosition + height, ACCENT);
            Gui.drawRect(xPosition + 1, yPosition + 1, xPosition + width - 1, yPosition + height - 1, hov ? CARD_HOV : CARD);
            FontRenderer fr = mc.fontRendererObj;
            fr.drawStringWithShadow(displayString, xPosition + 6, yPosition + (height - fr.FONT_HEIGHT) / 2,
                    hov ? ACCENT : TEXT);
        }
    }
}