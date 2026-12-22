package com.lunarrs.glide.mixin;
import com.lunarrs.glide.Glide;
import net.minecraft.client.render.item.HeldItemRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Arm;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
/** 1.7 feel subset: item does not dip on equip (modern equip offset removed). */
@Mixin(HeldItemRenderer.class)
public class OldAnimationsMixin {
    @Inject(method = "applyEquipOffset", at = @At("HEAD"), cancellable = true)
    private void glide$equip(MatrixStack matrices, Arm arm, float equipProgress, CallbackInfo ci) {
        var cfg = Glide.State.CURRENT;
        if (cfg.enabled && cfg.on("oldAnimations")) ci.cancel();
    }
}
