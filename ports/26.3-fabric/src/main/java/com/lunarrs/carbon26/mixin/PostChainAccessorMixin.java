package com.lunarrs.carbon26.mixin;

import net.minecraft.client.renderer.PostChain;
import net.minecraft.client.renderer.PostPass;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import java.util.List;

/** Exposes PostChain.passes so CarbonLite can push live uniform values. */
@Mixin(PostChain.class)
public interface PostChainAccessorMixin {
    @Accessor("passes")
    List<PostPass> carbon$passes();
}