package com.lunarrs.carbon26.mixin;

import com.mojang.renderpearl.api.buffers.GpuBuffer;
import net.minecraft.client.renderer.PostPass;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import java.util.Map;

/** Exposes PostPass.customUniforms (std140 blocks by name) for CarbonLite. */
@Mixin(PostPass.class)
public interface PostPassAccessorMixin {
    @Accessor("customUniforms")
    Map<String, GpuBuffer> carbon$customUniforms();
}