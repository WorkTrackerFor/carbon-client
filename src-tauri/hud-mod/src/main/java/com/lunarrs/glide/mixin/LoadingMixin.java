package com.lunarrs.glide.mixin;

import com.lunarrs.glide.Glide;
import com.lunarrs.glide.gui.CarbonTheme;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.world.LevelLoadingScreen;
import net.minecraft.server.WorldGenerationProgressTracker;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Carbon world-loading screen: wordmark, progress bar, percentage.
 *  Only rendering is replaced; loading logic in tick() is untouched. */
@Mixin(LevelLoadingScreen.class)
public class LoadingMixin {
    @Shadow private WorldGenerationProgressTracker progressProvider;

    @Inject(method = "render", at = @At("HEAD"), cancellable = true)
    private void glide$loading(DrawContext ctx, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        if (!Glide.State.CURRENT.enabled) return;
        ci.cancel();
        int w = ctx.getScaledWindowWidth(), h = ctx.getScaledWindowHeight();
        ctx.fill(0, 0, w, h, 0xFF0B0E13);
        var font = net.minecraft.client.MinecraftClient.getInstance().textRenderer;
        int pct = progressProvider == null ? 0 : progressProvider.getProgressPercentage();

        CarbonTheme.logo(ctx, w / 2, h / 2 - 58, 12);
        var mats = ctx.getMatrices();
        mats.push();
        mats.translate(w / 2, h / 2 - 38, 0);
        mats.scale(2.4f, 2.4f, 1f);
        ctx.drawTextWithShadow(font, Text.literal("CARBON"), -font.getWidth("CARBON") / 2, 0, CarbonTheme.TEXT);
        mats.pop();

        int barW = 280, barX = w / 2 - barW / 2, barY = h / 2 + 8;
        CarbonTheme.roundRect(ctx, barX, barY, barW, 6, 3, CarbonTheme.TRACK_OFF);
        int fill = (int) (barW * pct / 100.0);
        if (fill > 0) CarbonTheme.roundRect(ctx, barX, barY, Math.max(6, fill), 6, 3, CarbonTheme.ACCENT);
        String label = "Loading world · " + pct + "%";
        ctx.drawTextWithShadow(font, Text.literal(label),
                w / 2 - font.getWidth(label) / 2, barY + 12, CarbonTheme.MUTED);
    }
}
