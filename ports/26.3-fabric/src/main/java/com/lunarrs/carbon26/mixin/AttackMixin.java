package com.lunarrs.carbon26.mixin;

import com.lunarrs.carbon.Combat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Combo source: swings onto a living target feed the Combo HUD module. */
@Mixin(MultiPlayerGameMode.class)
public class AttackMixin {
    @Inject(method = "attack", at = @At("HEAD"), require = 0)
    private void carbon$hit(Player player, Entity target, CallbackInfo ci) {
        if (target instanceof LivingEntity && player == Minecraft.getInstance().player) Combat.recordHit();
    }
}
