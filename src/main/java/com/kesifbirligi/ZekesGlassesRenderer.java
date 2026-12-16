package com.kesifbirligi;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.renderer.GeoItemRenderer;

/** Elde 3D gözlük, envanterde DAoT simgesi. */
public class ZekesGlassesRenderer extends GeoItemRenderer<ZekesGlassesItem> {
    private static final ResourceLocation ICON = new ResourceLocation(KesifBirligi.MODID, "textures/item/odm/zeke_glasses_item.png");

    public ZekesGlassesRenderer() {
        super(new GeoModel<ZekesGlassesItem>() {
            @Override
            public ResourceLocation getModelResource(ZekesGlassesItem item) {
                return new ResourceLocation(KesifBirligi.MODID, "geo/odm/zeke_glasses.geo.json");
            }

            @Override
            public ResourceLocation getTextureResource(ZekesGlassesItem item) {
                return new ResourceLocation(KesifBirligi.MODID, "textures/armor/zeke_glasses.png");
            }

            @Override
            public ResourceLocation getAnimationResource(ZekesGlassesItem item) {
                return new ResourceLocation(KesifBirligi.MODID, "animations/odm/odmgear.animation.json");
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
