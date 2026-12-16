package com.kesifbirligi;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import software.bernie.geckolib.renderer.GeoEntityRenderer;

public class PureTitanRenderer extends GeoEntityRenderer<PureTitan> {
    public PureTitanRenderer(EntityRendererProvider.Context context) {
        super(context, new PureTitanModel());
    }

    @Override
    public void render(PureTitan titan, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffer, int light) {
        shadowRadius = titan.getBbWidth() * 0.8F;
        if (titan.deathTime > 0) {
            // Buharlaşma: ölünce yavaşça küçülüp yere çöker
            float t = Math.min(1.0F, (titan.deathTime + partialTick) / PureTitan.STEAM_TICKS);
            float scale = 1.0F - 0.45F * t * t;
            pose.pushPose();
            pose.scale(scale, scale, scale);
            super.render(titan, yaw, partialTick, pose, buffer, light);
            pose.popPose();
            return;
        }
        super.render(titan, yaw, partialTick, pose, buffer, light);
    }

    /** Ölünce yana devrilmesin, ölüm animasyonu oynasın. */
    @Override
    protected float getDeathMaxRotation(PureTitan titan) {
        return 0.0F;
    }
}
