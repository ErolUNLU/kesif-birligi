package com.kesifbirligi;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3d;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;

import java.util.HashMap;
import java.util.Map;

/** DAoT TitanDummyRenderer: modeli çizer, ense ve göz kemiklerinin yerini vuruş kutularına uygular ve sunucuya bildirir. */
public class TitanDummyRenderer extends GeoEntityRenderer<TitanDummy> {
    private static final Map<Integer, Long> LAST_SEND = new HashMap<>();

    public TitanDummyRenderer(EntityRendererProvider.Context context) {
        super(context, new GeoModel<TitanDummy>() {
            @Override
            public ResourceLocation getModelResource(TitanDummy dummy) {
                return new ResourceLocation(KesifBirligi.MODID, "geo/wear/titan_dummy.geo.json");
            }

            @Override
            public ResourceLocation getTextureResource(TitanDummy dummy) {
                return new ResourceLocation(KesifBirligi.MODID, "textures/block/titan_dummy.png");
            }

            @Override
            public ResourceLocation getAnimationResource(TitanDummy dummy) {
                return new ResourceLocation(KesifBirligi.MODID, "animations/titan_dummy.animation.json");
            }
        });
        shadowRadius = 0.0F;
    }

    @Override
    public void render(TitanDummy dummy, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffer, int light) {
        GeoBone nape = getGeoModel().getBone("nape_hitbox").orElse(null);
        GeoBone eye = getGeoModel().getBone("eye_hitbox").orElse(null);
        if (nape != null) nape.setTrackingMatrices(true);
        if (eye != null) eye.setTrackingMatrices(true);
        super.render(dummy, yaw, partialTick, pose, buffer, light);
        if (nape == null || eye == null) return;
        Vec3 napePos = vec(nape.getWorldPosition()), eyePos = vec(eye.getWorldPosition());
        if (napePos.distanceToSqr(dummy.position()) > 400.0 || eyePos.distanceToSqr(dummy.position()) > 400.0) return;
        dummy.setPartPositions(napePos, eyePos);
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.player.distanceToSqr(dummy) > 4096.0) return;
        long tick = dummy.level().getGameTime();
        Long last = LAST_SEND.get(dummy.getId());
        if (last != null && last == tick) return;
        LAST_SEND.put(dummy.getId(), tick);
        if (LAST_SEND.size() > 256) LAST_SEND.clear();
        Net.CHANNEL.sendToServer(new Net.DummySync(dummy.getId(), napePos.x, napePos.y, napePos.z, eyePos.x, eyePos.y, eyePos.z));
    }

    private static Vec3 vec(Vector3d v) {
        return new Vec3(v.x, v.y, v.z);
    }
}
