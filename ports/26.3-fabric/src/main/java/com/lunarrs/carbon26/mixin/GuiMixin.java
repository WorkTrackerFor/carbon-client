package com.lunarrs.carbon26.mixin;

import com.lunarrs.carbon.Config;
import com.lunarrs.carbon.Hud;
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
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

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
        carbon$hud.draw(new Painter26(g, mc.font), w, h, System.nanoTime(), stats -> {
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
        }, carbon$keys);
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
