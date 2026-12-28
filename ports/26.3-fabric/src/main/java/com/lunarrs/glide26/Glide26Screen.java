package com.lunarrs.glide26;

import com.lunarrs.ui.Menu;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/** The Carbon mod menu on 26.3. Layout and drawing live in the shared {@link Menu}. */
public class Glide26Screen extends Screen implements Menu.Host {
    private final Menu menu = new Menu(this);

    public Glide26Screen() { super(Component.literal("Carbon")); }

    @Override public boolean isPauseScreen() { return false; }

    private static String category(String id) {
        return switch (id) {
            case "damageTint", "fullbright", "carbonLite" -> "Visual";
            case "fovChanger", "zoom", "toggleSprint", "hurtCamFix" -> "Player";
            default -> "HUD";
        };
    }

    @Override public List<Menu.Item> items() {
        List<Menu.Item> out = new ArrayList<>();
        for (String[] d : Glide26.MODULES) out.add(new Menu.Item(d[0], d[1], category(d[0])));
        return out;
    }
    @Override public boolean isOn(String id) { return Glide26.State.CURRENT.on(id); }
    @Override public void toggle(String id) {
        var cfg = Glide26.State.CURRENT;
        cfg.modules.put(id, !cfg.on(id));
    }
    @Override public List<Menu.Slider> sliders(String id) { return List.of(); }
    @Override public void set(String module, String key, double value) {}
    @Override public void save() { Glide26.State.save(Glide26.State.CURRENT); }
    @Override public boolean canEditHud() { return false; }
    @Override public void editHud() {}
    @Override public List<Menu.Action> actions() { return List.of(); }
    @Override public void action(int index) {}

    private static int px(double v) {
        return (int) Math.round(v * Minecraft.getInstance().getWindow().getGuiScale());
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        var window = Minecraft.getInstance().getWindow();
        Canvas26 canvas = Canvas26.begin(g);
        menu.draw(canvas, px(window.getGuiScaledWidth()), px(window.getGuiScaledHeight()), px(mouseX), px(mouseY));
        canvas.end();
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        menu.click(px(event.x()), px(event.y()), event.button() == 1 ? 1 : 0);
        return true;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        menu.scroll(scrollY);
        return true;
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (event.key() == 41) { // SDL ESCAPE
            if (!menu.escape()) Minecraft.getInstance().setScreenAndShow(null);
            return true;
        }
        if (event.key() == 42) { // SDL BACKSPACE
            menu.backspace();
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public boolean charTyped(CharacterEvent event) {
        menu.type((char) event.codepoint());
        return true;
    }
}
