package com.lunarrs.carbon26.mixin;

import com.lunarrs.carbon.Combat;
import com.lunarrs.carbon.Config;
import com.lunarrs.carbon.Hud;
import com.lunarrs.carbon.Theme;
import com.lunarrs.carbon26.Painter26;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.OptionInstance;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.state.gui.GuiRenderState;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.EntityHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Locale;

/** HUD and player effects at the tail of Gui render-state extraction. */
@Mixin(Gui.class)
public abstract class GuiMixin {
    @Shadow private Minecraft minecraft;
    @Shadow private GuiRenderState guiRenderState;
    @Shadow private Screen screen;

    @Unique private final Hud carbon$hud = new Hud();
    @Unique private final boolean[] carbon$keys = new boolean[7];
    /** The player's own values while an override is active, otherwise null. */
    @Unique private Integer carbon$fov;
    @Unique private Double carbon$gamma;

    @Inject(method = "extractRenderState", at = @At("TAIL"))
    private void carbon$frame(DeltaTracker tracker, boolean renderDebug, boolean renderFpsOverlay, CallbackInfo ci) {
        Minecraft mc = minecraft;
        if (mc == null || mc.player == null) return;
        Config cfg = Config.CURRENT;
        LocalPlayer p = mc.player;

        carbon$fov(mc, cfg);
        carbon$gamma(mc, cfg);
        if (!cfg.enabled()) return;
        if (cfg.on("toggleSprint") && mc.options.keyUp.isDown() && !mc.options.keyShift.isDown()
                && p.getFoodData().getFoodLevel() > 6)
            p.setSprinting(true);

        var o = mc.options;
        carbon$keys[0] = o.keyUp.isDown();
        carbon$keys[1] = o.keyLeft.isDown();
        carbon$keys[2] = o.keyDown.isDown();
        carbon$keys[3] = o.keyRight.isDown();
        carbon$keys[4] = o.keyJump.isDown();
        carbon$keys[5] = o.keyAttack.isDown();
        carbon$keys[6] = o.keyUse.isDown();

        int w = mc.getWindow().getGuiScaledWidth(), h = mc.getWindow().getGuiScaledHeight();
        var g = new GuiGraphicsExtractor(mc, guiRenderState, w, h);
        Painter26 painter = new Painter26(g, mc.font);
        carbon$hud.draw(painter, w, h, System.nanoTime(), stats -> {
            var connection = mc.getConnection();
            var info = connection == null ? null : connection.getPlayerInfo(p.getUUID());
            stats.ping = info == null ? -1 : info.getLatency();
            var pos = p.position();
            stats.x = pos.x;
            stats.y = pos.y;
            stats.z = pos.z;
            stats.yaw = p.getYRot();
            stats.health = p.getHealth();
            var server = mc.getCurrentServer();
            stats.server = server == null ? null : server.ip;
            stats.combo = Combat.combo(System.nanoTime());
            ItemStack held = p.getMainHandItem();
            stats.heldItem = held.isEmpty() ? null : held.getHoverName().getString();
            stats.heldCount = held.getCount();
            stats.reach = Double.NaN;
            if (mc.hitResult instanceof EntityHitResult hit && hit.getEntity() != null)
                stats.reach = p.getEyePosition().distanceTo(hit.getEntity().getBoundingBox().getCenter());
        }, carbon$keys);

        if (cfg.on("crosshair") && screen == null) carbon$hud.crosshair(painter, w, h, cfg);
        carbon$status(painter, p, w, cfg);
    }

    /** Text rows for Armor status and Potion status on the right edge. */
    @Unique
    private void carbon$status(Painter26 painter, LocalPlayer p, int w, Config cfg) {
        int y = 4;
        int bg = Hud.fade(Theme.HUD_BG, cfg.setting("hud", "background", 1));
        if (cfg.on("armorStatus")) {
            EquipmentSlot[] slots = { EquipmentSlot.HEAD, EquipmentSlot.CHEST,
                    EquipmentSlot.LEGS, EquipmentSlot.FEET };
            for (EquipmentSlot slot : slots) {
                ItemStack st = p.getItemBySlot(slot);
                if (st.isEmpty()) continue;
                String label = st.getHoverName().getString();
                if (st.isDamageableItem())
                    label += " " + (st.getMaxDamage() - st.getDamageValue()) + "/" + st.getMaxDamage();
                carbon$rightRow(painter, label, w, y, bg);
                y += 13;
            }
        }
        if (cfg.on("potionStatus")) {
            for (MobEffectInstance fx : p.getActiveEffects()) {
                String name = fx.getEffect().value().getDisplayName().getString();
                if (fx.getAmplifier() > 0) name += " " + (fx.getAmplifier() + 1);
                String time;
                if (fx.isInfiniteDuration()) time = "--";
                else {
                    int sec = fx.getDuration() / 20;
                    time = sec / 60 + ":" + String.format(Locale.ROOT, "%02d", sec % 60);
                }
                carbon$rightRow(painter, name + "  " + time, w, y, bg);
                y += 13;
            }
        }
    }

    @Unique
    private void carbon$rightRow(Painter26 painter, String label, int w, int y, int bg) {
        int tw = painter.width(label);
        painter.fill(w - 6 - tw, y, w - 2, y + 12, bg);
        painter.text(label, w - 4 - tw, y + 2, Theme.TEXT);
    }

    @Unique
    private void carbon$fov(Minecraft mc, Config cfg) {
        // SDL scancode C = 6. Not while a screen is open (typing in chat).
        boolean zoom = cfg.enabled() && cfg.on("zoom") && screen == null && InputConstants.isKeyDown(6);
        boolean changer = cfg.enabled() && cfg.on("fovChanger");
        OptionInstance<Integer> option = mc.options.fov();
        if (zoom || changer) {
            if (carbon$fov == null) carbon$fov = option.get();
            int target = zoom ? (int) cfg.setting("zoom", "zoomFov", 30)
                    : (int) cfg.setting("fovChanger", "fov", 90);
            target = Math.max(30, Math.min(110, target)); // vanilla's allowed range
            if (option.get() != target) option.set(target);
        } else if (carbon$fov != null) {
            option.set(carbon$fov);
            carbon$fov = null;
        }
    }

    @Unique
    @SuppressWarnings("unchecked")
    private void carbon$gamma(Minecraft mc, Config cfg) {
        OptionInstance<Double> option = mc.options.gamma();
        // set() rejects values above 1, so write the field directly
        var raw = (OptionInstanceAccessorMixin<Double>) (Object) option;
        if (cfg.enabled() && cfg.on("fullbright")) {
            if (carbon$gamma == null) carbon$gamma = Math.min(1.0, option.get());
            if (option.get() < 15.0) raw.carbon$setValue(15.0);
        } else if (carbon$gamma != null) {
            raw.carbon$setValue(carbon$gamma);
            carbon$gamma = null;
        }
    }
}
