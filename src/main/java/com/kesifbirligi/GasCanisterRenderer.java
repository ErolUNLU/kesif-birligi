package com.kesifbirligi;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.renderer.GeoItemRenderer;

public class GasCanisterRenderer extends GeoItemRenderer<GasCanisterItem> {
    private static final ResourceLocation ICON = new ResourceLocation(KesifBirligi.MODID, "textures/item/odm/gas_canister_item.png");

    public GasCanisterRenderer() {
        super(new GeoModel<GasCanisterItem>() {
            @Override
            public ResourceLocation getModelResource(GasCanisterItem item) {
                return new ResourceLocation(KesifBirligi.MODID, "geo/odm/gas_canister.geo.json");
            }

            @Override
            public ResourceLocation getTextureResource(GasCanisterItem item) {
                return new ResourceLocation(KesifBirligi.MODID, "textures/item/odm/gas_canister.png");
            }

            @Override
            public ResourceLocation getAnimationResource(GasCanisterItem item) {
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
