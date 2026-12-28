package com.lunarrs.glide.gui;

import com.lunarrs.glide.Glide;
import com.lunarrs.glide.Glide.State;
import com.lunarrs.ui.Menu;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** The Carbon mod menu. Layout and drawing live in the shared {@link Menu}. */
public class GlideScreen extends Screen implements Menu.Host {
    private static final String[][] PRESETS = {
        { "pvp", "PvP" }, { "fps", "FPS" }, { "clean", "Clean" }, { "streamer", "Stream" }
    };
    /** not a module: the backgrounds switch for all HUD widgets */
    private static final String BACKGROUNDS = "hudBackground";

    private final Menu menu = new Menu(this);
    private boolean capturing;

    public GlideScreen() { super(Text.literal("Carbon")); }

    @Override public boolean shouldPause() { return false; }

    // ---------- menu host ----------

    @Override public List<Menu.Item> items() {
        List<Menu.Item> out = new ArrayList<>();
        for (String[] def : Glide.MODULES) out.add(new Menu.Item(def[0], def[1], def[2]));
        out.add(new Menu.Item(BACKGROUNDS, "Backgrounds", "HUD"));
        return out;
    }

    @Override public boolean isOn(String id) {
        return id.equals(BACKGROUNDS)
                ? State.CURRENT.setting("hud", "background", 1) > 0.5
                : State.CURRENT.on(id);
    }

    @Override public void toggle(String id) {
        State cfg = State.CURRENT;
        if (id.equals(BACKGROUNDS))
            cfg.settings.computeIfAbsent("hud", k -> new LinkedHashMap<>()).put("background", isOn(id) ? 0.0 : 1.0);
        else cfg.modules.put(id, !cfg.on(id));
    }

    @Override public List<Menu.Slider> sliders(String id) {
        List<Menu.Slider> out = new ArrayList<>();
        for (Object[] d : State.settingsOf(id))
            out.add(new Menu.Slider((String) d[0], (String) d[1], (String) d[2], (Double) d[3], (Double) d[4],
                    (Double) d[5], State.CURRENT.setting((String) d[0], (String) d[1], (Double) d[6])));
        return out;
    }

    @Override public void set(String module, String key, double value) {
        State.CURRENT.settings.computeIfAbsent(module, k -> new LinkedHashMap<>()).put(key, value);
    }

    @Override public void save() { State.save(State.CURRENT); }

    @Override public boolean canEditHud() { return true; }

    @Override public void editHud() { client.setScreen(new HudEditorScreen()); }

    @Override public List<Menu.Action> actions() {
        List<Menu.Action> out = new ArrayList<>();
        for (String[] p : PRESETS) out.add(new Menu.Action(p[1], p[0].equals(State.CURRENT.preset)));
        out.add(new Menu.Action(capturing ? "Press a key..." : Glide.menuKeyLabel(State.CURRENT.menuKey), capturing));
        return out;
    }

    @Override public void action(int i) {
        if (i == 4) capturing = true;
        else {
            State.CURRENT.applyPreset(PRESETS[i][0]);
            State.save(State.CURRENT);
        }
    }

    // ---------- screen ----------

    private int px(double v) { return (int) Math.round(v * client.getWindow().getScaleFactor()); }

    @Override
    public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
        Canvas21 canvas = Canvas21.begin(ctx);
        menu.draw(canvas, client.getWindow().getFramebufferWidth(), client.getWindow().getFramebufferHeight(),
                px(mouseX), px(mouseY));
        canvas.end();
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (capturing) capturing = false;
        else menu.click(px(mx), px(my), button);
        return true;
    }

    @Override
    public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        menu.drag(px(mx));
        return true;
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        menu.release();
        return true;
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double horiz, double vert) {
        menu.scroll(vert);
        return true;
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (capturing) {
            // Esc (256) cancels; unknown keys (-1) can't be polled
            if (keyCode != 256 && keyCode >= 0) {
                State.CURRENT.menuKey = keyCode;
                State.save(State.CURRENT);
            }
            capturing = false;
            return true;
        }
        if (keyCode == 256) {
            if (!menu.escape()) close();
            return true;
        }
        if (keyCode == State.CURRENT.menuKey) {
            close();
            return true;
        }
        if (keyCode == 259) { // Backspace
            menu.backspace();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean charTyped(char chr, int modifiers) {
        if (!capturing) menu.type(chr);
        return true;
    }

    @Override
    public void close() {
        State.save(State.CURRENT);
        client.setScreen(null);
    }
}
