package com.lunarrs.glide.mixin;

import com.lunarrs.glide.Glide;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Caps how many new particles are accepted each tick. */
@Mixin(ParticleManager.class)
public class ParticleCullMixin {
    @Unique private int glide$added;

    @Inject(method = "tick", at = @At("HEAD"), require = 0)
    private void glide$reset(CallbackInfo ci) {
        glide$added = 0;
    }

    @Inject(method = "addParticle(Lnet/minecraft/client/particle/Particle;)V",
            at = @At("HEAD"), cancellable = true, require = 0)
    private void glide$limit(Particle particle, CallbackInfo ci) {
        var cfg = Glide.State.CURRENT;
        if (cfg.enabled && cfg.on("particleCull")
                && ++glide$added > cfg.setting("particleCull", "perTick", 40))
            ci.cancel();
    }
}
