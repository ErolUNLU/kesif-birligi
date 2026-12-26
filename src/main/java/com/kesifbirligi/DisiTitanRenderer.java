package com.kesifbirligi;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.cache.object.BakedGeoModel;

/** DAoT FemaleTitanRenderer: sertleşme modu değişince eski ve yeni doku 1 saniyede birbirine geçer. */
public class DisiTitanRenderer extends ShifterTitanRenderer<DisiTitan> {
    public DisiTitanRenderer(EntityRendererProvider.Context context) {
        super(context);
        shadowRadius = 2.0F;
    }

    private static ResourceLocation texture(int mode) {
        return new ResourceLocation(KesifBirligi.MODID, "textures/entity/shifter/" + DisiTitan.textureFor(mode) + ".png");
    }

    private static float progress(DisiTitan titan, float partialTick) {
        long start = titan.modeStart();
        if (start < 0L) return 1.0F;
        float elapsed = (titan.level().getGameTime() - start) + partialTick;
        if (elapsed <= 0.0F) return 0.0F;
        if (elapsed >= SaldiriTitan.HARDENING_TRANSITION_TICKS) return 1.0F;
        return elapsed / SaldiriTitan.HARDENING_TRANSITION_TICKS;
    }

    private static boolean transitioning(DisiTitan titan, float partialTick) {
        if (titan.displayedMode() == titan.previousMode()) return false;
        float p = progress(titan, partialTick);
        return p > 0.0F && p < 1.0F;
    }

    @Override
    public void actuallyRender(PoseStack poseStack, DisiTitan animatable, BakedGeoModel model, RenderType renderType,
                               MultiBufferSource bufferSource, VertexConsumer buffer, boolean isReRender, float partialTick,
                               int packedLight, int packedOverlay, float red, float green, float blue, float alpha) {
        if (isReRender || !transitioning(animatable, partialTick)) {
            super.actuallyRender(poseStack, animatable, model, renderType, bufferSource, buffer, isReRender, partialTick,
                    packedLight, packedOverlay, red, green, blue, alpha);
            return;
        }
        float p = progress(animatable, partialTick);
        RenderType oldType = RenderType.entityCutoutNoCull(texture(animatable.previousMode()));
        super.actuallyRender(poseStack, animatable, model, oldType, bufferSource, bufferSource.getBuffer(oldType), false, partialTick,
                packedLight, packedOverlay, red, green, blue, 1.0F);
        RenderType newType = RenderType.entityTranslucent(texture(animatable.displayedMode()));
        reRender(model, poseStack, bufferSource, animatable, newType, bufferSource.getBuffer(newType), partialTick, packedLight,
                packedOverlay, red, green, blue, p);
    }
}
