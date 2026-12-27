package com.lunarrs.carbon26.mixin;

import com.lunarrs.carbon.Config;
import net.minecraft.client.OptionInstance;
import net.minecraft.client.renderer.LightmapRenderStateExtractor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Fullbright brightness for 26.3. Vanilla clamps the gamma option to [0.0, 1.0]
 * and rejects higher values when options.txt is saved, so the option itself
 * stays legal and only the value the lightmap reads is boosted.
 *
 * In LightmapRenderStateExtractor.extract the OptionInstance.get() call sites
 * are: 0 = hideLightningFlash, 1 = gamma, 2 = darknessEffectScale.
 */
@Mixin(LightmapRenderStateExtractor.class)
public class LightmapGammaMixin {
    @Redirect(
            method = "extract(Lnet/minecraft/client/renderer/state/LightmapRenderState;F)V",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/OptionInstance;get()Ljava/lang/Object;",
                    ordinal = 1),
            require = 0)
    private Object carbon$fullbrightGamma(OptionInstance<?> option) {
        Object value = option.get();
        Config cfg = Config.CURRENT;
        if (value instanceof Double && cfg.enabled() && cfg.on("fullbright")) {
            return Double.valueOf(15.0);
        }
        return value;
    }
}
