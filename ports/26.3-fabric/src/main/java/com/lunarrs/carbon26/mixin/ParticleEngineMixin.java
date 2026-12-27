package com.lunarrs.carbon26.mixin;

import com.lunarrs.carbon.Config;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleEngine;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Performance: cap how many new particles are accepted each tick. */
@Mixin(ParticleEngine.class)
public class ParticleEngineMixin {
    @Unique private int carbon$added;

    @Inject(method = "tick", at = @At("HEAD"), require = 0)
    private void carbon$reset(CallbackInfo ci) {
        carbon$added = 0;
    }

    @Inject(method = "add", at = @At("HEAD"), cancellable = true, require = 0)
    private void carbon$limit(Particle particle, CallbackInfo ci) {
        Config cfg = Config.CURRENT;
        if (cfg.enabled() && cfg.on("particleCull")
                && ++carbon$added > cfg.setting("particleCull", "perTick", 40))
            ci.cancel();
    }
}
