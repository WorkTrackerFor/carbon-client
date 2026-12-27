package com.lunarrs.carbon189;

import com.lunarrs.carbon.Clicks;
import com.lunarrs.carbon.Combat;
import com.lunarrs.carbon.Config;
import com.lunarrs.carbon.Hud;
import com.lunarrs.carbon.Theme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGameOver;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.resources.I18n;
import net.minecraft.client.settings.GameSettings;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.item.ItemStack;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;
import net.minecraft.util.MovingObjectPosition;
import net.minecraftforge.client.event.MouseEvent;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.client.event.RenderWorldLastEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.player.AttackEntityEvent;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.event.FMLInitializationEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import org.lwjgl.input.Keyboard;

/** Carbon for Minecraft 1.8.9 (Forge, Java 8). */
@Mod(modid = "carbon", name = "Carbon", version = "2.1.0", clientSideOnly = true)
public class Carbon189 {
    private final CarbonLitePass carbonLite = new CarbonLitePass();
    private final Hud hud = new Hud();
    private final Painter189 painter = new Painter189();
    private final boolean[] keys = new boolean[7];
    private boolean prevMenu, zooming;
    /** The player's own values while an override is active, otherwise null. */
    private Float savedFov, savedGamma;

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        Config.load(Loader.instance().getConfigDir());
        MinecraftForge.EVENT_BUS.register(this);
        FMLCommonHandler.instance().bus().register(this);
        Config cfg = Config.CURRENT;
        if (cfg.enabled() && cfg.on("fpsUnlock")) {
            // direct field access so ForgeGradle remaps the names at build time
            GameSettings gs = Minecraft.getMinecraft().gameSettings;
            gs.limitFramerate = 260;
            gs.enableVsync = false;
        }
    }

    /** Landing a hit on a living target feeds the Combo HUD module. */
    @SubscribeEvent
    public void onAttack(AttackEntityEvent e) {
        if (e.entityPlayer == Minecraft.getMinecraft().thePlayer && e.target instanceof EntityLivingBase)
            Combat.recordHit();
    }

    @SubscribeEvent
    public void onMouse(MouseEvent e) {
        if (e.buttonstate && e.button == 0) Clicks.LEFT.record(System.nanoTime());
        if (e.buttonstate && e.button == 1) Clicks.RIGHT.record(System.nanoTime());
        if (zooming && e.dwheel != 0) {
            Config cfg = Config.CURRENT;
            double fov = cfg.setting("zoom", "zoomFov", 30) - Math.signum(e.dwheel) * 2;
            cfg.set("zoom", "zoomFov", Math.max(5, Math.min(60, fov)));
            e.setCanceled(true); // keep the hotbar still while zooming
        }
    }

    @SubscribeEvent
    public void onTick(TickEvent.ClientTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.thePlayer == null) return;
        Config cfg = Config.CURRENT;

        boolean menu = cfg.enabled() && Keyboard.isKeyDown(toLwjglKey(cfg.menuKey()));
        if (menu && !prevMenu && mc.currentScreen == null) mc.displayGuiScreen(new CarbonGui189());
        prevMenu = menu;

        if (!cfg.enabled()) return;
        if (cfg.on("toggleSprint") && mc.gameSettings.keyBindForward.isKeyDown()
                && !mc.gameSettings.keyBindSneak.isKeyDown()
                && mc.thePlayer.getFoodStats().getFoodLevel() > 6)
            mc.thePlayer.setSprinting(true);
        if (cfg.on("autoRespawn") && mc.currentScreen instanceof GuiGameOver
                && !mc.theWorld.getWorldInfo().isHardcoreModeEnabled()) {
            mc.thePlayer.respawnPlayer();
            mc.displayGuiScreen(null);
        }
    }

    /** Zoom and fullbright, applied per frame and undone when released. */
    @SubscribeEvent
    public void onRenderTick(TickEvent.RenderTickEvent e) {
        if (e.phase != TickEvent.Phase.START) return;
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.thePlayer == null) return;
        Config cfg = Config.CURRENT;
        GameSettings gs = mc.gameSettings;

        boolean zoom = cfg.enabled() && cfg.on("zoom") && mc.currentScreen == null
                && Keyboard.isKeyDown(Keyboard.KEY_C);
        if (zooming && !zoom) cfg.save(); // once per zoom, not per scroll notch
        zooming = zoom;
        if (zoom || (cfg.enabled() && cfg.on("fovChanger"))) {
            if (savedFov == null) savedFov = gs.fovSetting;
            gs.fovSetting = zoom ? (float) cfg.setting("zoom", "zoomFov", 30)
                    : (float) cfg.setting("fovChanger", "fov", 90);
        } else if (savedFov != null) {
            gs.fovSetting = savedFov;
            savedFov = null;
        }

        if (cfg.enabled() && cfg.on("fullbright")) {
            if (savedGamma == null) savedGamma = Math.min(1f, gs.gammaSetting);
            gs.gammaSetting = 15f;
        } else if (savedGamma != null) {
            gs.gammaSetting = savedGamma;
            savedGamma = null;
        }
    }

    @SubscribeEvent
    public void onRenderWorldLast(RenderWorldLastEvent e) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.theWorld != null) carbonLite.renderWorldLast(mc, e.partialTicks);
    }

    @SubscribeEvent
    public void onOverlayPre(RenderGameOverlayEvent.Pre e) {
        Config cfg = Config.CURRENT;
        if (!cfg.enabled()) return;
        if (cfg.on("crosshair") && e.type == RenderGameOverlayEvent.ElementType.CROSSHAIRS)
            e.setCanceled(true);
    }

    /** ALL fires once per frame; other element types would redraw the HUD. */
    @SubscribeEvent
    public void onOverlay(RenderGameOverlayEvent.Post e) {
        if (e.type != RenderGameOverlayEvent.ElementType.ALL) return;
        final Minecraft mc = Minecraft.getMinecraft();
        Config cfg = Config.CURRENT;
        if (mc.thePlayer == null || !cfg.enabled() || mc.gameSettings.showDebugInfo) return;
        ScaledResolution sr = e.resolution;
        int w = sr.getScaledWidth(), h = sr.getScaledHeight();

        GameSettings gs = mc.gameSettings;
        keys[0] = gs.keyBindForward.isKeyDown();
        keys[1] = gs.keyBindLeft.isKeyDown();
        keys[2] = gs.keyBindBack.isKeyDown();
        keys[3] = gs.keyBindRight.isKeyDown();
        keys[4] = gs.keyBindJump.isKeyDown();
        keys[5] = gs.keyBindAttack.isKeyDown();
        keys[6] = gs.keyBindUseItem.isKeyDown();

        hud.draw(painter, w, h, System.nanoTime(), new Hud.Source() {
            @Override
            public void read(Hud.Stats stats) {
                stats.ping = mc.getNetHandler() == null
                        || mc.getNetHandler().getPlayerInfo(mc.thePlayer.getUniqueID()) == null ? -1
                        : mc.getNetHandler().getPlayerInfo(mc.thePlayer.getUniqueID()).getResponseTime();
                stats.x = mc.thePlayer.posX;
                stats.y = mc.thePlayer.posY;
                stats.z = mc.thePlayer.posZ;
                stats.yaw = mc.thePlayer.rotationYaw;
                stats.health = mc.thePlayer.getHealth();
                stats.server = mc.getCurrentServerData() == null ? null : mc.getCurrentServerData().serverIP;
                stats.combo = Combat.combo(System.nanoTime());
                ItemStack held = mc.thePlayer.getHeldItem();
                stats.heldItem = held == null ? null : held.getDisplayName();
                stats.heldCount = held == null ? 0 : held.stackSize;
                stats.reach = Double.NaN;
                if (mc.objectMouseOver != null
                        && mc.objectMouseOver.typeOfHit == MovingObjectPosition.MovingObjectType.ENTITY
                        && mc.objectMouseOver.entityHit != null)
                    stats.reach = mc.thePlayer.getPositionEyes(1f).distanceTo(mc.objectMouseOver.hitVec);
            }
        }, keys);

        if (cfg.on("crosshair")) hud.crosshair(painter, w, h, cfg);
        int y = 4;
        if (cfg.on("armorStatus")) y = armor(mc, w, y);
        if (cfg.on("potionStatus")) potions(mc, w, y);
        GlStateManager.color(1f, 1f, 1f, 1f);
    }

    private int armor(Minecraft mc, int width, int y) {
        for (int i = 3; i >= 0; i--) { // helmet first
            ItemStack stack = mc.thePlayer.inventory.armorInventory[i];
            if (stack == null) continue;
            RenderHelper.enableGUIStandardItemLighting();
            mc.getRenderItem().renderItemAndEffectIntoGUI(stack, width - 20, y);
            RenderHelper.disableStandardItemLighting();
            if (stack.isItemStackDamageable()) {
                String left = Integer.toString(stack.getMaxDamage() - stack.getItemDamage());
                painter.text(left, width - 23 - painter.width(left), y + 4, Theme.TEXT);
            }
            y += 17;
        }
        return y;
    }

    private void potions(Minecraft mc, int width, int y) {
        for (PotionEffect effect : mc.thePlayer.getActivePotionEffects()) {
            String line = I18n.format(effect.getEffectName())
                    + (effect.getAmplifier() > 0 ? " " + (effect.getAmplifier() + 1) : "")
                    + "  " + Potion.getDurationString(effect);
            painter.text(line, width - 4 - painter.width(line), y + 2, Theme.TEXT);
            y += 11;
        }
    }

    /** The config stores GLFW codes; LWJGL 2 numbers keys differently. */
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
