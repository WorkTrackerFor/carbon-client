package com.lunarrs.carbon26.mixin;

import com.lunarrs.carbon.Config;
import com.lunarrs.carbon26.perf.AutoTune;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Client tick hooks: vsync off for FPS unlock, auto respawn, AutoTune sampler. */
@Mixin(Minecraft.class)
public class MinecraftMixin {
    /** Death screen we already answered, so respawn is sent once per death. */
    @Unique private Screen carbon$respawnedFrom;
    /** fpsUnlock state on the previous tick; vsync is dropped only on the rising edge. */
    @Unique private boolean carbon$fpsUnlock;

    @Inject(method = "tick", at = @At("TAIL"))
    private void carbon$tick(CallbackInfo ci) {
        Minecraft mc = (Minecraft) (Object) this;
        Config cfg = Config.CURRENT;
        if (mc.options != null) {
            boolean unlock = cfg.enabled() && cfg.on("fpsUnlock");
            // Drop vsync once when FPS unlock becomes active, then respect the
            // player's own video setting again. Forcing it off every tick made
            // stutter impossible to fix for anyone who wanted vsync back.
            if (unlock && !carbon$fpsUnlock && Boolean.TRUE.equals(mc.options.enableVsync().get()))
                mc.options.enableVsync().set(false);
            carbon$fpsUnlock = unlock;
        }
        if (mc.player != null && mc.gui != null) {
            Screen current = ((GuiAccessorMixin) (Object) mc.gui).carbon$currentScreen();
            if (current instanceof DeathScreen death && mc.player.isDeadOrDying()
                    && !((DeathScreenAccessorMixin) death).carbon$isHardcore()
                    && cfg.enabled() && cfg.on("autoRespawn")) {
                if (carbon$respawnedFrom != death) {
                    carbon$respawnedFrom = death;
                    mc.player.respawn();
                }
            } else if (!(current instanceof DeathScreen)) {
                carbon$respawnedFrom = null;
            }
        }
        AutoTune.onTick();
    }
}
