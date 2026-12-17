package com.kesifbirligi;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import javax.annotation.Nullable;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.renderer.GeoBlockRenderer;
import software.bernie.geckolib.renderer.GeoItemRenderer;

/** DAoT RegimentBannerRenderer / RegimentBannerItemRenderer. */
public final class BannerRenderers {
    private BannerRenderers() {
    }

    private static ResourceLocation rl(String path) {
        return new ResourceLocation(KesifBirligi.MODID, path);
    }

    private static ResourceLocation texture(RegimentBanner.Kind kind) {
        return rl("textures/block/" + kind.texture + ".png");
    }

    public static class Block extends GeoBlockRenderer<RegimentBanner.Entity> {
        public Block(BlockEntityRendererProvider.Context context) {
            super(new GeoModel<RegimentBanner.Entity>() {
                @Override
                public ResourceLocation getModelResource(RegimentBanner.Entity be) {
                    return rl(be.kind() == RegimentBanner.Kind.GOLD_CLOAK ? "geo/wear/gold_regiment_banner.geo.json" : "geo/wear/regiment_banner.geo.json");
                }

                @Override
                public ResourceLocation getTextureResource(RegimentBanner.Entity be) {
                    return texture(be.kind());
                }

                @Override
                public ResourceLocation getAnimationResource(RegimentBanner.Entity be) {
                    return rl("animations/regiment_banner.animation.json");
                }
            });
        }

        /** DAoT konumlandırması: ayakta dönüşe göre döner, duvarda duvara yaslanır. (render() ezilemiyor, GeckoLib'te imza çakışıyor.) */
        @Override
        public void preRender(PoseStack pose, RegimentBanner.Entity be, BakedGeoModel model, @Nullable MultiBufferSource bufferSource,
                              @Nullable VertexConsumer buffer, boolean isReRender, float partialTick, int packedLight,
                              int packedOverlay, float red, float green, float blue, float alpha) {
            if (!isReRender) {
                BlockState state = be.getBlockState();
                if (state.getBlock() instanceof RegimentBanner.Standing) {
                    float angle = -state.getValue(RegimentBanner.Standing.ROTATION) * 22.5F;
                    pose.translate(0.5, 0.0, 0.5);
                    pose.mulPose(Axis.YP.rotationDegrees(angle));
                    pose.translate(0.0, 0.3, 0.0);
                    pose.scale(0.7F, 0.7F, 0.7F);
                    pose.translate(-0.5, 0.0, -0.5);
                } else if (state.getBlock() instanceof RegimentBanner.Wall) {
                    Direction facing = state.getValue(RegimentBanner.Wall.FACING);
                    double wallX = -facing.getStepX() * 0.5, wallZ = -facing.getStepZ() * 0.5;
                    pose.translate(0.5 + wallX, -0.45, 0.5 + wallZ);
                    pose.scale(0.7F, 0.7F, 0.7F);
                    pose.translate(-0.5, 0.0, -0.5);
                }
            }
            super.preRender(pose, be, model, bufferSource, buffer, isReRender, partialTick, packedLight, packedOverlay, red, green, blue, alpha);
        }
    }

    public static class Item extends GeoItemRenderer<RegimentBannerItem> {
        public Item() {
            super(new GeoModel<RegimentBannerItem>() {
                @Override
                public ResourceLocation getModelResource(RegimentBannerItem item) {
                    return rl(item.kind == RegimentBanner.Kind.GOLD_CLOAK ? "geo/wear/gold_regiment_banner.geo.json" : "geo/wear/regiment_banner_item.geo.json");
                }

                @Override
                public ResourceLocation getTextureResource(RegimentBannerItem item) {
                    return texture(item.kind);
                }

                @Override
                public ResourceLocation getAnimationResource(RegimentBannerItem item) {
                    return rl("animations/regiment_banner.animation.json");
                }
            });
        }

        @Override
        public void renderByItem(ItemStack stack, ItemDisplayContext context, PoseStack pose, MultiBufferSource buffer, int light, int overlay) {
            if (context == ItemDisplayContext.GUI && stack.getItem() instanceof RegimentBannerItem banner) {
                // Envanterde DAoT gibi düz resim
                pose.popPose();
                pose.pushPose();
                sprite(rl("textures/item/wear/" + banner.kind.sprite() + ".png"), pose, buffer, 0xF000F0);
                return;
            }
            super.renderByItem(stack, context, pose, buffer, light, overlay);
        }

        private static void sprite(ResourceLocation tex, PoseStack pose, MultiBufferSource buffer, int light) {
            VertexConsumer vc = buffer.getBuffer(RenderType.entityCutout(tex));
            Matrix4f m = pose.last().pose();
            Matrix3f n = pose.last().normal();
            float h = 0.5F;
            vc.vertex(m, -h, h, 0).color(255, 255, 255, 255).uv(0, 0).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(n, 0, 0, 1).endVertex();
            vc.vertex(m, -h, -h, 0).color(255, 255, 255, 255).uv(0, 1).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(n, 0, 0, 1).endVertex();
            vc.vertex(m, h, -h, 0).color(255, 255, 255, 255).uv(1, 1).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(n, 0, 0, 1).endVertex();
            vc.vertex(m, h, h, 0).color(255, 255, 255, 255).uv(1, 0).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(n, 0, 0, 1).endVertex();
        }
    }
}
