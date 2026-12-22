package com.lunarrs.glide.hud;

import com.lunarrs.glide.Glide;
import com.lunarrs.glide.Glide.State;
import com.lunarrs.glide.gui.CarbonTheme;
import com.lunarrs.glide.gui.GlideScreen;
import com.lunarrs.glide.gui.HudEditorScreen;
import com.lunarrs.glide.mixin.SimpleOptionAccessor;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.client.util.InputUtil;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.util.hit.EntityHitResult;
import org.lwjgl.glfw.GLFW;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/**
 * HUD renderer. Text is rebuilt a few times a second and cached, so a frame
 * only positions and draws. Every widget is drawn under its own translate +
 * scale, which keeps boxes, hit-testing and scaling in agreement.
 */
public final class GlideHud {
    private GlideHud() {}

    private static final int PAD = 3;
    private static final int PANEL = 0xA60E1117;
    private static final int MAX_LINES = 8;
    private static final long TEXT_INTERVAL = 100_000_000L;
    private static final DateTimeFormatter CLOCK = DateTimeFormatter.ofPattern("HH:mm");
    private static final String[] DIRS = { "S", "SW", "W", "NW", "N", "NE", "E", "SE" };

    private static long frames = 0;
    private static long windowStart = System.nanoTime();
    private static int lastFps = 0;
    private static long textAt = 0;
    private static boolean textForEditor = false;

    private static boolean prevMenuKey = false;
    private static Integer origFov = null;
    private static Double origGamma = null;

    /** One HUD widget: cached content plus its box on screen. */
    public static final class Element {
        public final String id;
        public final String name;
        /** box on screen, in scaled-GUI pixels */
        public int x, y, w, h;
        public boolean visible;
        int cw, ch, lines;
        final String[] value = new String[MAX_LINES];
        final String[] label = new String[MAX_LINES];
        final int[] valueWidth = new int[MAX_LINES];
        final int[] color = new int[MAX_LINES];
        final ItemStack[] icon = new ItemStack[MAX_LINES];

        Element(String id, String name) { this.id = id; this.name = name; }

        void add(TextRenderer font, String v, String l, int c, ItemStack item) {
            if (lines == MAX_LINES) return;
            value[lines] = v;
            label[lines] = l;
            color[lines] = c;
            icon[lines] = item;
            valueWidth[lines] = font.getWidth(v);
            int width = valueWidth[lines] + (l.isEmpty() ? 0 : font.getWidth(l))
                    + (item == null ? 0 : 19);
            cw = Math.max(cw, width);
            ch += item != null ? 17 : (lines == 0 ? 8 : 10);
            lines++;
        }
    }

    private static final List<Element> ELEMENTS = new ArrayList<>();
    static {
        for (String[] def : Glide.MODULES)
            if (def[2].equals("HUD")) ELEMENTS.add(new Element(def[0], def[1]));
    }

    public static void render(DrawContext ctx, MinecraftClient mc) {
        frames++;
        State cfg = State.CURRENT;

        long now = System.nanoTime();
        if (now - windowStart >= cfg.refreshMs * 1_000_000L) {
            lastFps = (int) (frames * 1_000_000_000L / (now - windowStart));
            frames = 0;
            windowStart = now;
        }

        long handle = mc.getWindow().getHandle();
        boolean menuKey = InputUtil.isKeyPressed(handle, cfg.menuKey);
        if (menuKey && !prevMenuKey && mc.currentScreen == null)
            mc.setScreen(new GlideScreen());
        prevMenuKey = menuKey;

        if (!cfg.enabled || mc.player == null) return;

        applyFov(mc, cfg);
        applyGamma(mc, cfg);
        applyToggleSprint(mc, cfg);

        if (cfg.on("damageTint")) drawDamageTint(ctx, mc, cfg);
        if (cfg.on("crosshair")) drawCrosshair(ctx, mc, cfg);
        // the editor draws the widgets itself; F1 hides them
        if (mc.options.hudHidden || mc.currentScreen instanceof HudEditorScreen) return;
        for (Element e : layout(mc, false)) if (e.visible) draw(ctx, mc, e);
    }

    // ---------- effects ----------

    private static void applyFov(MinecraftClient mc, State cfg) {
        var opt = mc.options.getFov();
        if (cfg.on("fovChanger")) {
            if (origFov == null) origFov = opt.getValue();
            int target = (int) cfg.setting("fovChanger", "fov", 90);
            if (opt.getValue() != target) opt.setValue(target);
        } else if (origFov != null) {
            opt.setValue(origFov);
            origFov = null;
        }
    }

    private static void applyGamma(MinecraftClient mc, State cfg) {
        var opt = mc.options.getGamma();
        // setValue() rejects anything above 1.0, so write the field directly
        if (cfg.on("fullbright")) {
            if (origGamma == null) origGamma = opt.getValue();
            if (opt.getValue() != 15.0) ((SimpleOptionAccessor) (Object) opt).glide$setValue(15.0);
        } else if (origGamma != null) {
            ((SimpleOptionAccessor) (Object) opt).glide$setValue(origGamma);
            origGamma = null;
        }
    }

    private static void applyToggleSprint(MinecraftClient mc, State cfg) {
        if (!cfg.on("toggleSprint") || mc.player == null) return;
        if (mc.options.forwardKey.isPressed() && !mc.options.sneakKey.isPressed()
                && !mc.player.isSneaking() && mc.player.getHungerManager().getFoodLevel() > 6)
            mc.player.setSprinting(true);
    }

    // ---------- overlays ----------

    private static void drawDamageTint(DrawContext ctx, MinecraftClient mc, State cfg) {
        float hp = mc.player.getHealth();
        float threshold = (float) cfg.setting("damageTint", "threshold", 6);
        double intensity = cfg.setting("damageTint", "intensity", 0.6);
        float low = hp >= threshold ? 0f : 1f - hp / threshold;
        float hurt = mc.player.hurtTime / 10f;
        float a = Math.min(1f, low * 0.8f + hurt) * (float) intensity;
        if (a <= 0.01f) return;
        int w = mc.getWindow().getScaledWidth(), h = mc.getWindow().getScaledHeight();
        int band = 26, steps = 6;
        for (int i = 0; i < steps; i++) {
            int alpha = (int) (a * 110 * (1f - (float) i / steps));
            if (alpha <= 0) break;
            int col = (alpha << 24) | 0xC81E14;
            int y0 = i * (band / steps), y1 = y0 + band / steps + 1;
            ctx.fill(0, y0, w, y1, col);
            ctx.fill(0, h - y1, w, h - y0, col);
            ctx.fill(i * (band / steps), 0, i * (band / steps) + band / steps + 1, h, col);
            ctx.fill(w - i * (band / steps) - band / steps - 1, 0, w - i * (band / steps), h, col);
        }
    }

    private static void drawCrosshair(DrawContext ctx, MinecraftClient mc, State cfg) {
        if (mc.options.hudHidden) return;
        int cx = mc.getWindow().getScaledWidth() / 2;
        int cy = mc.getWindow().getScaledHeight() / 2;
        int gap = (int) cfg.setting("crosshair", "gap", 4);
        int size = (int) cfg.setting("crosshair", "size", 8);
        int t = (int) cfg.setting("crosshair", "thickness", 1);
        int col = CarbonTheme.TEXT;
        ctx.fill(cx - gap - size, cy - t / 2, cx - gap, cy - t / 2 + t, col);
        ctx.fill(cx + gap, cy - t / 2, cx + gap + size, cy - t / 2 + t, col);
        ctx.fill(cx - t / 2, cy - gap - size, cx - t / 2 + t, cy - gap, col);
        ctx.fill(cx - t / 2, cy + gap, cx - t / 2 + t, cy + gap + size, col);
    }

    // ---------- content ----------

    private static void refresh(MinecraftClient mc, State cfg, boolean editor) {
        PlayerEntity p = mc.player;
        TextRenderer font = mc.textRenderer;
        if (System.nanoTime() - Glide.lastHitNanos > 2_500_000_000L) Glide.comboCount = 0;
        int text = CarbonTheme.TEXT;
        for (Element e : ELEMENTS) {
            e.cw = e.ch = e.lines = 0;
            if (!cfg.on(e.id)) {
                e.visible = false;
                continue;
            }
            switch (e.id) {
                case "fps" -> e.add(font, Integer.toString(lastFps), " FPS", text, null);
                case "ping" -> {
                    PlayerListEntry entry = mc.getNetworkHandler() == null ? null
                            : mc.getNetworkHandler().getPlayerListEntry(p.getUuid());
                    e.add(font, entry == null ? "--" : Integer.toString(entry.getLatency()), " ms", text, null);
                }
                case "coords" -> e.add(font,
                        p.getBlockX() + " " + p.getBlockY() + " " + p.getBlockZ(), " XYZ", text, null);
                case "clock" -> e.add(font, LocalTime.now().format(CLOCK), "", text, null);
                case "cps" -> e.add(font, Glide.cps(true) + " | " + Glide.cps(false), " CPS", text, null);
                case "keystrokes" -> {
                    e.cw = 58;
                    e.ch = cfg.setting("keystrokes", "showMouse", 1) > 0.5 ? 70 : 50;
                }
                case "combo" -> e.add(font, Integer.toString(Glide.comboCount), " combo", text, null);
                case "reach" -> {
                    String d = "--";
                    if (mc.crosshairTarget instanceof EntityHitResult hit)
                        d = String.format("%.2f", hit.getPos().distanceTo(p.getEyePos()));
                    e.add(font, d, " m", text, null);
                }
                case "speed" -> {
                    double vx = p.getVelocity().x, vz = p.getVelocity().z;
                    e.add(font, String.format("%.1f", Math.sqrt(vx * vx + vz * vz) * 20), " m/s", text, null);
                }
                case "memory" -> {
                    Runtime rt = Runtime.getRuntime();
                    e.add(font, Long.toString((rt.totalMemory() - rt.freeMemory()) / 1048576), " MB", text, null);
                }
                case "direction" -> e.add(font,
                        DIRS[(int) Math.floorMod(Math.round(p.getYaw() / 45.0), 8L)], "", text, null);
                case "playtime" -> {
                    long sec = (System.nanoTime() - Glide.SESSION_START) / 1_000_000_000L;
                    e.add(font, String.format("%d:%02d:%02d", sec / 3600, (sec / 60) % 60, sec % 60), "", text, null);
                }
                case "serverAddr" -> {
                    var srv = mc.getCurrentServerEntry();
                    e.add(font, srv == null ? "singleplayer" : srv.address, "", text, null);
                }
                case "itemCount" -> {
                    ItemStack st = p.getMainHandStack();
                    if (!st.isEmpty())
                        e.add(font, st.getName().getString(),
                                st.getCount() > 1 ? " x" + st.getCount() : "", text, null);
                }
                case "armorStatus" -> {
                    for (int i = 3; i >= 0; i--) {
                        ItemStack st = p.getInventory().getArmorStack(i);
                        if (st.isEmpty()) continue;
                        int max = st.getMaxDamage(), left = max - st.getDamage();
                        float ratio = max == 0 ? 1f : (float) left / max;
                        int col = ratio > 0.5f ? CarbonTheme.ACCENT : ratio > 0.25f ? 0xFFE8C547 : 0xFFE5534B;
                        e.add(font, max == 0 ? "" : Integer.toString(left), "", col, st);
                    }
                }
                case "potionStatus" -> {
                    for (StatusEffectInstance fx : p.getStatusEffects()) {
                        int sec = fx.getDuration() / 20;
                        String time = fx.isInfinite() ? "  --" : "  " + sec / 60 + ":" + String.format("%02d", sec % 60);
                        String name = fx.getEffectType().value().getName().getString()
                                + (fx.getAmplifier() > 0 ? " " + (fx.getAmplifier() + 1) : "");
                        e.add(font, name, time, text, null);
                    }
                }
                default -> { }
            }
            // in the editor, empty widgets still need something to drag
            if (editor && e.ch == 0) e.add(font, e.name, "", CarbonTheme.MUTED, null);
            e.visible = e.ch > 0;
        }
    }

    /** Refresh cached text if due, then place every widget for this screen. */
    public static List<Element> layout(MinecraftClient mc, boolean editor) {
        State cfg = State.CURRENT;
        if (mc.player == null) {
            for (Element e : ELEMENTS) e.visible = false;
            return ELEMENTS;
        }
        long now = System.nanoTime();
        if (now - textAt >= TEXT_INTERVAL || editor != textForEditor) {
            refresh(mc, cfg, editor);
            textAt = now;
            textForEditor = editor;
        }
        int sw = mc.getWindow().getScaledWidth();
        int sh = mc.getWindow().getScaledHeight();
        for (Element e : ELEMENTS) {
            if (!e.visible) continue;
            float scale = (float) cfg.scale(e.id);
            int pad = e.id.equals("keystrokes") ? 0 : PAD;
            e.w = Math.round((e.cw + pad * 2) * scale);
            e.h = Math.round((e.ch + pad * 2) * scale);
            double[] f = cfg.pos(e.id);
            // clamping keeps right-hand widgets on screen without a special case
            e.x = Math.max(0, Math.min((int) Math.round(f[0] * sw), sw - e.w));
            e.y = Math.max(0, Math.min((int) Math.round(f[1] * sh), sh - e.h));
        }
        return ELEMENTS;
    }

    public static void draw(DrawContext ctx, MinecraftClient mc, Element e) {
        State cfg = State.CURRENT;
        float scale = (float) cfg.scale(e.id);
        var mats = ctx.getMatrices();
        mats.push();
        mats.translate((float) e.x, (float) e.y, 0f);
        mats.scale(scale, scale, 1f);
        if (e.id.equals("keystrokes")) {
            drawKeystrokes(ctx, mc, cfg);
        } else {
            if (cfg.setting("hud", "background", 1) > 0.5) {
                CarbonTheme.roundRect(ctx, 0, 0, e.cw + PAD * 2, e.ch + PAD * 2, 3, PANEL);
                CarbonTheme.roundBorder(ctx, 0, 0, e.cw + PAD * 2, e.ch + PAD * 2, 3, CarbonTheme.HAIR);
            }
            TextRenderer font = mc.textRenderer;
            int y = PAD;
            for (int i = 0; i < e.lines; i++) {
                int x = PAD, ty = y;
                if (e.icon[i] != null) {
                    ctx.drawItem(e.icon[i], x, y);
                    x += 19;
                    ty = y + 4;
                }
                ctx.drawTextWithShadow(font, e.value[i], x, ty, e.color[i]);
                if (!e.label[i].isEmpty())
                    ctx.drawTextWithShadow(font, e.label[i], x + e.valueWidth[i], ty, CarbonTheme.MUTED);
                y += e.icon[i] != null ? 17 : 10;
            }
        }
        mats.pop();
    }

    // ---------- keystrokes ----------

    private static void drawKeystrokes(DrawContext ctx, MinecraftClient mc, State cfg) {
        var o = mc.options;
        TextRenderer font = mc.textRenderer;
        key(ctx, font, "W", 20, 0, 18, 18, o.forwardKey.isPressed());
        key(ctx, font, "A", 0, 20, 18, 18, o.leftKey.isPressed());
        key(ctx, font, "S", 20, 20, 18, 18, o.backKey.isPressed());
        key(ctx, font, "D", 40, 20, 18, 18, o.rightKey.isPressed());
        boolean jump = o.jumpKey.isPressed();
        key(ctx, font, "", 0, 40, 58, 10, jump);
        ctx.fill(17, 44, 41, 46, jump ? CarbonTheme.ACCENT_INK : CarbonTheme.MUTED);
        if (cfg.setting("keystrokes", "showMouse", 1) > 0.5) {
            long handle = mc.getWindow().getHandle();
            mouseKey(ctx, font, "LMB", Glide.cps(true), 0,
                    GLFW.glfwGetMouseButton(handle, 0) == GLFW.GLFW_PRESS);
            mouseKey(ctx, font, "RMB", Glide.cps(false), 30,
                    GLFW.glfwGetMouseButton(handle, 1) == GLFW.GLFW_PRESS);
        }
    }

    private static void key(DrawContext ctx, TextRenderer font, String label,
                            int x, int y, int w, int h, boolean down) {
        CarbonTheme.roundRect(ctx, x, y, w, h, 3, down ? 0xE63EE6C4 : PANEL);
        CarbonTheme.roundBorder(ctx, x, y, w, h, 3, down ? CarbonTheme.ACCENT_HOV : CarbonTheme.HAIR);
        if (!label.isEmpty())
            ctx.drawTextWithShadow(font, label, x + (w - font.getWidth(label) + 1) / 2,
                    y + (h - 7) / 2, CarbonTheme.TEXT);
    }

    /** 28x18 mouse button: name on top, clicks per second underneath. */
    private static void mouseKey(DrawContext ctx, TextRenderer font, String name, int cps,
                                 int x, boolean down) {
        key(ctx, font, "", x, 52, 28, 18, down);
        var mats = ctx.getMatrices();
        mats.push();
        mats.translate(x + 14f, 54f, 0f);
        mats.scale(0.75f, 0.75f, 1f);
        ctx.drawTextWithShadow(font, name, -font.getWidth(name) / 2, 0, CarbonTheme.TEXT);
        String rate = cps + " CPS";
        ctx.drawTextWithShadow(font, rate, -font.getWidth(rate) / 2, 10,
                down ? CarbonTheme.ACCENT_INK : CarbonTheme.MUTED);
        mats.pop();
    }
}
