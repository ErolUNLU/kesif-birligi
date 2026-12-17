package com.kesifbirligi;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.renderer.GeoArmorRenderer;

import javax.annotation.Nullable;

/** DAoT kıyafet renderer'ı: tüm kemikler görünür, ince kollu (slim) oyuncuda kollar daralır. */
public class WearableRenderer extends GeoArmorRenderer<WearableItem> {
    public WearableRenderer() {
        super(new GeoModel<WearableItem>() {
            @Override
            public ResourceLocation getModelResource(WearableItem item) {
                return new ResourceLocation(KesifBirligi.MODID, item.geo);
            }

            @Override
            public ResourceLocation getTextureResource(WearableItem item) {
                return new ResourceLocation(KesifBirligi.MODID, item.texture);
            }

            @Override
            public ResourceLocation getAnimationResource(WearableItem item) {
                return new ResourceLocation(KesifBirligi.MODID, "animations/odm/odmgear.animation.json");
            }
        });
    }

    @Override
    public ResourceLocation getTextureLocation(WearableItem item) {
        if (item.clippedTexture != null && currentStack != null && WearableItem.clipped(currentStack)) {
            return new ResourceLocation(KesifBirligi.MODID, item.clippedTexture);
        }
        return super.getTextureLocation(item);
    }

    @Override
    protected void applyBoneVisibilityBySlot(EquipmentSlot currentSlot) {
        setAllVisible(true);
    }

    @Override
    public void preRender(PoseStack poseStack, WearableItem animatable, BakedGeoModel model, @Nullable MultiBufferSource bufferSource,
                          @Nullable VertexConsumer buffer, boolean isReRender, float partialTick, int packedLight,
                          int packedOverlay, float red, float green, float blue, float alpha) {
        super.preRender(poseStack, animatable, model, bufferSource, buffer, isReRender, partialTick, packedLight, packedOverlay, red, green, blue, alpha);
        float scaleX = currentEntity instanceof AbstractClientPlayer p && "slim".equals(p.getModelName()) ? 0.75F : 1.0F;
        if (rightArm != null) rightArm.setScaleX(scaleX);
        if (leftArm != null) leftArm.setScaleX(scaleX);
    }
}
