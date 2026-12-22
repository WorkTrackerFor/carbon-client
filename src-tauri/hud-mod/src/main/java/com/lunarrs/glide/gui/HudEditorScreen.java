package com.lunarrs.glide.gui;

import com.lunarrs.glide.Glide.State;
import com.lunarrs.glide.hud.GlideHud;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;

/**
 * HUD edit mode: drag widgets (they snap to the screen edges, the centre and
 * each other), wheel over one to scale it 0.5x-2.5x, R resets the hovered
 * one, Esc goes back. Positions are saved as screen fractions.
 */
public class HudEditorScreen extends Screen {
    private static final int SNAP = 5;

    private String dragId;
    private double grabDx, grabDy;
    private int lastMx, lastMy;
    private int guideX = -1, guideY = -1;

    public HudEditorScreen() { super(Text.literal("Edit HUD")); }

    @Override public boolean shouldPause() { return false; }

    private int doneX() { return width / 2 - 72; }
    private int resetX() { return width / 2 + 2; }
    private int barY() { return height - 44; }

    private GlideHud.Element hit(double mx, double my) {
        if (client.player == null) return null;
        GlideHud.Element found = null;
        // later widgets are drawn on top, so the last match wins
        for (GlideHud.Element e : GlideHud.layout(client, true))
            if (e.visible && CarbonTheme.inside(mx, my, e.x, e.y, e.w, e.h)) found = e;
        return found;
    }

    private GlideHud.Element byId(String id) {
        for (GlideHud.Element e : GlideHud.layout(client, true))
            if (e.visible && e.id.equals(id)) return e;
        return null;
    }

    @Override
    public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
        lastMx = mouseX;
        lastMy = mouseY;
        ctx.fill(0, 0, width, height, 0x66000000);
        for (int gx = width / 2 % 20; gx < width; gx += 20) ctx.fill(gx, 0, gx + 1, height, 0x0CE8ECF2);
        for (int gy = height / 2 % 20; gy < height; gy += 20) ctx.fill(0, gy, width, gy + 1, 0x0CE8ECF2);
        ctx.fill(width / 2, 0, width / 2 + 1, height, 0x30E8ECF2);
        ctx.fill(0, height / 2, width, height / 2 + 1, 0x30E8ECF2);
        if (guideX >= 0) ctx.fill(guideX, 0, guideX + 1, height, 0xC03EE6C4);
        if (guideY >= 0) ctx.fill(0, guideY, width, guideY + 1, 0xC03EE6C4);

        if (client.player == null) {
            String msg = "Join a world to arrange the HUD";
            ctx.drawTextWithShadow(textRenderer, msg, (width - textRenderer.getWidth(msg)) / 2,
                    height / 2 - 20, CarbonTheme.TEXT);
        } else {
            GlideHud.Element hovered = dragId != null ? byId(dragId) : hit(mouseX, mouseY);
            for (GlideHud.Element e : GlideHud.layout(client, true)) {
                if (!e.visible) continue;
                GlideHud.draw(ctx, client, e);
                CarbonTheme.roundBorder(ctx, e.x - 1, e.y - 1, e.w + 2, e.h + 2, 3,
                        e == hovered ? CarbonTheme.ACCENT : 0x50E8ECF2);
            }
            if (hovered != null) {
                String chip = hovered.name + " · " + State.CURRENT.scale(hovered.id) + "x";
                int cw = textRenderer.getWidth(chip) + 10;
                int cx = Math.max(2, Math.min(hovered.x, width - cw - 2));
                int cy = hovered.y >= 16 ? hovered.y - 15 : hovered.y + hovered.h + 3;
                CarbonTheme.roundRect(ctx, cx, cy, cw, 13, 4, CarbonTheme.PANEL);
                ctx.drawTextWithShadow(textRenderer, chip, cx + 5, cy + 3, CarbonTheme.TEXT);
            }
        }

        button(ctx, doneX(), "Done", mouseX, mouseY, CarbonTheme.ACCENT, CarbonTheme.ACCENT_HOV);
        button(ctx, resetX(), "Reset all", mouseX, mouseY, CarbonTheme.CARD, CarbonTheme.CARD_HOV);
        String hint = "Drag to move · Scroll to resize · R resets one · Esc back";
        ctx.drawTextWithShadow(textRenderer, hint, (width - textRenderer.getWidth(hint)) / 2,
                height - 18, CarbonTheme.MUTED);
    }

    private void button(DrawContext ctx, int x, String s, int mx, int my, int bg, int hover) {
        CarbonTheme.roundRect(ctx, x, barY(), 70, 18, 6,
                CarbonTheme.inside(mx, my, x, barY(), 70, 18) ? hover : bg);
        ctx.drawTextWithShadow(textRenderer, s, x + (70 - textRenderer.getWidth(s)) / 2,
                barY() + 5, CarbonTheme.TEXT);
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (button != 0) return super.mouseClicked(mx, my, button);
        if (CarbonTheme.inside(mx, my, doneX(), barY(), 70, 18)) {
            client.setScreen(new GlideScreen());
            return true;
        }
        if (CarbonTheme.inside(mx, my, resetX(), barY(), 70, 18)) {
            State.CURRENT.positions.clear();
            State.CURRENT.scales.clear();
            State.save(State.CURRENT);
            return true;
        }
        GlideHud.Element e = hit(mx, my);
        if (e != null) {
            dragId = e.id;
            grabDx = mx - e.x;
            grabDy = my - e.y;
            return true;
        }
        return super.mouseClicked(mx, my, button);
    }

    /** Best snap along one axis: {new position, guide line or -1}. */
    private int[] snap(int pos, int size, int screen, GlideHud.Element self, boolean horizontal) {
        int[] best = { pos, -1 };
        int[] bestDist = { SNAP + 1 };
        // screen edges and centre
        consider(best, bestDist, pos, 3, 3);
        consider(best, bestDist, pos, screen - size - 3, screen - 3);
        consider(best, bestDist, pos, (screen - size) / 2, screen / 2);
        for (GlideHud.Element e : GlideHud.layout(client, true)) {
            if (!e.visible || e == self) continue;
            int a = horizontal ? e.x : e.y;
            int len = horizontal ? e.w : e.h;
            consider(best, bestDist, pos, a, a);                           // align starts
            consider(best, bestDist, pos, a + len - size, a + len);        // align ends
            consider(best, bestDist, pos, a + len + 2, a + len + 1);       // sit after
            consider(best, bestDist, pos, a - size - 2, a - 1);            // sit before
        }
        return best;
    }

    private static void consider(int[] best, int[] bestDist, int pos, int candidate, int guide) {
        int d = Math.abs(candidate - pos);
        if (d < bestDist[0]) {
            bestDist[0] = d;
            best[0] = candidate;
            best[1] = guide;
        }
    }

    @Override
    public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        if (dragId == null || button != 0) return super.mouseDragged(mx, my, button, dx, dy);
        GlideHud.Element self = byId(dragId);
        if (self == null) return true;
        int[] sx = snap((int) (mx - grabDx), self.w, width, self, true);
        int[] sy = snap((int) (my - grabDy), self.h, height, self, false);
        guideX = sx[1];
        guideY = sy[1];
        State.CURRENT.positions.put(dragId, new double[] {
                (double) Math.max(0, Math.min(sx[0], width - self.w)) / width,
                (double) Math.max(0, Math.min(sy[0], height - self.h)) / height });
        return true;
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        if (dragId != null && button == 0) {
            dragId = null;
            guideX = guideY = -1;
            State.save(State.CURRENT);
            return true;
        }
        return super.mouseReleased(mx, my, button);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double horiz, double vert) {
        GlideHud.Element e = hit(mx, my);
        if (e != null && vert != 0) {
            double s = State.CURRENT.scale(e.id) + (vert > 0 ? 0.1 : -0.1);
            State.CURRENT.scales.put(e.id, Math.max(0.5, Math.min(2.5, Math.round(s * 10) / 10.0)));
            State.save(State.CURRENT);
            return true;
        }
        return super.mouseScrolled(mx, my, horiz, vert);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == 256) { // Esc
            client.setScreen(new GlideScreen());
            return true;
        }
        if (keyCode == 82) { // R
            GlideHud.Element e = hit(lastMx, lastMy);
            if (e != null) {
                State.CURRENT.positions.remove(e.id);
                State.CURRENT.scales.remove(e.id);
                State.save(State.CURRENT);
                return true;
            }
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }
}
