package com.lunarrs.carbon26.mixin;

import com.lunarrs.carbon.Config;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Performance: skip entities farther than the configured distance. Players and bosses always draw. */
@Mixin(EntityRenderDispatcher.class)
public class EntityRenderDispatcherMixin {
    @Inject(method = "shouldRender", at = @At("HEAD"), cancellable = true, require = 0)
    private void carbon$cull(Entity entity, Frustum frustum, double x, double y, double z, float partialTicks,
                             CallbackInfoReturnable<Boolean> cir) {
        Config cfg = Config.CURRENT;
        if (!cfg.enabled() || !cfg.on("entityCull")) return;
        if (entity instanceof Player || entity instanceof EnderDragon || entity instanceof WitherBoss) return;
        double max = cfg.setting("entityCull", "distance", 48);
        if (entity.distanceToSqr(x, y, z) > max * max) cir.setReturnValue(false);
    }
}
