package com.lunarrs.glide.mixin;

import com.lunarrs.glide.Glide;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.util.Window;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Lower frame cap while the game window is not focused. */
@Mixin(Window.class)
public class UnfocusedFpsMixin {
    @Inject(method = "getFramerateLimit", at = @At("RETURN"), cancellable = true, require = 0)
    private void glide$limit(CallbackInfoReturnable<Integer> cir) {
        var cfg = Glide.State.CURRENT;
        if (!cfg.enabled || !cfg.on("fpsLimitUnfocused")) return;
        if (!MinecraftClient.getInstance().isWindowFocused())
            cir.setReturnValue(Math.min(cir.getReturnValueI(),
                    (int) cfg.setting("fpsLimitUnfocused", "fps", 30)));
    }
}
