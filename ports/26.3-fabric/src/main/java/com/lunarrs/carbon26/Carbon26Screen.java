package com.lunarrs.carbon26;

import com.lunarrs.carbon.Menu;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

public class Carbon26Screen extends Screen {
    private final Menu menu = new Menu(false, "26.3");

    public Carbon26Screen() { super(Component.literal("Carbon")); }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        menu.draw(new Painter26(g, Minecraft.getInstance().font), width, height, mouseX, mouseY);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (event.button() != 0) return super.mouseClicked(event, doubleClick);
        menu.click((int) event.x(), (int) event.y());
        return true;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        menu.scroll(scrollY);
        return true;
    }

    @Override
    public boolean isPauseScreen() { return false; }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (event.key() == 41) { // SDL ESCAPE
            Minecraft.getInstance().setScreenAndShow(null);
            return true;
        }
        return super.keyPressed(event);
    }
}
