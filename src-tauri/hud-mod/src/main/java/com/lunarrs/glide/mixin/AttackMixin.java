package com.lunarrs.glide.mixin;
import com.lunarrs.glide.Glide;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerInteractionManager;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
/** Combo source: successful attack swings onto a living target. */
@Mixin(ClientPlayerInteractionManager.class)
public class AttackMixin {
    @Inject(method = "attackEntity", at = @At("HEAD"))
    private void glide$hit(PlayerEntity player, Entity target, CallbackInfo ci) {
        if (target instanceof LivingEntity && player == MinecraftClient.getInstance().player)
            Glide.recordHit();
    }
}
