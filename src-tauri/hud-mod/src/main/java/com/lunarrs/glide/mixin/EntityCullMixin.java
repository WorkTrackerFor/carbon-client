package com.lunarrs.glide.mixin;

import com.lunarrs.glide.Glide;
import net.minecraft.client.render.Frustum;
import net.minecraft.client.render.entity.EntityRenderDispatcher;
import net.minecraft.entity.Entity;
import net.minecraft.entity.boss.WitherEntity;
import net.minecraft.entity.boss.dragon.EnderDragonEntity;
import net.minecraft.entity.player.PlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Skip drawing far entities. Players and bosses are always drawn. */
@Mixin(EntityRenderDispatcher.class)
public class EntityCullMixin {
    @Inject(method = "shouldRender", at = @At("HEAD"), cancellable = true, require = 0)
    private void glide$cull(Entity entity, Frustum frustum, double x, double y, double z,
                            CallbackInfoReturnable<Boolean> cir) {
        var cfg = Glide.State.CURRENT;
        if (!cfg.enabled || !cfg.on("entityCull")) return;
        if (entity instanceof PlayerEntity || entity instanceof EnderDragonEntity
                || entity instanceof WitherEntity) return;
        double max = cfg.setting("entityCull", "distance", 48);
        if (entity.squaredDistanceTo(x, y, z) > max * max) cir.setReturnValue(false);
    }
}
