package com.kesifbirligi;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;

/** Yük Titanı: normal titan çizimine ek olarak önünde taşıdığı kaya (DAoT CartShifterTitanRenderer.renderBoulder). */
public class YukTitanRenderer extends ShifterTitanRenderer<YukTitan> {
    public YukTitanRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public void render(YukTitan titan, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffer, int light) {
        super.render(titan, yaw, partialTick, pose, buffer, light);
        int state = titan.getBoulderState();
        if (state == YukTitan.BOULDER_NONE) return;
        float bodyYaw = Mth.rotLerp(partialTick, titan.yBodyRotO, titan.yBodyRot);
        double yawRad = Math.toRadians(bodyYaw);
        double fx = -Math.sin(yawRad), fz = Math.cos(yawRad);
        float target = state == YukTitan.BOULDER_CARRYING ? (titan.isMoving() ? YukTitan.BOULDER_WALK_FORWARD : YukTitan.BOULDER_COLLECT_FORWARD)
                : YukTitan.BOULDER_COLLECT_FORWARD;
        titan.boulderRenderForward += (target - titan.boulderRenderForward) * 0.15F;
        float half = YukTitan.BOULDER_SIZE * 0.5F;
        // Toplarken kaya yerden yükselir
        float p = titan.boulderCollectProgress(partialTick);
        float rise = Mth.clamp((p - 0.25F) / 0.75F, 0.0F, 1.0F);
        rise = rise * rise * (3.0F - 2.0F * rise);
        double centerY = -half + 2.0F * half * rise;
        double forward = titan.boulderRenderForward;
        double x = Mth.lerp(partialTick, titan.xo, titan.getX()) + fx * forward;
        double y = Mth.lerp(partialTick, titan.yo, titan.getY());
        double z = Mth.lerp(partialTick, titan.zo, titan.getZ()) + fz * forward;
        int boulderLight = LevelRenderer.getLightColor(titan.level(), BlockPos.containing(x, y + half, z));
        pose.pushPose();
        pose.translate(fx * forward, centerY, fz * forward);
        YukKayaRenderer.draw(pose, buffer, boulderLight, bodyYaw, titan.boulderRoll(partialTick), YukTitan.BOULDER_SIZE);
        pose.popPose();
    }
}
