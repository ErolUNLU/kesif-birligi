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
        super.render(titan, yaw, partialTick, pose, buffer, light);
    }

    /** Ölünce yana devrilmesin, ölüm animasyonu oynasın. */
    @Override
    protected float getDeathMaxRotation(PureTitan titan) {
        return 0.0F;
    }
}
