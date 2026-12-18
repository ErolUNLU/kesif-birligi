package com.kesifbirligi;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.renderer.GeoBlockRenderer;
import software.bernie.geckolib.renderer.GeoItemRenderer;

/** DAoT ArmorPotionItemRenderer / ArmorPotionBlockRenderer: elde ve yerde şişe modeli, envanterde düz resim. */
public final class ArmorPotionRenderers {
    private static final ResourceLocation TEXTURE = rl("textures/item/armor_potion.png");
    private static final ResourceLocation ICON = rl("textures/item/armor_potion_item.png");
    private static final ResourceLocation ANIMATION = rl("animations/odm/odmgear.animation.json");

    private ArmorPotionRenderers() {
    }

    private static ResourceLocation rl(String path) {
        return new ResourceLocation(KesifBirligi.MODID, path);
    }

    public static class Item extends GeoItemRenderer<ArmorPotionItem> {
        public Item() {
            super(new GeoModel<ArmorPotionItem>() {
                @Override
                public ResourceLocation getModelResource(ArmorPotionItem item) {
                    return rl("geo/armor_potion.geo.json");
                }

                @Override
                public ResourceLocation getTextureResource(ArmorPotionItem item) {
                    return TEXTURE;
                }

                @Override
                public ResourceLocation getAnimationResource(ArmorPotionItem item) {
                    return ANIMATION;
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

    public static class Block extends GeoBlockRenderer<ArmorPotionBlock.Entity> {
        public Block(BlockEntityRendererProvider.Context context) {
            super(new GeoModel<ArmorPotionBlock.Entity>() {
                @Override
                public ResourceLocation getModelResource(ArmorPotionBlock.Entity be) {
                    return rl("geo/armor_potion_block.geo.json");
                }

                @Override
                public ResourceLocation getTextureResource(ArmorPotionBlock.Entity be) {
                    return TEXTURE;
                }

                @Override
                public ResourceLocation getAnimationResource(ArmorPotionBlock.Entity be) {
                    return ANIMATION;
                }
            });
        }
    }
}
