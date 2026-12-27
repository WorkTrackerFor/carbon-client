package com.lunarrs.carbon26.mixin;

import com.lunarrs.carbon.Clicks;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.input.MouseButtonInfo;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** CPS source on 26.x: raw button events (press only, in-game only). */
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
}
