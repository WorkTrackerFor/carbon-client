package com.lunarrs.glide26.mixin;

import com.lunarrs.glide26.Glide26;
import com.lunarrs.glide26.Glide26Screen;
import net.minecraft.client.KeyboardHandler;
import net.minecraft.client.Minecraft;
import net.minecraft.client.input.KeyEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Opens the Carbon GUI on the configured menu key (SDL scancode). */
@Mixin(KeyboardHandler.class)
public class KeyboardMixin {
    @Inject(method = "keyPress", at = @At("HEAD"))
    private void glide$key(long window, int action, KeyEvent event, CallbackInfo ci) {
        var cfg = Glide26.State.CURRENT;
        if (!cfg.enabled || action != 1) return;
        if (event.key() != cfg.menuKeySdl()) return;
        Minecraft mc = Minecraft.getInstance();
        if (((GuiAccessorMixin) (Object) mc.gui).glide$currentScreen() == null && mc.player != null)
            mc.setScreenAndShow(new Glide26Screen());
    }
}
