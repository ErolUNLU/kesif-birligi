package com.kesifbirligi;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

/** DAoT CartBoulderRenderer + BoulderRenderUtil: dönen, 3 blokluk taş küp. Yük Titanı'nın taşıdığı kaya da bununla çizilir. */
public class YukKayaRenderer extends EntityRenderer<YukKaya> {
    private static final ResourceLocation TEXTURE = new ResourceLocation(KesifBirligi.MODID, "textures/entity/rock.png");

    public YukKayaRenderer(EntityRendererProvider.Context context) {
        super(context);
        shadowRadius = 1.5F;
    }

    @Override
    public void render(YukKaya entity, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffer, int light) {
        pose.pushPose();
        pose.translate(0.0F, 1.5F, 0.0F);
        draw(pose, buffer, light, entity.getYRot(), entity.roll(), YukTitan.BOULDER_SIZE);
        pose.popPose();
        super.render(entity, yaw, partialTick, pose, buffer, light);
    }

    @Override
    public ResourceLocation getTextureLocation(YukKaya entity) {
        return TEXTURE;
    }

    /** Kayayı çizer: dönüş yönünde yuvarlanır (DAoT ROLL_Z 0,6 ve ROLL_Y 0,35 çarpanları). */
    public static void draw(PoseStack pose, MultiBufferSource buffer, int light, float yawDegrees, float roll, float size) {
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(-yawDegrees));
        pose.mulPose(Axis.XP.rotation(roll));
        pose.mulPose(Axis.ZP.rotation(roll * 0.6F));
        pose.mulPose(Axis.YP.rotation(roll * 0.35F));
        pose.scale(size, size, size);
        cube(pose, buffer.getBuffer(RenderType.entitySolid(TEXTURE)), light);
        pose.popPose();
    }

    private static void cube(PoseStack pose, VertexConsumer vc, int light) {
        PoseStack.Pose last = pose.last();
        float h = 0.5F;
        face(vc, last, light, -h, h, -h, -h, -h, -h, h, -h, -h, h, h, -h, 0, 0, 0, 0, -1, false);
        face(vc, last, light, h, h, h, h, -h, h, -h, -h, h, -h, h, h, 10, 0, 0, 0, 1, false);
        face(vc, last, light, h, h, -h, h, -h, -h, h, -h, h, h, h, h, 0, 10, 1, 0, 0, false);
        face(vc, last, light, -h, h, h, -h, -h, h, -h, -h, -h, -h, h, -h, 10, 10, -1, 0, 0, false);
        face(vc, last, light, -h, h, -h, -h, h, h, h, h, h, h, h, -h, 0, 20, 0, 1, 0, false);
        face(vc, last, light, -h, -h, h, -h, -h, -h, h, -h, -h, h, -h, h, 20, 10, 0, -1, 0, true);
    }

    private static void face(VertexConsumer vc, PoseStack.Pose last, int light, float x1, float y1, float z1, float x2, float y2, float z2,
                             float x3, float y3, float z3, float x4, float y4, float z4, float u, float v, float nx, float ny, float nz, boolean negativeV) {
        float u0 = u / 32.0F, u1 = (u + 10.0F) / 32.0F;
        float vTop = v / 32.0F, vBottom = (negativeV ? v - 10.0F : v + 10.0F) / 32.0F;
        Matrix4f m = last.pose();
        Matrix3f n = last.normal();
        vc.vertex(m, x1, y1, z1).color(255, 255, 255, 255).uv(u0, vTop).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(n, nx, ny, nz).endVertex();
        vc.vertex(m, x2, y2, z2).color(255, 255, 255, 255).uv(u0, vBottom).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(n, nx, ny, nz).endVertex();
        vc.vertex(m, x3, y3, z3).color(255, 255, 255, 255).uv(u1, vBottom).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(n, nx, ny, nz).endVertex();
        vc.vertex(m, x4, y4, z4).color(255, 255, 255, 255).uv(u1, vTop).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(n, nx, ny, nz).endVertex();
    }
}
