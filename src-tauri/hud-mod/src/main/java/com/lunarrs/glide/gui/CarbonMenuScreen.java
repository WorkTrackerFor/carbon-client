package com.lunarrs.glide.gui;

import com.lunarrs.glide.Glide;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.multiplayer.MultiplayerScreen;
import net.minecraft.client.gui.screen.option.OptionsScreen;
import net.minecraft.client.gui.screen.world.SelectWorldScreen;
import net.minecraft.text.Text;

/**
 * Carbon title screen replacing the vanilla one: gradient backdrop, logo,
 * stacked buttons, signed-in name and a footer with the menu-key hint. No panorama texture needed (keeps startup lean).
 */
public class CarbonMenuScreen extends Screen {
    private static final String[] BTNS = {
        "Singleplayer", "Multiplayer", "Options", "Carbon Modules", "Quit Game"
    };
    private final int btnW = 200, btnH = 20, gap = 5;
    private final String footer = "Carbon 1.4.0 · 1.21.1 · "
            + (FabricLoader.getInstance().isModLoaded("sodium") ? "Sodium on" : "Sodium not installed");

    public CarbonMenuScreen() { super(Text.literal("Carbon")); }

    private int btnX() { return width / 2 - btnW / 2; }
    private int btnY0() { return height / 2 - 24; }
    private int btnY(int i) { return btnY0() + i * (btnH + gap); }

    @Override
    public void renderBackground(DrawContext ctx, int mouseX, int mouseY, float delta) {
        // Screen.renderBackground default blurs; we draw our own bg instead.
    }

    @Override
    public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
        ctx.fillGradient(0, 0, width, height, 0xFF0B0E13, 0xFF151C24);

        int cx = width / 2;
        CarbonTheme.logo(ctx, cx, height / 2 - 82, 18);
        var mats = ctx.getMatrices();
        mats.push();
        mats.translate((float) cx, height / 2 - 56f, 0f);
        mats.scale(3f, 3f, 1f);
        ctx.drawTextWithShadow(textRenderer, "CARBON", -textRenderer.getWidth("CARBON") / 2, 0, CarbonTheme.TEXT);
        mats.pop();

        for (int i = 0; i < BTNS.length; i++) {
            boolean hov = CarbonTheme.inside(mouseX, mouseY, btnX(), btnY(i), btnW, btnH);
            boolean accent = i == 3;
            CarbonTheme.roundRect(ctx, btnX(), btnY(i), btnW, btnH, 8,
                    hov ? CarbonTheme.CARD_HOV : CarbonTheme.CARD);
            CarbonTheme.roundBorder(ctx, btnX(), btnY(i), btnW, btnH, 8,
                    hov || accent ? CarbonTheme.ACCENT : CarbonTheme.HAIR);
            int tw = textRenderer.getWidth(BTNS[i]);
            ctx.drawTextWithShadow(textRenderer, BTNS[i], btnX() + (btnW - tw) / 2,
                    btnY(i) + (btnH - 7) / 2, CarbonTheme.TEXT);
        }

        // signed-in name, top right
        String name = client.getSession().getUsername();
        int bw = textRenderer.getWidth(name) + 26;
        CarbonTheme.roundRect(ctx, width - bw - 8, 8, bw, 16, 8, CarbonTheme.CARD);
        CarbonTheme.logo(ctx, width - bw - 2, 18, 6, CarbonTheme.ACCENT);
        ctx.drawTextWithShadow(textRenderer, name, width - bw + 10, 12, CarbonTheme.TEXT);

        ctx.drawTextWithShadow(textRenderer, footer, 8, height - 12, CarbonTheme.MUTED);
        String right = Glide.menuKeyLabel(Glide.State.CURRENT.menuKey) + " opens modules";
        ctx.drawTextWithShadow(textRenderer, right,
                width - textRenderer.getWidth(right) - 8, height - 12, CarbonTheme.MUTED);
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (button != 0) return super.mouseClicked(mx, my, button);
        for (int i = 0; i < BTNS.length; i++) {
            if (CarbonTheme.inside(mx, my, btnX(), btnY(i), btnW, btnH)) {
                switch (i) {
                    case 0 -> client.setScreen(new SelectWorldScreen(this));
                    case 1 -> client.setScreen(new MultiplayerScreen(this));
                    case 2 -> client.setScreen(new OptionsScreen(this, client.options));
                    case 3 -> client.setScreen(new GlideScreen());
                    case 4 -> client.stop();
                }
                return true;
            }
        }
        return super.mouseClicked(mx, my, button);
    }
}
