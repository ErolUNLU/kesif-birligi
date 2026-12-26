package com.kesifbirligi;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

/**
 * DAoT AttackTitanRenderer: gözler parlar (glowmask), kollar sertleşirken/çözülürken eski ve yeni doku 1 saniyede
 * birbirine geçer.
 */
public class SaldiriTitanRenderer extends ShifterTitanRenderer<SaldiriTitan> {
    public SaldiriTitanRenderer(EntityRendererProvider.Context context) {
        super(context);
        shadowRadius = 2.0F;
        addRenderLayer(new AutoGlowingGeoLayer<SaldiriTitan>(this) {
            @Override
            protected ResourceLocation getTextureResource(SaldiriTitan animatable) {
                return texture(0);
            }

            /** Parlayan gözler sadece Eren modelinde (varyantların parlama dokusu yok). */
            @Override
            public void render(PoseStack poseStack, SaldiriTitan animatable, BakedGeoModel bakedModel, RenderType renderType,
                               MultiBufferSource bufferSource, VertexConsumer buffer, float partialTick, int packedLight, int packedOverlay) {
                if (animatable.attackVariant() != 0) return;
                super.render(poseStack, animatable, bakedModel, renderType, bufferSource, buffer, partialTick, packedLight, packedOverlay);
            }
        });
    }

    private static ResourceLocation texture(int mode) {
        return new ResourceLocation(KesifBirligi.MODID, "textures/entity/shifter/" + SaldiriTitan.textureFor(mode) + ".png");
    }

    private static float progress(SaldiriTitan titan, float partialTick) {
        long start = titan.hardeningStart();
        if (start < 0L) return 1.0F;
        float elapsed = (titan.level().getGameTime() - start) + partialTick;
        if (elapsed <= 0.0F) return 0.0F;
        if (elapsed >= SaldiriTitan.HARDENING_TRANSITION_TICKS) return 1.0F;
        return elapsed / SaldiriTitan.HARDENING_TRANSITION_TICKS;
    }

    private static boolean transitioning(SaldiriTitan titan, float partialTick) {
        if (titan.attackVariant() != 0) return false; // varyantlarda sertleşme dokusu yok
        if (SaldiriTitan.textureFor(titan.displayedHardening()).equals(SaldiriTitan.textureFor(titan.previousHardening()))) return false;
        float p = progress(titan, partialTick);
        return p > 0.0F && p < 1.0F;
    }

    @Override
    public void actuallyRender(PoseStack poseStack, SaldiriTitan animatable, BakedGeoModel model, RenderType renderType,
                               MultiBufferSource bufferSource, VertexConsumer buffer, boolean isReRender, float partialTick,
                               int packedLight, int packedOverlay, float red, float green, float blue, float alpha) {
        if (isReRender || !transitioning(animatable, partialTick)) {
            super.actuallyRender(poseStack, animatable, model, renderType, bufferSource, buffer, isReRender, partialTick,
                    packedLight, packedOverlay, red, green, blue, alpha);
            return;
        }
        float p = progress(animatable, partialTick);
        RenderType oldType = RenderType.entityCutoutNoCull(texture(animatable.previousHardening()));
        super.actuallyRender(poseStack, animatable, model, oldType, bufferSource, bufferSource.getBuffer(oldType), false, partialTick,
                packedLight, packedOverlay, red, green, blue, 1.0F);
        RenderType newType = RenderType.entityTranslucent(texture(animatable.displayedHardening()));
        reRender(model, poseStack, bufferSource, animatable, newType, bufferSource.getBuffer(newType), partialTick, packedLight,
                packedOverlay, red, green, blue, p);
    }
}
