package com.lunarrs.glide.mixin;
import com.lunarrs.glide.Glide;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.Mouse;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
/** CPS source: raw GLFW button events, press only, in-game only. O(1) ring buffer. */
@Mixin(Mouse.class)
public class MouseMixin {
    @Inject(method = "onMouseButton", at = @At("HEAD"))
    private void glide$click(long window, int button, int action, int mods, CallbackInfo ci) {
        if (action != 1 || MinecraftClient.getInstance().currentScreen != null) return;
        if (button == 0) Glide.recordClick(true);
        else if (button == 1) Glide.recordClick(false);
    }
}
