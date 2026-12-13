package com.kesifbirligi;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.renderer.GeoItemRenderer;

public class UltrahardBladeRenderer extends GeoItemRenderer<UltrahardBladeItem> {
    private static final ResourceLocation ICON = new ResourceLocation(KesifBirligi.MODID, "textures/item/blade/odm_blade.png");

    public UltrahardBladeRenderer() {
        super(new GeoModel<UltrahardBladeItem>() {
            @Override
            public ResourceLocation getModelResource(UltrahardBladeItem item) {
                return new ResourceLocation(KesifBirligi.MODID, "geo/item/bladeitem.geo.json");
            }

            @Override
            public ResourceLocation getTextureResource(UltrahardBladeItem item) {
                return new ResourceLocation(KesifBirligi.MODID, "textures/item/blade/bladeitem.png");
            }

            @Override
            public ResourceLocation getAnimationResource(UltrahardBladeItem item) {
                return new ResourceLocation(KesifBirligi.MODID, "animations/item/blade.animation.json");
            }
        });
    }

    @Override
    public void renderByItem(ItemStack stack, ItemDisplayContext context, PoseStack pose, MultiBufferSource buffer, int light, int overlay) {
        if (context == ItemDisplayContext.GUI) {
            pose.popPose();
            pose.pushPose();
            BladeRenderer.sprite(ICON, pose, buffer);
            return;
        }
        super.renderByItem(stack, context, pose, buffer, light, overlay);
    }
}
