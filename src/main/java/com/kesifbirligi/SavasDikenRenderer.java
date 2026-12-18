package com.kesifbirligi;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;

/** DAoT WarhammerSpikeRenderer: dikenin modeli türüne göre; boyu ve eni ölçeklenir, büyürken yaylanır, eğik durur. */
public class SavasDikenRenderer extends GeoEntityRenderer<SavasDiken> {
    private static final ResourceLocation MODEL = rl("geo/misc/spike.geo.json");
    private static final ResourceLocation TEXTURE = rl("textures/entity/misc/spike_model.png");
    private static final ResourceLocation BIG_MODEL = rl("geo/misc/bigspike.geo.json");
    private static final ResourceLocation BIG_TEXTURE = rl("textures/entity/misc/bigspike.png");
    private static final ResourceLocation SMALL_MODEL = rl("geo/misc/smallspike.geo.json");
    private static final ResourceLocation SMALL_TEXTURE = rl("textures/entity/misc/smallspike.png");

    private static ResourceLocation rl(String path) {
        return new ResourceLocation(KesifBirligi.MODID, path);
    }

    public SavasDikenRenderer(EntityRendererProvider.Context context) {
        super(context, new GeoModel<SavasDiken>() {
            @Override
            public ResourceLocation getModelResource(SavasDiken e) {
                return e != null && e.isImpale() ? BIG_MODEL : e != null && e.isField() ? SMALL_MODEL : MODEL;
            }

            @Override
            public ResourceLocation getTextureResource(SavasDiken e) {
                return e != null && e.isImpale() ? BIG_TEXTURE : e != null && e.isField() ? SMALL_TEXTURE : TEXTURE;
            }

            @Override
            public ResourceLocation getAnimationResource(SavasDiken e) {
                return null;
            }
        });
        shadowRadius = 0.0F;
    }

    @Override
    public void render(SavasDiken entity, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffer, int light) {
        if (entity.spikeAge() < 0) return;
        float scale = entity.heightScale(partialTick);
        float height = entity.spikeHeight(), width = entity.spikeWidth();
        if (height * scale < 0.01F) return;
        float geoHeight, geoWidth;
        if (entity.isImpale()) {
            geoHeight = 31.0625F;
            geoWidth = 6.09375F;
        } else if (entity.isField()) {
            geoHeight = 1.5F;
            geoWidth = 1.0F;
        } else {
            geoHeight = 10.511875F;
            geoWidth = 1.56375F;
        }
        pose.pushPose();
        pose.translate(0.0, -1.0, 0.0);
        pose.mulPose(Axis.XP.rotationDegrees(entity.tiltX()));
        pose.mulPose(Axis.ZP.rotationDegrees(entity.tiltZ()));
        if (entity.isImpale()) pose.mulPose(Axis.YP.rotationDegrees(entity.rotation()));
        float xz = width / geoWidth;
        pose.scale(xz, height / geoHeight * scale, xz);
        super.render(entity, yaw, partialTick, pose, buffer, light);
        pose.popPose();
    }
}
