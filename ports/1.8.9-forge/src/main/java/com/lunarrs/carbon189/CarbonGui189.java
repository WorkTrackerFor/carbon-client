package com.lunarrs.carbon189;

import com.lunarrs.carbon.Menu;
import net.minecraft.client.gui.GuiScreen;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;

import java.io.IOException;

/** The shared Carbon menu as a 1.8.9 screen. Esc closes (after clearing a search). */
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
    protected void mouseClickMove(int mouseX, int mouseY, int clickedMouseButton, long timeSinceLastClick) {
        if (clickedMouseButton == 0) menu.drag(mouseX, mouseY);
    }

    @Override
    protected void mouseReleased(int mouseX, int mouseY, int state) {
        menu.release();
    }

    @Override
    public void handleMouseInput() throws IOException {
        super.handleMouseInput();
        menu.scroll(Mouse.getEventDWheel());
    }

    @Override
    protected void keyTyped(char typedChar, int keyCode) throws IOException {
        if (keyCode == Keyboard.KEY_ESCAPE) {
            if (menu.escape()) return;
            super.keyTyped(typedChar, keyCode);
            return;
        }
        if (keyCode == Keyboard.KEY_BACK && menu.backspace()) return;
        if (menu.charTyped(typedChar)) return;
        super.keyTyped(typedChar, keyCode);
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }
}
