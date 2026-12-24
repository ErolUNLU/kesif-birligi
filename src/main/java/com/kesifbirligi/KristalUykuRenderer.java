package com.kesifbirligi;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;

import java.util.UUID;

/** DAoT FemaleCrystalShellRenderer: yarı saydam kristal ve içinde ayakta duran titan kullanıcısı (kendi derisiyle). */
public class KristalUykuRenderer extends GeoEntityRenderer<KristalUyku> {
    private static final ResourceLocation MODEL = new ResourceLocation(KesifBirligi.MODID, "geo/misc/female_crystal.geo.json");
    private static final ResourceLocation TEXTURE = new ResourceLocation(KesifBirligi.MODID, "textures/entity/misc/female_crystal.png");
    private final PlayerModel<AbstractClientPlayer> wide;
    private final PlayerModel<AbstractClientPlayer> slim;

    public KristalUykuRenderer(EntityRendererProvider.Context context) {
        super(context, new GeoModel<KristalUyku>() {
            @Override
            public ResourceLocation getModelResource(KristalUyku animatable) {
                return MODEL;
            }

            @Override
            public ResourceLocation getTextureResource(KristalUyku animatable) {
                return TEXTURE;
            }

            @Override
            public ResourceLocation getAnimationResource(KristalUyku animatable) {
                return null;
            }
        });
        shadowRadius = 1.5F;
        wide = new PlayerModel<>(context.bakeLayer(ModelLayers.PLAYER), false);
        slim = new PlayerModel<>(context.bakeLayer(ModelLayers.PLAYER_SLIM), true);
    }

    @Override
    public RenderType getRenderType(KristalUyku animatable, ResourceLocation texture, MultiBufferSource bufferSource, float partialTick) {
        return RenderType.entityTranslucent(texture);
    }

    @Override
    public void render(KristalUyku entity, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffer, int light) {
        renderPlayerClone(entity, pose, buffer, light);
        super.render(entity, yaw, partialTick, pose, buffer, light);
    }

    private void renderPlayerClone(KristalUyku entity, PoseStack pose, MultiBufferSource buffer, int light) {
        Minecraft mc = Minecraft.getInstance();
        // Kendi kristalinin içinden birinci şahısta bakarken kendini görmez (DAoT)
        if (mc.player != null && mc.player.getVehicle() == entity && mc.options.getCameraType() == CameraType.FIRST_PERSON) return;
        UUID id = entity.shifter();
        if (id == null) return;
        PlayerInfo info = mc.getConnection() == null ? null : mc.getConnection().getPlayerInfo(id);
        ResourceLocation skin = info != null ? info.getSkinLocation() : DefaultPlayerSkin.getDefaultSkin(id);
        String type = info != null ? info.getModelName() : DefaultPlayerSkin.getSkinModelName(id);
        PlayerModel<AbstractClientPlayer> model = "slim".equals(type) ? slim : wide;
        model.young = false;
        model.crouching = false;
        model.attackTime = 0.0F;
        model.setAllVisible(true);
        resetPose(model);
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(180.0F - entity.getYRot()));
        pose.translate(0.0, 0.95, 0.0);
        pose.scale(0.9375F, 0.9375F, 0.9375F);
        pose.translate(0.0, 1.501, 0.0);
        pose.scale(1.0F, -1.0F, -1.0F);
        model.renderToBuffer(pose, buffer.getBuffer(RenderType.entityTranslucent(skin)), light, OverlayTexture.NO_OVERLAY, 1.0F, 1.0F, 1.0F, 1.0F);
        pose.popPose();
    }

    private static void resetPose(PlayerModel<AbstractClientPlayer> m) {
        for (var part : new net.minecraft.client.model.geom.ModelPart[]{m.head, m.hat, m.body, m.rightArm, m.leftArm, m.rightLeg, m.leftLeg,
                m.jacket, m.rightSleeve, m.leftSleeve, m.rightPants, m.leftPants}) {
            part.xRot = 0.0F;
            part.yRot = 0.0F;
            part.zRot = 0.0F;
        }
    }
}
