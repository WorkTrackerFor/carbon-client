package com.lunarrs.glide.mixin;
import com.lunarrs.glide.Glide;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
/** 1.7/1.8 flat 6-tick swing for the local player under old animations. */
@Mixin(LivingEntity.class)
public class SwingMixin {
    @Inject(method = "getHandSwingDuration", at = @At("HEAD"), cancellable = true)
    private void glide$swing(CallbackInfoReturnable<Integer> ci) {
        var cfg = Glide.State.CURRENT;
        if (cfg.enabled && cfg.on("oldAnimations")
                && (Object) this == MinecraftClient.getInstance().player)
            ci.setReturnValue(6);
    }
}
