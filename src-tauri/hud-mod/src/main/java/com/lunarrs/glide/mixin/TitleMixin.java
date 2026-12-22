package com.lunarrs.glide.mixin;

import com.lunarrs.glide.Glide;
import com.lunarrs.glide.gui.CarbonMenuScreen;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.TitleScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Swap the vanilla title screen for the Carbon menu on first show. */
@Mixin(TitleScreen.class)
public class TitleMixin {
    @Inject(method = "init", at = @At("HEAD"), cancellable = true)
    private void glide$title(CallbackInfo ci) {
        if (!Glide.State.CURRENT.enabled) return;
        ci.cancel();
        MinecraftClient.getInstance().setScreen(new CarbonMenuScreen());
    }
}
