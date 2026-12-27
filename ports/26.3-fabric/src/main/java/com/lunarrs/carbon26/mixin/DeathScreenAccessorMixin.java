package com.lunarrs.carbon26.mixin;

import net.minecraft.client.gui.screens.DeathScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** 26.x keeps "hardcore" private; Auto respawn must not fire in hardcore worlds. */
@Mixin(DeathScreen.class)
public interface DeathScreenAccessorMixin {
    @Accessor("hardcore")
    boolean carbon$isHardcore();
}
