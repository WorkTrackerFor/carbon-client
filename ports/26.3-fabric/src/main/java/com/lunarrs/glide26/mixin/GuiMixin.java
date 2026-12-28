package com.lunarrs.glide26.mixin;

import com.lunarrs.glide26.Glide26;
import com.lunarrs.glide26.Glide26.State;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import net.minecraft.client.renderer.state.gui.GuiRenderState;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.lunarrs.ui.Hud;
import java.util.ArrayList;
import java.util.List;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;

/** HUD text + effects at the tail of Gui render-state extraction (26.x). */
@Mixin(Gui.class)
public abstract class GuiMixin {
    @Shadow private Minecraft minecraft;
    @Shadow private GuiRenderState guiRenderState;

    private static long glide$frames = 0;
    private static long glide$windowStart = System.nanoTime();
    private static int glide$fps = 0;
    private static Integer glide$origFov = null;
    private static Double glide$origGamma = null;

    @Inject(method = "extractRenderState", at = @At("TAIL"))
    private void glide$hud(DeltaTracker tracker, boolean renderDebug, boolean renderFpsOverlay, CallbackInfo ci) {
        Minecraft mc = minecraft;
        if (mc == null || mc.player == null) return;
        State cfg = State.CURRENT;
        if (!cfg.enabled) return;

        glide$frames++;
        long now = System.nanoTime();
        if (now - glide$windowStart >= 250_000_000L) {
            glide$fps = (int) (glide$frames * 1e9 / (now - glide$windowStart));
            glide$frames = 0;
            glide$windowStart = now;
        }

        applyFov(mc, cfg);
        applyGamma(mc, cfg);
        applySprint(mc, cfg);

        // nothing of ours behind the mod menu
        if (((GuiAccessorMixin) (Object) mc.gui).glide$currentScreen() instanceof com.lunarrs.glide26.Glide26Screen)
            return;
        var extractor = new GuiGraphicsExtractor(mc, guiRenderState,
                mc.getWindow().getGuiScaledWidth(), mc.getWindow().getGuiScaledHeight());
        LocalPlayer p = mc.player;
        List<String[]> lines = new ArrayList<>();
        if (cfg.on("fps")) lines.add(new String[] { Integer.toString(glide$fps), "FPS" });
        if (cfg.on("ping")) {
            var conn = mc.getConnection();
            var info = conn == null ? null : conn.getPlayerInfo(p.getUUID());
            lines.add(new String[] { info == null ? "--" : Integer.toString(info.getLatency()), "ms" });
        }
        if (cfg.on("coords")) {
            var pos = p.position();
            lines.add(new String[] { (int) Math.floor(pos.x) + " " + (int) Math.floor(pos.y) + " "
                    + (int) Math.floor(pos.z), "XYZ" });
        }
        if (cfg.on("clock"))
            lines.add(new String[] { LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm")), "" });
        if (cfg.on("cps") && !cfg.on("keystrokes"))
            lines.add(new String[] { Glide26.cps(true) + " | " + Glide26.cps(false), "CPS" });
        float gs = (float) mc.getWindow().getGuiScale(), k = gs * 0.5f;
        var canvas = com.lunarrs.glide26.Canvas26.begin(extractor);
        int y = Hud.stack(canvas, Math.round(4 * gs), Math.round(4 * gs), k, lines);
        if (cfg.on("keystrokes")) {
            var o = mc.options;
            boolean[] down = { o.keyUp.isDown(), o.keyLeft.isDown(), o.keyDown.isDown(), o.keyRight.isDown(),
                    o.keyJump.isDown(), o.keyAttack.isDown(), o.keyUse.isDown() };
            Hud.keystrokes(canvas, Math.round(4 * gs), y, k, down, Glide26.cps(true), Glide26.cps(false), true);
        }
        canvas.end();
        if (cfg.on("damageTint")) drawTint(extractor, mc, cfg);
    }

    private void drawTint(GuiGraphicsExtractor g, Minecraft mc, State cfg) {
        float hp = mc.player.getHealth();
        float threshold = (float) cfg.setting("damageTint", "threshold", 6);
        double intensity = cfg.setting("damageTint", "intensity", 0.6);
        float a = hp >= threshold ? 0f : (1f - hp / threshold) * (float) intensity;
        if (a <= 0.01f) return;
        int w = mc.getWindow().getGuiScaledWidth(), h = mc.getWindow().getGuiScaledHeight();
        int alpha = (int) (a * 110);
        int col = (alpha << 24) | 0xC81E14;
        int band = 22;
        g.fill(0, 0, w, band, col);
        g.fill(0, h - band, w, h, col);
        g.fill(0, 0, band, h, col);
        g.fill(w - band, 0, w, h, col);
    }

    private void applyFov(Minecraft mc, State cfg) {
        // SDL scancode C = 6 (26.x dropped the dedicated zoom key mapping)
        boolean zoomHeld = cfg.on("zoom") && com.mojang.blaze3d.platform.InputConstants.isKeyDown(6);
        boolean changer = cfg.on("fovChanger");
        var opt = mc.options.fov();
        if (!zoomHeld && !changer) { glide$origFov = opt.get(); return; }
        if (glide$origFov == null) glide$origFov = opt.get();
        int target = zoomHeld
                ? (int) cfg.setting("zoom", "zoomFov", 25)
                : (int) cfg.setting("fovChanger", "fov", 90);
        if (opt.get() != target) opt.set(target);
    }

    private void applyGamma(Minecraft mc, State cfg) {
        var opt = mc.options.gamma();
        if (!cfg.on("fullbright")) { glide$origGamma = opt.get(); return; }
        if (glide$origGamma == null) glide$origGamma = opt.get();
        if (opt.get() < 10.0) opt.set(15.0);
    }

    private void applySprint(Minecraft mc, State cfg) {
        if (!cfg.on("toggleSprint")) return;
        var p = mc.player;
        if (mc.options.keyUp.isDown() && !mc.options.keyShift.isDown()
                && p.getFoodData().getFoodLevel() > 6)
            p.setSprinting(true);
    }
}
