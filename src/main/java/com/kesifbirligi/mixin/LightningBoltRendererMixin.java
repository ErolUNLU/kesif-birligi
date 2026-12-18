package com.kesifbirligi.mixin;

import com.kesifbirligi.ShiftBoltClient;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.LightningBoltRenderer;
import net.minecraft.world.entity.LightningBolt;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** DAoT LightningBoltRendererMixin: dönüşüm şimşeği sarı (0.98, 0.85, 0.1). */
@Mixin(LightningBoltRenderer.class)
public abstract class LightningBoltRendererMixin {
    @Inject(method = "render(Lnet/minecraft/world/entity/LightningBolt;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at = @At("HEAD"))
    private void kesif$markBolt(LightningBolt bolt, float yaw, float partialTicks, PoseStack pose, MultiBufferSource buffers, int light, CallbackInfo ci) {
        ShiftBoltClient.renderingYellow = ShiftBoltClient.isYellow(bolt.getId());
    }

    @Inject(method = "render(Lnet/minecraft/world/entity/LightningBolt;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at = @At("RETURN"))
    private void kesif$unmarkBolt(LightningBolt bolt, float yaw, float partialTicks, PoseStack pose, MultiBufferSource buffers, int light, CallbackInfo ci) {
        ShiftBoltClient.renderingYellow = false;
    }

    @ModifyVariable(method = "quad", at = @At("HEAD"), argsOnly = true, ordinal = 4)
    private static float kesif$red(float value) {
        return ShiftBoltClient.renderingYellow ? 0.98F : value;
    }

    @ModifyVariable(method = "quad", at = @At("HEAD"), argsOnly = true, ordinal = 5)
    private static float kesif$green(float value) {
        return ShiftBoltClient.renderingYellow ? 0.85F : value;
    }

    @ModifyVariable(method = "quad", at = @At("HEAD"), argsOnly = true, ordinal = 6)
    private static float kesif$blue(float value) {
        return ShiftBoltClient.renderingYellow ? 0.1F : value;
    }
}
