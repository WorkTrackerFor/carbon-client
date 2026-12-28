package com.lunarrs.glide189;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.settings.GameSettings;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.client.event.RenderWorldLastEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.event.FMLInitializationEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;

import com.lunarrs.ui.Hud;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;

/**
 * GLIDE core for 1.8.9 (Forge). Same glide.json as the modern ports.
 * 1.8.9 has native 1.7/1.8 feel already, so oldAnimations is a no-op here;
 * the valuable toggles are HUD modules, CPS/keystrokes, FOV/zoom,
 * fullbright, vignette/crosshair/damage tint and toggle sprint.
 */
@Mod(modid = "glide", name = "GLIDE 1.8.9", version = "1.5.0", clientSideOnly = true)
public class Glide189 {
    private static final long[] leftClicks = new long[4096];
    private static final long[] rightClicks = new long[4096];
    private static int leftHead, rightHead;
    private static boolean prevLmb, prevRmb, prevMenu;
    private static long frames, windowStart = System.nanoTime();
    private static int fps;
    private static Float origFov, origGamma;
    private static boolean fpsUnlockDone;
    private final CarbonLitePass carbonLite = new CarbonLitePass();

    /** fpsUnlock: raise the 1.8.9 frame cap and kill vsync once, via reflection
     *  (field names differ across MCP mappings; scan whatever exists). */
    private static void applyFpsUnlock(GameSettings gs) {
        if (fpsUnlockDone) return;
        fpsUnlockDone = true;
        for (String name : new String[] { "fpsLimit", "limitFramerate", "maxFps" }) {
            try {
                java.lang.reflect.Field f = GameSettings.class.getDeclaredField(name);
                if (f.getType() == int.class) f.setInt(gs, 512);
            } catch (Throwable ignored) {}
        }
        try {
            java.lang.reflect.Field f = GameSettings.class.getDeclaredField("enableVsync");
            if (f.getType() == boolean.class) f.setBoolean(gs, false);
        } catch (Throwable ignored) {}
    }

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        State189.load(Loader.instance().getConfigDir());
        MinecraftForge.EVENT_BUS.register(this);
        FMLCommonHandler.instance().bus().register(this);
    }

    public static void recordClick(boolean left) {
        long now = System.nanoTime();
        if (left) { leftClicks[leftHead & 4095] = now; leftHead++; }
        else { rightClicks[rightHead & 4095] = now; rightHead++; }
    }

    public static int cps(boolean left) {
        long[] ring = left ? leftClicks : rightClicks;
        int head = left ? leftHead : rightHead;
        long cutoff = System.nanoTime() - 1_000_000_000L;
        int n = 0;
        for (int i = Math.max(0, head - 4096); i < head; i++)
            if (ring[i & 4095] >= cutoff) n++;
        return n;
    }

    @SubscribeEvent
    public void onTick(TickEvent.ClientTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getMinecraft();
        if (mc == null || mc.thePlayer == null) return;
        State189 cfg = State189.CURRENT;
        if (!cfg.enabled) return;

        // menu key (LWJGL2 codes; config stores the same numbers as GLFW for our keys)
        boolean menu = Keyboard.isKeyDown(toLwjglKey(cfg.menuKey));
        if (menu && !prevMenu && mc.currentScreen == null)
            mc.displayGuiScreen(new GlideGui189());
        prevMenu = menu;

        // CPS by edge polling (subset port; frame-rate bound)
        boolean lmb = Mouse.isButtonDown(0), rmb = Mouse.isButtonDown(1);
        if (lmb && !prevLmb && mc.currentScreen == null) recordClick(true);
        if (rmb && !prevRmb && mc.currentScreen == null) recordClick(false);
        prevLmb = lmb; prevRmb = rmb;

        GameSettings gs = mc.gameSettings;
        if (cfg.on("fpsUnlock")) applyFpsUnlock(gs);
        boolean zoomHeld = cfg.on("zoom") && Keyboard.isKeyDown(Keyboard.KEY_C);
        if (zoomHeld) {
            // Lunar-style scroll zoom while holding C
            int wheel = Mouse.getDWheel();
            if (wheel != 0) {
                double cur = cfg.setting("zoom", "zoomFov", 25);
                double next = Math.max(5, Math.min(60, cur - Math.signum(wheel) * 2));
                Map<String, Double> z = cfg.settings.get("zoom");
                if (z == null) { z = new java.util.LinkedHashMap<>(); cfg.settings.put("zoom", z); }
                z.put("zoomFov", next);
                State189.save(cfg);
            }
        }
        if (!zoomHeld && !cfg.on("fovChanger")) {
            origFov = gs.fovSetting;
        } else {
            if (origFov == null) origFov = gs.fovSetting;
            gs.fovSetting = zoomHeld
                    ? (float) cfg.setting("zoom", "zoomFov", 25)
                    : (float) cfg.setting("fovChanger", "fov", 90);
        }
        if (!cfg.on("fullbright")) origGamma = gs.gammaSetting;
        else gs.gammaSetting = 15.0f;

        if (cfg.on("toggleSprint") && gs.keyBindForward.isKeyDown()
                && !gs.keyBindSneak.isKeyDown() && mc.thePlayer.getFoodStats().getFoodLevel() > 6)
            mc.thePlayer.setSprinting(true);

        if (cfg.on("autoRespawn") && mc.currentScreen != null
                && mc.currentScreen.getClass().getSimpleName().equals("GuiGameOver")) {
            try {
                java.lang.reflect.Field bl = net.minecraft.client.gui.GuiScreen.class.getDeclaredField("buttonList");
                bl.setAccessible(true);
                java.util.List<?> buttons = (java.util.List<?>) bl.get(mc.currentScreen);
                for (Object b : buttons) {
                    net.minecraft.client.gui.GuiButton btn = (net.minecraft.client.gui.GuiButton) b;
                    if (btn.displayString != null && btn.displayString.toLowerCase().contains("respawn")) {
                        java.lang.reflect.Method ap = net.minecraft.client.gui.GuiScreen.class.getDeclaredMethod("actionPerformed", net.minecraft.client.gui.GuiButton.class);
                        ap.setAccessible(true);
                        ap.invoke(mc.currentScreen, btn);
                        break;
                    }
                }
            } catch (Throwable ignored) {}
        }
    }

    /** End of EntityRenderer.renderWorld: CarbonLite screen-space post pass. */
    @SubscribeEvent
    public void onRenderWorldLast(RenderWorldLastEvent e) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc == null || mc.theWorld == null) return;
        carbonLite.renderWorldLast(mc, e.partialTicks);
    }

    @SubscribeEvent
    public void onOverlayPre(RenderGameOverlayEvent.Pre e) {
        State189 cfg = State189.CURRENT;
        if (!cfg.enabled) return;
        // NOTE: 1.8.9 Forge has no VIGNETTE overlay element (added in 1.9+),
        // so the vignette toggle is a no-op on this port by design.
        if (e.type == RenderGameOverlayEvent.ElementType.CROSSHAIRS && cfg.on("crosshair"))
            e.setCanceled(true);
    }

    @SubscribeEvent
    public void onOverlay(RenderGameOverlayEvent.Post e) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc == null || mc.thePlayer == null) return;
        State189 cfg = State189.CURRENT;
        if (!cfg.enabled) return;

        frames++;
        long now = System.nanoTime();
        if (now - windowStart >= 250_000_000L) {
            fps = (int) (frames * 1e9 / (now - windowStart));
            frames = 0; windowStart = now;
        }
        // TEXT fires once per frame (ALL as well would draw everything twice)
        if (e.type != RenderGameOverlayEvent.ElementType.TEXT || mc.currentScreen instanceof GlideGui189)
            return;

        ScaledResolution sr = e.resolution;
        List<String[]> lines = new ArrayList<String[]>();
        if (cfg.on("fps")) lines.add(new String[] { Integer.toString(fps), "FPS" });
        if (cfg.on("ping")) {
            Integer ping = null;
            if (mc.getNetHandler() != null && mc.getNetHandler().getPlayerInfo(mc.thePlayer.getUniqueID()) != null)
                ping = mc.getNetHandler().getPlayerInfo(mc.thePlayer.getUniqueID()).getResponseTime();
            lines.add(new String[] { ping == null ? "--" : String.valueOf(ping), "ms" });
        }
        if (cfg.on("coords"))
            lines.add(new String[] { mc.thePlayer.getPosition().getX() + " " + mc.thePlayer.getPosition().getY()
                    + " " + mc.thePlayer.getPosition().getZ(), "XYZ" });
        if (cfg.on("clock"))
            lines.add(new String[] { LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm")), "" });
        if (cfg.on("cps") && !cfg.on("keystrokes"))
            lines.add(new String[] { cps(true) + " | " + cps(false), "CPS" });
        float gs = sr.getScaleFactor(), k = gs * 0.5f;
        Canvas189 canvas = Canvas189.begin();
        int y = Hud.stack(canvas, Math.round(4 * gs), Math.round(4 * gs), k, lines);
        if (cfg.on("keystrokes")) {
            GameSettings o = mc.gameSettings;
            boolean[] down = { o.keyBindForward.isKeyDown(), o.keyBindLeft.isKeyDown(), o.keyBindBack.isKeyDown(),
                    o.keyBindRight.isKeyDown(), o.keyBindJump.isKeyDown(),
                    Mouse.isButtonDown(0), Mouse.isButtonDown(1) };
            Hud.keystrokes(canvas, Math.round(4 * gs), y, k, down, cps(true), cps(false), true);
        }
        canvas.end();
        if (cfg.on("damageTint")) drawTint(mc, sr, cfg);
        if (cfg.on("crosshair")) drawCrosshair(mc, sr);
        if (cfg.on("armorStatus")) drawArmor(mc, sr);
        if (cfg.on("potionStatus")) drawPotions(mc);
    }

    /** Armor durability bars, top-right (Lunar/Feather staple). 1.8.9 reads
     *  durability straight off the worn ItemStacks (no EnumLivingArmor here). */
    private void drawArmor(Minecraft mc, ScaledResolution sr) {
        int w = sr.getScaledWidth();
        int x = w - 46;
        int y = 4;
        for (int i = 0; i < 4; i++) {
            net.minecraft.item.ItemStack is = mc.thePlayer.inventory.armorInventory[i];
            if (is == null || !is.isItemStackDamageable()) continue;
            int max = is.getMaxDamage();
            int dmg = is.getItemDamage();
            if (max <= 0) continue;
            double ratio = 1.0 - (double) dmg / max;
            int barW = (int) Math.round(40 * Math.max(0, Math.min(1, ratio)));
            int r = (int) (255 * (1 - ratio));
            int g = (int) (255 * ratio);
            int col = 0xFF000000 | (r << 8) | g;
            Gui.drawRect(x, y, x + 40, y + 3, 0x90000000);
            Gui.drawRect(x, y, x + barW, y + 3, col);
            y += 5;
        }
    }

    /** Active potion effect icons, top-right under the armor bars. */
    private void drawPotions(Minecraft mc) {
        if (mc.thePlayer.getActivePotionEffects().isEmpty()) return;
        mc.getTextureManager().bindTexture(new net.minecraft.util.ResourceLocation("textures/gui/potions.png"));
        int x = new ScaledResolution(mc).getScaledWidth() - 22;
        int y = 26;
        for (net.minecraft.potion.PotionEffect pe : mc.thePlayer.getActivePotionEffects()) {
            int id = pe.getPotionID();
            if (id < 0 || id > 31) continue;
            // 1.8.9 drawTexturedModalRect lives on Gui/GuiIngame (always present in HUD)
            mc.ingameGUI.drawTexturedModalRect(x, y, (id % 14) * 18, (id / 14) * 18, 18, 18);
            y += 20;
        }
    }

    private void drawTint(Minecraft mc, ScaledResolution sr, State189 cfg) {
        float hp = mc.thePlayer.getHealth();
        float threshold = (float) cfg.setting("damageTint", "threshold", 6);
        double intensity = cfg.setting("damageTint", "intensity", 0.6);
        float a = hp >= threshold ? 0f : (1f - hp / threshold) * (float) intensity;
        if (a <= 0.01f) return;
        int w = sr.getScaledWidth(), h = sr.getScaledHeight();
        int alpha = (int) (a * 110);
        int col = (alpha << 24) | 0xC81E14;
        int band = 22;
        Gui.drawRect(0, 0, w, band, col);
        Gui.drawRect(0, h - band, w, h, col);
        Gui.drawRect(0, 0, band, h, col);
        Gui.drawRect(w - band, 0, w, h, col);
    }

    private void drawCrosshair(Minecraft mc, ScaledResolution sr) {
        int cx = sr.getScaledWidth() / 2, cy = sr.getScaledHeight() / 2;
        int gap = 3, size = 5;
        int col = 0xFFE8ECF2;
        Gui.drawRect(cx - gap - size, cy, cx - gap, cy + 1, col);
        Gui.drawRect(cx + gap, cy, cx + gap + size, cy + 1, col);
        Gui.drawRect(cx, cy - gap - size, cx + 1, cy - gap, col);
        Gui.drawRect(cx, cy + gap, cx + 1, cy + gap + size, col);
    }

    /** The config stores GLFW codes; 1.8.9 (LWJGL 2) numbers keys differently. */
    private static int toLwjglKey(int glfw) {
        switch (glfw) {
            case 345: return Keyboard.KEY_RCONTROL;
            case 260: case 347: return Keyboard.KEY_INSERT;
            case 96: return Keyboard.KEY_GRAVE;
            case 298: case 290: return Keyboard.KEY_F9;
            case 320: return Keyboard.KEY_NUMPAD0;
            default: return Keyboard.KEY_RSHIFT;
        }
    }
}
