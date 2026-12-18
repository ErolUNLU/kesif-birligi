package com.kesifbirligi;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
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
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;

import java.util.UUID;

/**
 * DAoT CrystalShellWarhammerRenderer: yarı saydam kristal, içinde titan kullanıcısının kendisi (kristale bakmıyorken)
 * ve kristalden titanın sağ ayağına sarkan beyaz ip.
 */
public class KristalKabukRenderer extends GeoEntityRenderer<KristalKabuk> {
    private static final ResourceLocation MODEL = new ResourceLocation(KesifBirligi.MODID, "geo/misc/crystal_shell_warhammer.geo.json");
    private static final ResourceLocation TEXTURE = new ResourceLocation(KesifBirligi.MODID, "textures/entity/misc/crystal_shell_warhammer.png");
    private static final int SEGMENTS = 30;
    private static final float THICKNESS = 0.075F;
    private final PlayerModel<AbstractClientPlayer> wide;
    private final PlayerModel<AbstractClientPlayer> slim;

    public KristalKabukRenderer(EntityRendererProvider.Context context) {
        super(context, new GeoModel<KristalKabuk>() {
            @Override
            public ResourceLocation getModelResource(KristalKabuk animatable) {
                return MODEL;
            }

            @Override
            public ResourceLocation getTextureResource(KristalKabuk animatable) {
                return TEXTURE;
            }

            @Override
            public ResourceLocation getAnimationResource(KristalKabuk animatable) {
                return null;
            }
        });
        shadowRadius = 1.5F;
        wide = new PlayerModel<>(context.bakeLayer(ModelLayers.PLAYER), false);
        slim = new PlayerModel<>(context.bakeLayer(ModelLayers.PLAYER_SLIM), true);
    }

    @Override
    public RenderType getRenderType(KristalKabuk animatable, ResourceLocation texture, MultiBufferSource bufferSource, float partialTick) {
        return RenderType.entityTranslucent(texture);
    }

    @Override
    public void render(KristalKabuk entity, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffer, int light) {
        SavasCekiciTitan titan = entity.parent();
        if (titan != null && !titan.isDismounting() && !titan.isDefeated()) renderPlayerClone(entity, pose, buffer, light);
        super.render(entity, yaw, partialTick, pose, buffer, light);
        if (titan != null) renderCable(entity, titan, partialTick, pose, buffer);
    }

    /** Kristalin içindeki titan kullanıcısı (kendi derisiyle, ayakta). */
    private void renderPlayerClone(KristalKabuk entity, PoseStack pose, MultiBufferSource buffer, int light) {
        UUID id = entity.shifter();
        if (id == null) return;
        Minecraft mc = Minecraft.getInstance();
        PlayerInfo info = mc.getConnection() == null ? null : mc.getConnection().getPlayerInfo(id);
        ResourceLocation skin = info != null ? info.getSkinLocation() : DefaultPlayerSkin.getDefaultSkin(id);
        String type = info != null ? info.getModelName() : DefaultPlayerSkin.getSkinModelName(id);
        PlayerModel<AbstractClientPlayer> model = "slim".equals(type) ? slim : wide;
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(180.0F - entity.getYRot()));
        pose.scale(-1.0F, -1.0F, 1.0F);
        pose.translate(0.0, -1.501, 0.0);
        model.renderToBuffer(pose, buffer.getBuffer(model.renderType(skin)), light, OverlayTexture.NO_OVERLAY, 1.0F, 1.0F, 1.0F, 1.0F);
        pose.popPose();
    }

    /** DAoT renderCable: kristalden titanın sağ ayağına, uzunluğa göre sarkan ip. */
    private void renderCable(KristalKabuk entity, SavasCekiciTitan titan, float partialTick, PoseStack pose, MultiBufferSource buffer) {
        Vec3 origin = entity.getPosition(partialTick);
        Vec3 foot = titan.clientRightFoot != null ? titan.clientRightFoot : titan.getPosition(partialTick).add(0.5, 0.0, 0.0);
        Vec3 start = new Vec3(0.0, 1.0, 0.0);
        Vec3 end = foot.subtract(origin);
        double dist = end.subtract(start).length();
        if (dist < 0.5) return;
        double sag = Mth.clamp(dist * 0.03, 0.3, 6.0);
        VertexConsumer vc = buffer.getBuffer(RenderType.leash());
        Matrix4f m = pose.last().pose();
        int light = 15728880;
        Vec3 dir = end.subtract(start).normalize();
        Vec3 side = new Vec3(-dir.z, 0.0, dir.x);
        if (side.lengthSqr() < 1.0E-6) side = new Vec3(1.0, 0.0, 0.0);
        side = side.normalize().scale(THICKNESS);
        Vec3 up = new Vec3(0.0, THICKNESS, 0.0);
        for (int i = 0; i <= SEGMENTS; i++) cableVertexPair(vc, m, start, end, sag, i, side, light);
        for (int i = SEGMENTS; i >= 0; i--) cableVertexPair(vc, m, start, end, sag, i, up, light);
    }

    private static void cableVertexPair(VertexConsumer vc, Matrix4f m, Vec3 a, Vec3 b, double sag, int i, Vec3 off, int light) {
        double t = i / (double) SEGMENTS;
        double x = Mth.lerp(t, a.x, b.x), y = Mth.lerp(t, a.y, b.y) - sag * 4.0 * t * (1.0 - t), z = Mth.lerp(t, a.z, b.z);
        vc.vertex(m, (float) (x - off.x), (float) (y - off.y), (float) (z - off.z)).color(255, 255, 255, 255).uv2(light).endVertex();
        vc.vertex(m, (float) (x + off.x), (float) (y + off.y), (float) (z + off.z)).color(255, 255, 255, 255).uv2(light).endVertex();
    }
}
