package com.lunarrs.glide189;

import com.lunarrs.ui.Menu;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.ScaledResolution;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** The Carbon mod menu on 1.8.9. Layout and drawing live in the shared {@link Menu}. */
public class GlideGui189 extends GuiScreen implements Menu.Host {
    private static final String[][] ROWS = {
        { "fps", "FPS", "HUD" }, { "ping", "Ping", "HUD" }, { "coords", "Coordinates", "HUD" },
        { "clock", "Clock", "HUD" }, { "cps", "CPS", "HUD" }, { "keystrokes", "Keystrokes", "HUD" },
        { "armorStatus", "Armor status", "HUD" }, { "potionStatus", "Potion status", "HUD" },
        { "damageTint", "Damage tint", "Visual" }, { "carbonLite", "CarbonLite", "Visual" },
        { "crosshair", "Crosshair", "Visual" }, { "fullbright", "Fullbright", "Visual" },
        { "fovChanger", "FOV changer", "Player" }, { "zoom", "Zoom (C)", "Player" },
        { "toggleSprint", "Toggle sprint", "Player" }, { "autoRespawn", "Auto respawn", "Player" },
        { "fpsUnlock", "FPS unlock", "Boost" },
    };

    private final Menu menu = new Menu(this);

    @Override public List<Menu.Item> items() {
        List<Menu.Item> out = new ArrayList<Menu.Item>();
        for (String[] r : ROWS) out.add(new Menu.Item(r[0], r[1], r[2]));
        return out;
    }
    @Override public boolean isOn(String id) { return State189.CURRENT.on(id); }
    @Override public void toggle(String id) {
        State189.CURRENT.modules.put(id, !State189.CURRENT.on(id));
    }
    @Override public List<Menu.Slider> sliders(String id) { return Collections.<Menu.Slider>emptyList(); }
    @Override public void set(String module, String key, double value) {}
    @Override public void save() { State189.save(State189.CURRENT); }
    @Override public boolean canEditHud() { return false; }
    @Override public void editHud() {}
    @Override public List<Menu.Action> actions() { return Collections.<Menu.Action>emptyList(); }
    @Override public void action(int index) {}

    private int px(int v) { return v * new ScaledResolution(mc).getScaleFactor(); }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        Canvas189 canvas = Canvas189.begin();
        menu.draw(canvas, mc.displayWidth, mc.displayHeight, px(mouseX), px(mouseY));
        canvas.end();
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int button) throws IOException {
        menu.click(px(mouseX), px(mouseY), button);
    }

    @Override
    public void handleMouseInput() throws IOException {
        super.handleMouseInput();
        menu.scroll(Mouse.getEventDWheel());
    }

    @Override
    protected void keyTyped(char typedChar, int keyCode) throws IOException {
        if (keyCode == Keyboard.KEY_ESCAPE) {
            if (!menu.escape()) mc.displayGuiScreen(null);
        } else if (keyCode == Keyboard.KEY_BACK) menu.backspace();
        else menu.type(typedChar);
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }
}
