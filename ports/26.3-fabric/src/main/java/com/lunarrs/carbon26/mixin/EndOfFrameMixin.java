package com.lunarrs.carbon26.mixin;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

/**
 * 26.3's GameRenderer.update() always queues minecraft:end_of_frame, but no
 * such post effect ships in the vanilla resource pack, so every join logs
 * "Requested post effect does not exist: minecraft:end_of_frame". Drop the
 * request unless a resource pack actually provides it (a shader pack may).
 */
@Mixin(GameRenderer.class)
public class EndOfFrameMixin {
    @Shadow private List<Identifier> requestedPostEffects;

    @Inject(method = "update", at = @At("TAIL"))
    private void carbon$dropMissingEndOfFrame(DeltaTracker tracker, CallbackInfo ci) {
        Identifier id = GameRenderer.END_OF_FRAME_POST_EFFECT;
        if (id == null) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.getShaderManager() == null) return;
        if (mc.getShaderManager().getAvailablePostEffects().noneMatch(id::equals)) {
            requestedPostEffects.removeIf(id::equals);
        }
    }
}
