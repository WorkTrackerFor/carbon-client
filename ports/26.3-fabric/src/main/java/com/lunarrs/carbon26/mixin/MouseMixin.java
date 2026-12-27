package com.lunarrs.carbon26.mixin;

import com.lunarrs.carbon.Clicks;
import com.lunarrs.carbon.Config;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.input.MouseButtonInfo;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** CPS source and zoom scrolling on 26.x (raw mouse events, in-game only). */
@Mixin(MouseHandler.class)
public class MouseMixin {
    @Inject(method = "onButton", at = @At("HEAD"))
    private void carbon$click(long window, MouseButtonInfo info, int action, CallbackInfo ci) {
        if (action != 1) return;
        var mc = Minecraft.getInstance();
        if (((GuiAccessorMixin) (Object) mc.gui).carbon$currentScreen() != null) return;
        int b = info.button();
        if (b == 0) Clicks.LEFT.record(System.nanoTime());
        else if (b == 1) Clicks.RIGHT.record(System.nanoTime());
    }

    /** Wheel while holding C (SDL scancode 6) changes the zoom FOV instead of the hotbar slot. */
    @Inject(method = "onScroll", at = @At("HEAD"), cancellable = true, require = 0)
    private void carbon$scroll(long window, double xOffset, double yOffset, CallbackInfo ci) {
        if (yOffset == 0) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.gui == null || mc.player == null) return;
        if (((GuiAccessorMixin) (Object) mc.gui).carbon$currentScreen() != null) return;
        Config cfg = Config.CURRENT;
        if (!cfg.enabled() || !cfg.on("zoom") || !InputConstants.isKeyDown(6)) return;
        double fov = cfg.setting("zoom", "zoomFov", 25) - Math.signum(yOffset) * 2;
        fov = Math.max(10, Math.min(60, fov));
        cfg.set("zoom", "zoomFov", fov);
        cfg.save();
        ci.cancel();
    }
}
