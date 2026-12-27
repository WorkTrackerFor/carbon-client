package com.lunarrs.carbon26.mixin;

import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** 26.x keeps the active screen inside Gui; expose it for input guards. */
@Mixin(Gui.class)
public interface GuiAccessorMixin {
    @Accessor("screen")
    Screen carbon$currentScreen();
}
