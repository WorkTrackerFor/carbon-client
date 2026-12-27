package com.lunarrs.carbon26.mixin;

import com.lunarrs.carbon.Config;
import com.lunarrs.carbon26.Carbon26;
import com.lunarrs.carbon26.Carbon26Screen;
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
    private void carbon$key(long window, int action, KeyEvent event, CallbackInfo ci) {
        Config cfg = Config.CURRENT;
        if (!cfg.enabled() || action != 1) return;
        if (event.key() != Carbon26.toSdlKey(cfg.menuKey())) return;
        Minecraft mc = Minecraft.getInstance();
        if (((GuiAccessorMixin) (Object) mc.gui).carbon$currentScreen() == null && mc.player != null)
            mc.setScreenAndShow(new Carbon26Screen());
    }
}
