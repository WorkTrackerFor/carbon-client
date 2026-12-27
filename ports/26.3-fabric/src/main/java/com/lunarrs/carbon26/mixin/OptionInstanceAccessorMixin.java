package com.lunarrs.carbon26.mixin;

import net.minecraft.client.OptionInstance;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(OptionInstance.class)
public interface OptionInstanceAccessorMixin<T> {
    @Accessor("value")
    void carbon$setValue(T value);
}
