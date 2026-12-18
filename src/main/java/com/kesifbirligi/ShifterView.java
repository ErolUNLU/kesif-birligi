package com.kesifbirligi;

import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.client.event.RenderHandEvent;
import net.minecraftforge.client.event.RenderPlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import javax.annotation.Nullable;

/**
 * Titan halindeki görüntü (DAoT): kamera titanın başına bağlı (üçüncü şahısta başın 1 blok üstünden, fare tekerleğiyle
 * yaklaşıp uzaklaşır; birinci şahısta başın içinden), oyuncunun kendi bedeni ve eli hiç çizilmez.
 */
@Mod.EventBusSubscriber(modid = KesifBirligi.MODID, value = Dist.CLIENT)
public final class ShifterView {
    /** DAoT ShifterCameraZoom. */
    private static final float MIN_FRACTION = 0.2F, STEP = 0.1F, MIN_DISTANCE = 4.0F;
    private static float fraction = 1.0F;
    /** DAoT ShifterThirdPersonHeadCameraMixin yumuşatma durumu. */
    @Nullable
    private static Vec3 smoothedOffset;
    private static int smoothedId = -1;
    private static float smoothedBack = -1.0F, stableHeight = -1.0F, ejectBlend;

    private ShifterView() {
    }

    /** Yerel oyuncunun sürdüğü titan (yolcu olarak ağızdaysa değil). */
    @Nullable
    public static ShifterTitan piloted() {
        LocalPlayer p = Minecraft.getInstance().player;
        if (p != null && p.getVehicle() instanceof ShifterTitan t && t.isShifter(p)) return t;
        return null;
    }

    /** Titanın içinde (enseden dışarıda değil). */
    public static boolean inNape() {
        ShifterTitan t = piloted();
        return t != null && !t.isDismounting();
    }

    /** CameraMixin çağırır: kameranın yeni yeri, ya da null (dokunma). */
    @Nullable
    public static Vec3 cameraPosition(Camera camera, boolean detached, float partialTick) {
        Minecraft mc = Minecraft.getInstance();
        ShifterTitan t = piloted();
        if (t == null || mc.level == null) {
            smoothedId = -1;
            smoothedOffset = null;
            return null;
        }
        Vec3 headOffset = t.clientHeadOffset;
        Vec3 entityPos = t.getPosition(partialTick);
        if (!detached) {
            // DAoT TestShifterFirstPersonCameraMixin: başın içinden, biraz önünden bakar
            Vec3 base = headOffset != null ? entityPos.add(headOffset) : entityPos.add(0.0, 4.9, 0.0);
            double yaw = Math.toRadians(Mth.lerp(partialTick, t.yBodyRotO, t.yBodyRot));
            return base.add(-Math.sin(yaw) * 0.9, 0.0, Math.cos(yaw) * 0.9);
        }
        if (headOffset == null) return null;
        boolean reset = t.getId() != smoothedId || smoothedOffset == null;
        if (reset) {
            smoothedOffset = headOffset;
            fraction = 1.0F;
            stableHeight = t.cameraHeight();
            ejectBlend = t.isDismounting() ? 1.0F : 0.0F;
            smoothedId = t.getId();
        } else {
            stableHeight = Math.max(stableHeight, t.cameraHeight());
            double sizeScale = Mth.clamp(stableHeight / 8.0, 1.0, 2.5);
            double snap = 0.3 * sizeScale, maxStep = 0.1 * sizeScale;
            Vec3 delta = headOffset.subtract(smoothedOffset);
            double dist = delta.length();
            if (dist > 1.0E-6) {
                double step = dist <= snap ? Math.min(dist, maxStep) : Math.min(dist * 0.2, maxStep);
                smoothedOffset = smoothedOffset.add(delta.scale(step / dist));
            }
            float target = t.isDismounting() ? 1.0F : 0.0F;
            float ease = target > ejectBlend ? 0.01375F : 0.0075F;
            ejectBlend += (target - ejectBlend) * ease;
        }
        Vec3 pilot = entityPos.add(smoothedOffset).add(0.0, 1.0, 0.0);
        float pilotMax = stableHeight * 0.8F;
        float pilotDesired = Math.min(pilotMax, Math.max(MIN_DISTANCE, pilotMax * fraction));
        // Enseden çıkınca kamera yavaşça oyuncuya kayar, 4 bloğa iner
        Vec3 eye = mc.player.getEyePosition(partialTick);
        float b = ejectBlend;
        Vec3 anchor = pilot.add(eye.subtract(pilot).scale(b));
        float desired = pilotDesired + (MIN_DISTANCE - pilotDesired) * b;
        Vec3 forward = look(camera);
        float clamped = (float) clip(mc.level, anchor, forward.scale(-1.0), desired, mc.player);
        if (reset || smoothedBack < 0.0F) smoothedBack = clamped;
        else smoothedBack += (clamped - smoothedBack) * 0.12F;
        return anchor.subtract(forward.scale(smoothedBack));
    }

    /** Kameranın baktığı yön (Camera.setRotation ile aynı hesap). */
    private static Vec3 look(Camera camera) {
        float yaw = camera.getYRot() * Mth.DEG_TO_RAD, pitch = camera.getXRot() * Mth.DEG_TO_RAD;
        return new Vec3(-Mth.sin(yaw) * Mth.cos(pitch), -Mth.sin(pitch), Mth.cos(yaw) * Mth.cos(pitch));
    }

    /** Vanilla Camera.getMaxZoom: kamera duvarın içine girmesin. */
    private static double clip(Level level, Vec3 from, Vec3 back, double distance, Entity entity) {
        for (int i = 0; i < 8; i++) {
            double fx = ((i & 1) * 2 - 1) * 0.1, fy = ((i >> 1 & 1) * 2 - 1) * 0.1, fz = ((i >> 2 & 1) * 2 - 1) * 0.1;
            Vec3 a = from.add(fx, fy, fz);
            Vec3 b = a.add(back.scale(distance));
            BlockHitResult hit = level.clip(new ClipContext(a, b, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, entity));
            if (hit.getType() != HitResult.Type.MISS) {
                double d = hit.getLocation().distanceTo(from);
                if (d < distance) distance = d;
            }
        }
        return distance;
    }

    /** DAoT ShifterCameraZoomScrollMixin: üçüncü şahısta fare tekerleği kameranın uzaklığını değiştirir. */
    @SubscribeEvent
    public static void scroll(InputEvent.MouseScrollingEvent event) {
        Minecraft mc = Minecraft.getInstance();
        double delta = event.getScrollDelta();
        if (delta == 0.0 || mc.screen != null || mc.options.getCameraType().isFirstPerson() || piloted() == null) return;
        fraction = Math.max(MIN_FRACTION, Math.min(1.0F, fraction - (float) Math.signum(delta) * STEP));
        event.setCanceled(true);
    }

    /** DAoT ShifterInvisibilityMixin: titanın içindeki oyuncu (zırhı, ODM'i, pelerini, elindeki eşya) hiç çizilmez. */
    @SubscribeEvent
    public static void hidePlayer(RenderPlayerEvent.Pre event) {
        Player p = event.getEntity();
        if (p.getVehicle() instanceof ShifterTitan t && t.isShifter(p) && !t.isDismounting()) event.setCanceled(true);
    }

    /** Birinci şahısta kendi elin de görünmez. */
    @SubscribeEvent
    public static void hideHand(RenderHandEvent event) {
        if (inNape()) event.setCanceled(true);
    }
}
