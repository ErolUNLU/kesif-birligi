package com.kesifbirligi;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Axis;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.entity.PartEntity;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;

import javax.annotation.Nullable;

/**
 * DAoT JawLockOnTracker: Çene'deyken sağ tık basılıyken nişangâhın 14 derece yakınındaki hedefe (titanlarda enseye)
 * kilitlenir, üstünde dönen kırmızı kare çıkar. Atılma (1) bu hedefe yay çizerek sıçrar.
 */
@Mod.EventBusSubscriber(modid = KesifBirligi.MODID, value = Dist.CLIENT)
public final class JawLockOn {
    private static final double RANGE = 160.0, CONE_DEGREES = 14.0;
    private static final int GRACE_TICKS = 8, ACQUIRE_TICKS = 4;
    private static final int COLOR_RING = 0xFFFF4040, COLOR_CORE = 0xFFFF1A1A;
    private static int targetId = -1, graceLeft, acquireTicks;
    private static float animTick;
    private static boolean aiming;

    private JawLockOn() {
    }

    public static int targetId() {
        return targetId;
    }

    public static boolean hasTarget() {
        return targetId != -1;
    }

    private static void clear() {
        targetId = -1;
        graceLeft = 0;
        acquireTicks = 0;
    }

    @Nullable
    private static Entity current() {
        Minecraft mc = Minecraft.getInstance();
        if (targetId == -1 || mc.level == null) return null;
        Entity e = mc.level.getEntity(targetId);
        return e != null && e.isAlive() ? e : null;
    }

    /** Atılmanın yönü: kilitliyse hedefe, değilse titanın baktığı yöne. */
    public static Vec3 aimDirection(JawTitan jaw) {
        float yaw = jaw.getYRot() * Mth.DEG_TO_RAD;
        Vec3 facing = new Vec3(-Mth.sin(yaw), 0.0, Mth.cos(yaw));
        Entity target = current();
        if (target == null) return facing;
        Vec3 flat = new Vec3(target.getX() - jaw.getX(), 0.0, target.getZ() - jaw.getZ());
        return flat.lengthSqr() < 0.01 ? facing : flat.normalize();
    }

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        animTick += 1.0F;
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || mc.level == null || !(ShifterView.piloted() instanceof JawTitan jaw) || jaw.isDismounting()) {
            aiming = false;
            clear();
            return;
        }
        aiming = mc.screen == null && mc.options.keyUse.isDown();
        if (!aiming) {
            clear();
            return;
        }
        Entity found = pick(mc, player, jaw);
        if (found != null) {
            if (found.getId() != targetId) acquireTicks = 0;
            targetId = found.getId();
            graceLeft = GRACE_TICKS;
        } else if (graceLeft > 0) {
            graceLeft--;
            if (current() == null) clear();
        } else {
            clear();
        }
        if (targetId != -1 && acquireTicks < ACQUIRE_TICKS) acquireTicks++;
    }

    @Nullable
    private static Entity pick(Minecraft mc, LocalPlayer player, JawTitan jaw) {
        Camera camera = mc.gameRenderer.getMainCamera();
        Vec3 eye = camera.isDetached() ? camera.getPosition() : player.getEyePosition();
        float yaw = camera.getYRot() * Mth.DEG_TO_RAD, pitch = camera.getXRot() * Mth.DEG_TO_RAD;
        Vec3 look = new Vec3(-Mth.sin(yaw) * Mth.cos(pitch), -Mth.sin(pitch), Mth.cos(yaw) * Mth.cos(pitch));
        double best = Math.cos(Math.toRadians(CONE_DEGREES));
        Entity picked = null;
        for (Entity e : mc.level.getEntities(jaw, jaw.getBoundingBox().inflate(RANGE), e -> lockable(e, player, jaw))) {
            Vec3 to = anchor(e, 1.0F).subtract(eye);
            double dist = to.length();
            if (dist < 0.5 || dist > RANGE) continue;
            double dot = to.scale(1.0 / dist).dot(look);
            if (dot > best) {
                best = dot;
                picked = e;
            }
        }
        return picked;
    }

    private static boolean lockable(Entity e, LocalPlayer player, JawTitan jaw) {
        if (e == player || e == jaw || e.getVehicle() == jaw || e instanceof PartEntity<?>) return false;
        if (!(e instanceof LivingEntity living) || !living.isAlive()) return false;
        return !(e instanceof Player p && p.isSpectator());
    }

    /** Kare: titanlarda ensede, diğerlerinde gövdenin ortasında. */
    private static Vec3 anchor(Entity e, float partialTick) {
        if (e instanceof PureTitan || e instanceof ShifterTitan) return JawTitan.aimPoint(e);
        return e.getPosition(partialTick).add(0.0, e.getBbHeight() * 0.5, 0.0);
    }

    @SubscribeEvent
    public static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES || !aiming) return;
        Entity target = current();
        if (target == null) return;
        PoseStack pose = event.getPoseStack();
        Camera camera = event.getCamera();
        Vec3 cam = camera.getPosition();
        float pt = event.getPartialTick();
        Vec3 at = anchor(target, pt);
        pose.pushPose();
        pose.translate(at.x - cam.x, at.y - cam.y, at.z - cam.z);
        pose.mulPose(Axis.YP.rotationDegrees(-camera.getYRot()));
        pose.mulPose(Axis.XP.rotationDegrees(camera.getXRot()));
        float scale = (float) Math.max(0.25, at.distanceTo(cam) * 0.045);
        pose.scale(scale, scale, scale);
        float anim = animTick + pt;
        float acquire = Math.min(1.0F, (acquireTicks + pt) / ACQUIRE_TICKS);
        float ease = acquire * acquire * (3.0F - 2.0F * acquire);
        pose.mulPose(Axis.ZP.rotationDegrees(45.0F + anim * 1.5F * (1.0F - ease)));
        Matrix4f m = pose.last().pose();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        RenderSystem.disableDepthTest();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferBuilder b = Tesselator.getInstance().getBuilder();
        b.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        float half = 0.55F - 0.15F * ease, thick = 0.075F;
        rect(b, m, -half, half - thick, half, half, COLOR_RING);
        rect(b, m, -half, -half, half, -half + thick, COLOR_RING);
        rect(b, m, -half, -half, -half + thick, half, COLOR_RING);
        rect(b, m, half - thick, -half, half, half, COLOR_RING);
        float pulse = 0.85F + 0.15F * Mth.sin(anim * 0.3F);
        rect(b, m, -0.09F * pulse, -0.09F * pulse, 0.09F * pulse, 0.09F * pulse, COLOR_CORE);
        Tesselator.getInstance().end();
        RenderSystem.enableDepthTest();
        RenderSystem.enableCull();
        RenderSystem.disableBlend();
        pose.popPose();
    }

    private static void rect(BufferBuilder b, Matrix4f m, float x0, float y0, float x1, float y1, int color) {
        b.vertex(m, x0, y0, 0.0F).color(color).endVertex();
        b.vertex(m, x1, y0, 0.0F).color(color).endVertex();
        b.vertex(m, x1, y1, 0.0F).color(color).endVertex();
        b.vertex(m, x0, y1, 0.0F).color(color).endVertex();
    }
}
