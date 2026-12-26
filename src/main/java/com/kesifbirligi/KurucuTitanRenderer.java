package com.kesifbirligi;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

/** Uyanmamış Kurucu Titan: Frieda görünümünde gözler parlar (friedatitan_glowmask). */
public class KurucuTitanRenderer extends ShifterTitanRenderer<KurucuTitan> {
    private static final ResourceLocation FRIEDA = new ResourceLocation(KesifBirligi.MODID, "textures/entity/shifter/friedatitan.png");

    public KurucuTitanRenderer(EntityRendererProvider.Context context) {
        super(context);
        addRenderLayer(new AutoGlowingGeoLayer<KurucuTitan>(this) {
            @Override
            protected ResourceLocation getTextureResource(KurucuTitan animatable) {
                return FRIEDA;
            }

            @Override
            public void render(PoseStack poseStack, KurucuTitan animatable, BakedGeoModel bakedModel, RenderType renderType,
                               MultiBufferSource bufferSource, VertexConsumer buffer, float partialTick, int packedLight, int packedOverlay) {
                if (animatable.attackVariant() != 1) return; // Kurucu Titan'ın parlama dokusu yok
                super.render(poseStack, animatable, bakedModel, renderType, bufferSource, buffer, partialTick, packedLight, packedOverlay);
            }
        });
    }
}
