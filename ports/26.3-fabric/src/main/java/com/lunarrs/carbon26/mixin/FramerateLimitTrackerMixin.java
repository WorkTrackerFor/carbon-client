package com.lunarrs.carbon26.mixin;

import com.lunarrs.carbon.Config;
import com.mojang.blaze3d.platform.FramerateLimitTracker;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Performance: tunable FPS cap (fpsUnlock) and background FPS cap (unfocused) on the vanilla limiter. */
@Mixin(FramerateLimitTracker.class)
public class FramerateLimitTrackerMixin {
    @Inject(method = "getFramerateLimit", at = @At("RETURN"), cancellable = true, require = 0)
    private void carbon$limit(CallbackInfoReturnable<Integer> cir) {
        Config cfg = Config.CURRENT;
        if (!cfg.enabled()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.getWindow() == null) return;
        boolean focused = mc.getWindow().isFocused();
        if (focused && cfg.on("fpsUnlock")) {
            // Uncapped loops (100k+) starve the render thread on NVIDIA systems,
            // where the driver workaround makes GL submission synchronous. The
            // cap is tunable and defaults to 260 (vanilla's own cutoff), which
            // keeps frame pacing stable without removing the option to go higher.
            int cap = (int) Math.round(cfg.setting("fpsUnlock", "limit", 260));
            cir.setReturnValue(Math.max(30, Math.min(1000, cap)));
        } else if (!focused && cfg.on("fpsLimitUnfocused")) {
            int cap = Math.max(5, Math.min(60, (int) cfg.setting("fpsLimitUnfocused", "fps", 30)));
            cir.setReturnValue(Math.min(cir.getReturnValueI(), cap));
        }
    }
}
