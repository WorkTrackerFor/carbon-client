package com.lunarrs.carbon189;

import com.lunarrs.carbon.Menu;
import net.minecraft.client.gui.GuiScreen;
import org.lwjgl.input.Mouse;

import java.io.IOException;

/** The shared Carbon menu as a 1.8.9 screen. Esc closes (stock behaviour). */
public class CarbonGui189 extends GuiScreen {
    private final Menu menu = new Menu(true, "1.8.9");

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        menu.draw(new Painter189(), width, height, mouseX, mouseY);
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int button) throws IOException {
        if (button == 0) menu.click(mouseX, mouseY);
    }

    @Override
    public void handleMouseInput() throws IOException {
        super.handleMouseInput();
        menu.scroll(Mouse.getEventDWheel());
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }
}
