package com.kesifbirligi;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.RenderType;
import software.bernie.geckolib.cache.object.BakedGeoModel;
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

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * DAoT TestShifterTitanRenderer: modeli çizer, birinci şahısta kendi başını gizler, ense/göz kemiklerini vuruş kutularına
 * uygular ve sunucuya bildirir. Dönüşürken DAoT ShiftFormRender gibi enseden dışarı köşe köşe oluşur (Savaş Çekici yerden yükselir).
 */
public class ShifterTitanRenderer<T extends ShifterTitan> extends GeoEntityRenderer<T> {
    private static final Map<Integer, Long> LAST_SEND = new HashMap<>();
    /** Şu an çizilen titanın oluşma oranı (actuallyRender'a geçer). */
    private float formProgress = 1.0F;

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
                return new ResourceLocation(KesifBirligi.MODID, "animations/shifter/" + titan.animationName() + ".animation.json");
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
        long now = titan.level().getGameTime();
        // DAoT ShiftFormRender.start: titan belirdiği an (dönüşüm 80'den geri sayar) oluşma başlar
        if (t > 0 && !ShiftFormRender.started(titan.getId())) ShiftFormRender.start(titan.getId(), now - (80 - t));
        formProgress = ShiftFormRender.progress(titan.getId(), now, partialTick, titan instanceof SavasCekiciTitan);
        boolean formedFully = formProgress >= 1.0F;
        // Kurucu II: model 4,67 kat büyük çizilir; kemiklerin dünyadaki yerleri de aynı oranda ayakların etrafında açılır
        float scale = (float) titan.renderScale();
        // DAoT ShiftSteam: dönüşürken buhar iskelet boyunca çıkar, bunun için kemiklerin dünyadaki yerleri izlenir
        boolean steam = ShiftSteam.wants(titan);
        List<GeoBone> bones = steam ? allBones(titan) : List.of();
        for (GeoBone b : bones) b.setTrackingMatrices(true);
        pose.pushPose();
        if (scale != 1.0F) pose.scale(scale, scale, scale);
        super.render(titan, yaw, partialTick, pose, buffer, light);
        pose.popPose();
        if (steam) {
            Map<GeoBone, Vec3> world = ShiftSteam.newMap();
            for (GeoBone b : bones) {
                if (!ShiftSteam.ignored(b)) world.put(b, scaled(titan, vec(b.getWorldPosition()), scale));
            }
            ShiftSteam.onRender(titan, world, partialTick);
        }
        if (head != null && firstPerson) hideHead(head, false);
        afterRender(titan, formedFully);
        double max = titan.partSyncRange() * titan.partSyncRange();
        double bodyMax = (titan.visualHeight() + 6.0) * (titan.visualHeight() + 6.0);
        if (head != null && formedFully) {
            // DAoT ShifterHeadCameraAnchor: kamera başın bu noktasına bağlanır (büyürken ölçekle birlikte).
            // Kemikler aynı modeldeki bedenler arasında paylaşılır: bu beden tam oluşmadan (dönüşürken) baş çizilmediyse
            // kemiğin yeri yandaki başka bir bedenden (ör. boş kalan eski titan) kalmış olabilir; o yüzden sadece tam oluşmuş
            // bedende ve gövdenin hemen üstündeyse alınır.
            Vec3 off = vec(head.getWorldPosition()).subtract(titan.position()).scale(scale);
            double side = titan.getBbWidth() * scale * 1.5 + 4.0;
            if (off.lengthSqr() <= bodyMax && off.x * off.x + off.z * off.z <= side * side) titan.clientHeadOffset = off;
        }
        if (mouth != null && formedFully) titan.setClientMouth(scaled(titan, vec(mouth.getWorldPosition()), scale));
        Vec3 custom = customNapePos(titan);
        if ((nape == null && custom == null) || eye == null || !formedFully) return;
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

    @Override
    public void actuallyRender(PoseStack poseStack, T animatable, BakedGeoModel model, RenderType renderType, MultiBufferSource bufferSource,
                               VertexConsumer buffer, boolean isReRender, float partialTick, int packedLight, int packedOverlay,
                               float red, float green, float blue, float alpha) {
        ShiftFormRender.enterModel(animatable.getId(), model, formProgress, animatable instanceof SavasCekiciTitan);
        // Boş beden buharlaşıyor: kızıl-kahverengiye kararır, son kısımda yere gömülür
        float decay = animatable.decay();
        boolean sinking = decay > 0.8F;
        if (decay > 0.0F) {
            red *= 1.0F - 0.55F * decay;
            green *= 1.0F - 0.72F * decay;
            blue *= 1.0F - 0.78F * decay;
        }
        if (sinking) {
            poseStack.pushPose();
            poseStack.translate(0.0, -(decay - 0.8F) / 0.2F * animatable.visualHeight() * 0.9F, 0.0);
        }
        try {
            super.actuallyRender(poseStack, animatable, model, renderType, bufferSource, buffer, isReRender, partialTick, packedLight,
                    packedOverlay, red, green, blue, alpha);
        } finally {
            if (sinking) poseStack.popPose();
            ShiftFormRender.exitModel();
        }
    }

    @Override
    public void renderRecursively(PoseStack poseStack, T animatable, GeoBone bone, RenderType renderType, MultiBufferSource bufferSource,
                                  VertexConsumer buffer, boolean isReRender, float partialTick, int packedLight, int packedOverlay,
                                  float red, float green, float blue, float alpha) {
        ShiftFormRender.enterBone(poseStack, bone);
        super.renderRecursively(poseStack, animatable, bone, renderType, bufferSource, buffer, isReRender, partialTick, packedLight,
                packedOverlay, red, green, blue, alpha);
    }

    @Override
    public void renderCubesOfBone(PoseStack poseStack, GeoBone bone, VertexConsumer buffer, int packedLight, int packedOverlay,
                                  float red, float green, float blue, float alpha) {
        if (!ShiftFormRender.renderCubes(poseStack, bone, buffer, packedLight, packedOverlay, red, green, blue, alpha)) {
            super.renderCubesOfBone(poseStack, bone, buffer, packedLight, packedOverlay, red, green, blue, alpha);
        }
    }

    private List<GeoBone> allBones(T titan) {
        List<GeoBone> out = new ArrayList<>();
        try {
            BakedGeoModel model = getGeoModel().getBakedModel(getGeoModel().getModelResource(titan));
            for (GeoBone b : model.topLevelBones()) collect(b, out);
        } catch (RuntimeException ignored) {
        }
        return out;
    }

    private static void collect(GeoBone bone, List<GeoBone> out) {
        out.add(bone);
        for (GeoBone c : bone.getChildBones()) collect(c, out);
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
