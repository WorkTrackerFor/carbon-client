package com.lunarrs.carbon26.mixin;

import com.lunarrs.carbon.Config;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import net.minecraft.client.CloudStatus;
import net.minecraft.client.renderer.CloudRenderer;
import net.minecraft.client.renderer.oit.OitRenderPassProvider;
import net.minecraft.client.renderer.oit.OitStage;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Performance: skip cloud mesh updates and drawing while noClouds is on. */
@Mixin(CloudRenderer.class)
public class CloudRendererMixin {
    @Inject(method = "prepare(ILnet/minecraft/client/CloudStatus;FILnet/minecraft/world/phys/Vec3;JF)V",
            at = @At("HEAD"), cancellable = true, require = 0)
    private void carbon$noCloudsPrepare(int range, CloudStatus status, float partialTicks, int color,
                                        Vec3 cameraPos, long ticks, float renderDistance, CallbackInfo ci) {
        Config cfg = Config.CURRENT;
        if (cfg.enabled() && cfg.on("noClouds")) ci.cancel();
    }

    @Inject(method = "render(Lnet/minecraft/client/CloudStatus;Lcom/mojang/renderpearl/api/commands/RenderPass;)V",
            at = @At("HEAD"), cancellable = true, require = 0)
    private void carbon$noCloudsRender(CloudStatus status, RenderPass pass, CallbackInfo ci) {
        Config cfg = Config.CURRENT;
        if (cfg.enabled() && cfg.on("noClouds")) ci.cancel();
    }

    @Inject(method = "renderOit(Lnet/minecraft/client/CloudStatus;Lnet/minecraft/client/renderer/oit/OitStage;"
                    + "Lcom/mojang/renderpearl/api/textures/GpuTextureView;"
                    + "Lnet/minecraft/client/renderer/oit/OitRenderPassProvider$Parameters;)V",
            at = @At("HEAD"), cancellable = true, require = 0)
    private void carbon$noCloudsRenderOit(CloudStatus status, OitStage stage, GpuTextureView view,
                                          OitRenderPassProvider.Parameters params, CallbackInfo ci) {
        Config cfg = Config.CURRENT;
        if (cfg.enabled() && cfg.on("noClouds")) ci.cancel();
    }
}
