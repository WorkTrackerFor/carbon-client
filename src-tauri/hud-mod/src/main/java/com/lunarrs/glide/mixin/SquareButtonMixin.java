package com.lunarrs.glide.mixin;

import com.lunarrs.glide.Glide;
import com.lunarrs.glide.gui.CarbonTheme;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.multiplayer.MultiplayerScreen;
import net.minecraft.client.gui.screen.world.SelectWorldScreen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.ClickableWidget;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Jett restyle: square buttons on the singleplayer and multiplayer screens.
 *  1.21.1 has no AbstractWidget: ButtonWidget inherits the final
 *  render(GuiGraphics, int, int, float) and the x/y/width/height/message/
 *  visible fields from ClickableWidget, so this mixin targets ClickableWidget
 *  (declared members resolve cleanly) and narrows to ButtonWidget instances.
 *  Cancelled at HEAD and redrawn: dark card fill, translucent teal 1px
 *  border, centered message. */
@Mixin(ClickableWidget.class)
public class SquareButtonMixin {
    @Shadow private int x;
    @Shadow private int y;
    @Shadow protected int width;
    @Shadow protected int height;
    @Shadow private Text message;
    @Shadow public boolean visible;

    @Inject(method = "render", at = @At("HEAD"), cancellable = true)
    private void glide$squareButton(DrawContext ctx, int mouseX, int mouseY, float delta,
            CallbackInfo ci) {
        ClickableWidget self = (ClickableWidget) (Object) this;
        if (!(self instanceof ButtonWidget)) return;
        if (!Glide.State.CURRENT.enabled) return;
        if (!visible) return;
        Screen screen = MinecraftClient.getInstance().currentScreen;
        if (!(screen instanceof SelectWorldScreen) && !(screen instanceof MultiplayerScreen)) return;
        ci.cancel();
        MinecraftClient mc = MinecraftClient.getInstance();
        boolean hov = CarbonTheme.inside(mouseX, mouseY, x, y, width, height);
        ctx.fill(x, y, x + width, y + height, hov ? CarbonTheme.CARD_HOV : CarbonTheme.CARD);
        int border = 0x993EE6C4;
        ctx.fill(x, y, x + width, y + 1, border);
        ctx.fill(x, y + height - 1, x + width, y + height, border);
        ctx.fill(x, y + 1, x + 1, y + height - 1, border);
        ctx.fill(x + width - 1, y + 1, x + width, y + height - 1, border);
        ctx.drawCenteredTextWithShadow(mc.textRenderer, message, x + width / 2,
                y + (height - mc.textRenderer.fontHeight) / 2,
                hov ? CarbonTheme.ACCENT_HOV : CarbonTheme.TEXT);
    }
}