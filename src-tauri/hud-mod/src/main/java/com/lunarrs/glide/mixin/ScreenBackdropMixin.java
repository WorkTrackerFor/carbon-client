package com.lunarrs.glide.mixin;

import com.lunarrs.glide.gui.CarbonTheme;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.multiplayer.MultiplayerScreen;
import net.minecraft.client.gui.screen.world.SelectWorldScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Jett restyle: flat dark matte backdrop on the singleplayer and multiplayer
 *  screens (vanilla dirt/gradient is cancelled). 1.21.1 has no
 *  GuiGraphics.fillBackground yet — Screen.renderBackground(DrawContext, int,
 *  int, float) is the equivalent hook and neither screen overrides it. */
@Mixin(Screen.class)
public class ScreenBackdropMixin {
    @Inject(method = "renderBackground", at = @At("HEAD"), cancellable = true)
    private void glide$flatBackdrop(DrawContext ctx, int mouseX, int mouseY, float delta,
            CallbackInfo ci) {
        Screen self = (Screen) (Object) this;
        if (!(self instanceof SelectWorldScreen) && !(self instanceof MultiplayerScreen)) return;
        ci.cancel();
        ctx.fill(0, 0, ctx.getScaledWindowWidth(), ctx.getScaledWindowHeight(), CarbonTheme.PANEL);
    }
}