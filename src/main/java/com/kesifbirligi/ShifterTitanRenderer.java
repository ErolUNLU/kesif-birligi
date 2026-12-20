package com.kesifbirligi;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.CameraType;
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

/**
 * DAoT TestShifterTitanRenderer: modeli çizer, birinci şahısta kendi başını gizler, ense/göz kemiklerini vuruş kutularına
 * uygular ve sunucuya bildirir. Dönüşürken gövde büyüyerek belirir (DAoT ShiftFormRender'ın sadeleşmişi).
 */
public class ShifterTitanRenderer<T extends ShifterTitan> extends GeoEntityRenderer<T> {
    private static final Map<Integer, Long> LAST_SEND = new HashMap<>();
    /** DAoT: dönüşüm boyunca 75 tickte büyür. */
    private static final float FORM_TICKS = 75.0F;

    public ShifterTitanRenderer(EntityRendererProvider.Context context) {
        super(context, new GeoModel<T>() {
            @Override
            public ResourceLocation getModelResource(T titan) {
                return new ResourceLocation(KesifBirligi.MODID, "geo/shifter/" + titan.modelName() + ".geo.json");
            }

            @Override
            public ResourceLocation getTextureResource(T titan) {
                return new ResourceLocation(KesifBirligi.MODID, "textures/entity/shifter/" + titan.textureName() + ".png");
            }

            @Override
            public ResourceLocation getAnimationResource(T titan) {
                return new ResourceLocation(KesifBirligi.MODID, "animations/shifter/" + titan.modelName() + ".animation.json");
            }
        });
        shadowRadius = 1.5F;
    }

    @Override
    public void render(T titan, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffer, int light) {
        Minecraft mc = Minecraft.getInstance();
        boolean firstPerson = mc.player != null && mc.player.getVehicle() == titan && titan.isShifter(mc.player)
                && mc.options.getCameraType() == CameraType.FIRST_PERSON;
        GeoBone head = getGeoModel().getBone("head").orElse(null);
        if (head != null && firstPerson) hideHead(head, true);
        GeoBone nape = getGeoModel().getBone("nape_hitbox").orElse(null);
        GeoBone eye = getGeoModel().getBone("eye_hitbox").orElse(null);
        GeoBone mouth = getGeoModel().getBone(titan.grabBoneName()).orElse(null);
        if (nape != null) nape.setTrackingMatrices(true);
        if (eye != null) eye.setTrackingMatrices(true);
        if (mouth != null) mouth.setTrackingMatrices(true);
        if (head != null) head.setTrackingMatrices(true);
        beforeRender(titan);
        int t = titan.transformTicks();
        float grow = 1.0F;
        if (t > 0) {
            float p = Math.min(1.0F, (80 - t + partialTick) / FORM_TICKS);
            grow = Math.max(0.05F, p * (2.0F - p));
        }
        // Kurucu II: model 4,67 kat büyük çizilir; kemiklerin dünyadaki yerleri de aynı oranda ayakların etrafında açılır
        float scale = (float) titan.renderScale();
        pose.pushPose();
        if (grow * scale != 1.0F) pose.scale(grow * scale, grow * scale, grow * scale);
        super.render(titan, yaw, partialTick, pose, buffer, light);
        pose.popPose();
        if (head != null && firstPerson) hideHead(head, false);
        afterRender(titan, grow >= 1.0F);
        double max = titan.partSyncRange() * titan.partSyncRange();
        double bodyMax = (titan.visualHeight() + 6.0) * (titan.visualHeight() + 6.0);
        if (head != null) {
            // DAoT ShifterHeadCameraAnchor: kamera başın bu noktasına bağlanır (büyürken ölçekle birlikte)
            Vec3 off = vec(head.getWorldPosition()).subtract(titan.position()).scale(scale);
            if (off.lengthSqr() <= bodyMax) titan.clientHeadOffset = grow < 1.0F ? off.scale(grow) : off;
        }
        if (mouth != null && grow >= 1.0F) titan.setClientMouth(scaled(titan, vec(mouth.getWorldPosition()), scale));
        Vec3 custom = customNapePos(titan);
        if ((nape == null && custom == null) || eye == null || grow < 1.0F) return;
        Vec3 napePos = custom != null ? custom : scaled(titan, vec(nape.getWorldPosition()), scale);
        Vec3 eyePos = scaled(titan, vec(eye.getWorldPosition()), scale);
        if (napePos.distanceToSqr(titan.position()) > max || eyePos.distanceToSqr(titan.position()) > max) return;
        titan.setPartPositions(napePos, eyePos);
        double near = Math.max(64.0, titan.partSyncRange());
        if (mc.player == null || mc.player.distanceToSqr(titan) > near * near) return;
        long tick = titan.level().getGameTime();
        Long last = LAST_SEND.get(titan.getId());
        if (last != null && last == tick) return;
        LAST_SEND.put(titan.getId(), tick);
        if (LAST_SEND.size() > 256) LAST_SEND.clear();
        Net.CHANNEL.sendToServer(new Net.DummySync(titan.getId(), napePos.x, napePos.y, napePos.z, eyePos.x, eyePos.y, eyePos.z));
    }

    /** Çizimden önce (kemik izleme, gizleme). */
    protected void beforeRender(T titan) {
    }

    /** Çizimden sonra (gizlenenleri geri açma, kemik bildirme). */
    protected void afterRender(T titan, boolean grown) {
    }

    /** Ense kemiği yerine kullanılacak ense yeri (Savaş Çekici: ipin ortası), yoksa null. */
    @javax.annotation.Nullable
    protected Vec3 customNapePos(T titan) {
        return null;
    }

    /** Birinci şahısta başın küpleri gizlenir; ense/göz kemikleri hesaplanmaya devam etsin diye çocuk kemikler dolaşılır. */
    private static void hideHead(GeoBone head, boolean hide) {
        head.setHidden(hide);
        head.setChildrenHidden(false);
        for (GeoBone child : head.getChildBones()) {
            if (!child.getName().endsWith("_hitbox")) child.setHidden(hide);
        }
    }

    /** DAoT Founding2TitanRenderer.scaleBonePosition: kemiğin yeri titanın ayaklarından ölçek kadar uzağa taşınır. */
    private static Vec3 scaled(ShifterTitan titan, Vec3 bone, float scale) {
        if (scale == 1.0F) return bone;
        Vec3 base = titan.position();
        return base.add(bone.subtract(base).scale(scale));
    }

    protected static Vec3 vec(Vector3d v) {
        return new Vec3(v.x, v.y, v.z);
    }
}
