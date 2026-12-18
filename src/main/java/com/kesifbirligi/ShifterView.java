package com.kesifbirligi;

import net.minecraft.client.Camera;
import net.minecraft.client.CameraType;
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
import net.minecraftforge.event.TickEvent;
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
    private static float smoothedBack = -1.0F, stableHeight = -1.0F, ejectBlend, takeoverBlend = 1.0F;
    private static boolean takeoverGlide;

    /** DAoT TitanShiftHandler: dönüşürken üçüncü şahıs ve geri açılan kamera. */
    private static final float SHIFT_ZOOM = 11.666667F;
    private static CameraType previousCamera = CameraType.FIRST_PERSON;
    private static float targetZoom = 1.0F, zoom = 1.0F, lastZoom = 1.0F, ridingZoomTarget = 3.5F;
    private static boolean shiftingPending, waitingAfterTransform, sawTransforming, dismountZoom, wasRiding, wasDead, diedWhileManaged;
    private static int pendingTicks, transformWaitTicks;

    private ShifterView() {
    }

    /** X ile dönüşüm başlarken (ön dönüşüm): birinci şahıstaysan üçüncü şahsa geçer, kamera biraz geri açılır. */
    public static void onPreshiftStart() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.player.getVehicle() instanceof ShifterTitan) return;
        previousCamera = mc.options.getCameraType();
        if (previousCamera == CameraType.FIRST_PERSON) mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
        targetZoom = 2.0F;
        shiftingPending = true;
        pendingTicks = 0;
    }

    /** Dönüşüm sürerken: kamera başa bağlanmaz, oyuncunun etrafında geri açılır. */
    public static boolean shiftZoomActive() {
        return waitingAfterTransform;
    }

    private static void resetShift() {
        targetZoom = 1.0F;
        zoom = 1.0F;
        lastZoom = 1.0F;
        shiftingPending = false;
        pendingTicks = 0;
        waitingAfterTransform = false;
        sawTransforming = false;
        transformWaitTicks = 0;
        dismountZoom = false;
        wasRiding = false;
        ridingZoomTarget = 3.5F;
    }

    /** DAoT TitanShiftHandler tiki: titana girince üçüncü şahıs, inince (ya da ölünce) eski görünüm. */
    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null) {
            resetShift();
            wasDead = false;
            diedWhileManaged = false;
            return;
        }
        lastZoom = zoom;
        boolean dead = player.isDeadOrDying();
        if (dead && !wasDead) {
            diedWhileManaged = wasRiding || shiftingPending;
            if (diedWhileManaged) mc.options.setCameraType(previousCamera);
            resetShift();
            wasDead = true;
            return;
        }
        if (wasDead && !dead) {
            if (diedWhileManaged) mc.options.setCameraType(CameraType.FIRST_PERSON);
            diedWhileManaged = false;
            resetShift();
            wasDead = false;
            return;
        }
        if (dead) return;
        ShifterTitan t = piloted();
        boolean riding = t != null;
        if (riding && !wasRiding) {
            if (!shiftingPending) previousCamera = mc.options.getCameraType();
            if (mc.options.getCameraType() == CameraType.FIRST_PERSON) mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            // DAoT: Saldırı ailesi (Çene dahil) 3,5; diğerleri 7
            ridingZoomTarget = 3.5F;
            targetZoom = SHIFT_ZOOM;
            waitingAfterTransform = true;
            sawTransforming = false;
            transformWaitTicks = 0;
            dismountZoom = false;
            shiftingPending = false;
            pendingTicks = 0;
        }
        if (!riding && wasRiding) {
            mc.options.setCameraType(previousCamera);
            targetZoom = 1.0F;
            dismountZoom = false;
            waitingAfterTransform = false;
        }
        if (shiftingPending && !riding && ++pendingTicks > 100) {
            shiftingPending = false;
            pendingTicks = 0;
            targetZoom = 1.0F;
            mc.options.setCameraType(previousCamera);
        }
        if (riding && waitingAfterTransform) {
            if (t.isTransforming()) {
                sawTransforming = true;
            } else if (sawTransforming || ++transformWaitTicks > 3) {
                targetZoom = ridingZoomTarget;
                waitingAfterTransform = false;
            }
        }
        if (riding) {
            boolean out = t.isDismounting();
            if (out && !dismountZoom) {
                dismountZoom = true;
                targetZoom = 1.0F;
            } else if (!out && dismountZoom) {
                dismountZoom = false;
                targetZoom = ridingZoomTarget;
            }
        }
        if (Math.abs(zoom - targetZoom) > 0.001F) {
            float smoothing = targetZoom < zoom ? 0.16F : (targetZoom == SHIFT_ZOOM ? 0.04F : 0.08F);
            zoom += (targetZoom - zoom) * smoothing;
            if (Math.abs(zoom - targetZoom) < 0.01F) zoom = targetZoom;
        }
        wasRiding = riding;
    }

    /** DAoT CameraDistanceMixin: dönüşüm sırasında kamera oyuncunun arkasında 4 x (yakınlık - 1) blok daha geri gider. */
    @Nullable
    private static Vec3 zoomedOut(Camera camera, float partialTick, Minecraft mc) {
        float z = Mth.lerp(partialTick, lastZoom, zoom);
        if (z <= 1.01F || mc.level == null || mc.player == null) return null;
        Vec3 pos = camera.getPosition();
        Vec3 forward = look(camera);
        double back = clip(mc.level, pos, forward.scale(-1.0), 4.0 * (z - 1.0F), mc.player);
        return pos.subtract(forward.scale(back));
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
            return detached ? zoomedOut(camera, partialTick, mc) : null;
        }
        Vec3 headOffset = t.clientHeadOffset;
        Vec3 entityPos = t.getPosition(partialTick);
        if (t.isDismounting() && t.instantEject()) return detached ? zoomedOut(camera, partialTick, mc) : null;
        if (!detached) {
            // DAoT TestShifterFirstPersonCameraMixin: başın içinden, biraz önünden bakar
            Vec3 base = headOffset != null ? entityPos.add(headOffset) : entityPos.add(0.0, 4.9, 0.0);
            double yaw = Math.toRadians(Mth.lerp(partialTick, t.yBodyRotO, t.yBodyRot));
            return base.add(-Math.sin(yaw) * 0.9, 0.0, Math.cos(yaw) * 0.9);
        }
        if (waitingAfterTransform) {
            // Dönüşüm sürüyor: kamera başa bağlanmaz, geri açılır (DAoT isShiftZoomActive)
            smoothedId = -1;
            fraction = 1.0F;
            return zoomedOut(camera, partialTick, mc);
        }
        if (headOffset == null) return zoomedOut(camera, partialTick, mc);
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
            // Savaş Çekici: titan kullanıcısı uzaktaki kristalde, kamera kaymadan geçer
            if (t.instantEject()) ejectBlend = target;
        }
        Vec3 pilot = entityPos.add(smoothedOffset).add(0.0, 1.0, 0.0);
        float pilotMax = stableHeight * 0.8F;
        float pilotDesired = Math.min(pilotMax, Math.max(MIN_DISTANCE, pilotMax * fraction));
        // Enseden çıkınca kamera yavaşça oyuncuya kayar, 4 bloğa iner
        Vec3 eye = mc.player.getEyePosition(partialTick);
        float b = ejectBlend;
        Vec3 anchor = pilot.add(eye.subtract(pilot).scale(b));
        float desired = pilotDesired + (MIN_DISTANCE - pilotDesired) * b;
        if (takeoverBlend < 1.0F) {
            // Dönüşüm bitince kamera oyuncudan titanın başına yavaşça kayar
            takeoverBlend += (1.0F - takeoverBlend) * 0.035F;
            if (takeoverBlend > 0.995F) takeoverBlend = 1.0F;
            anchor = eye.add(anchor.subtract(eye).scale(takeoverBlend));
        }
        Vec3 forward = look(camera);
        Vec3 back = forward.scale(-1.0);
        float clamped = (float) clip(mc.level, anchor, back, desired, mc.player);
        if (reset || smoothedBack < 0.0F) {
            if (zoom > 1.25F) {
                smoothedBack = (float) clip(mc.level, anchor, back, 4.0F * zoom, mc.player);
                takeoverGlide = true;
                takeoverBlend = 0.0F;
            } else {
                smoothedBack = clamped;
                takeoverGlide = false;
                takeoverBlend = 1.0F;
            }
        } else {
            smoothedBack += (clamped - smoothedBack) * (takeoverGlide ? 0.035F : 0.12F);
            if (takeoverGlide && Math.abs(clamped - smoothedBack) < 0.25F) takeoverGlide = false;
        }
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
        if (delta == 0.0 || mc.screen != null || mc.options.getCameraType().isFirstPerson() || piloted() == null || shiftZoomActive()) return;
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
