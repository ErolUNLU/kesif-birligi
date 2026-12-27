package com.kesifbirligi;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;

import javax.annotation.Nullable;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * ODM istemci tarafı (DAoT ODMTickHandler + HookLineRenderer + ODMSoundManager + ODMGasHUD'un Forge karşılığı).
 * G / H: sol / sağ kanca, Boşluk: gaz (boost), A / D: kancanın etrafında dönme, iki kez Shift: telleri kilitle.
 */
@Mod.EventBusSubscriber(modid = KesifBirligi.MODID, value = Dist.CLIENT)
public class OdmClient {
    // DAoT ODMConfig varsayılanları
    private static final long DUAL_HOOK_EASE_MS = 2000L, MOMENTUM_PRESERVE_MS = 4500L;
    private static final double BASE_PULL = 0.12, DUAL_PULL_MULT = 2.4, DUAL_BOOST_PULL_MULT = 1.5, ORBIT_PULL_MULT = 1.8;
    private static final double BASE_ORBIT = 0.08, DUAL_ORBIT_MULT = 0.4, UPWARD_LIFT = 0.05, BOOST_PULL_MULT = 1.0, BOOST_ORBIT_MULT = 2.5;
    private static final double BOOST_RAMP = 0.0588, BOOST_DECAY = 0.0125;
    /** İpin dikey çekiş payı, yerçekimi dengesi ve W/S ile yükselme/alçalma gücü. */
    private static final double VERTICAL_PULL = 0.35, GRAVITY_COMP = 0.072, STEER = 0.06;

    private static final HookPoint LEFT = new HookPoint(), RIGHT = new HookPoint();
    private static boolean leftWasLatched, rightWasLatched, wasHooked, wasDual, perching, lastHookSide = true;
    private static long dualStart, lastHookTime;
    private static double boostLevel, upRamp;
    private static int gasTicks;
    private static Vec3 storedMomentum;
    private static boolean boosting;

    // Tel kilitleme (iki kez Shift)
    private static boolean perchLocked, perchLeft, perchRight, wasShift, wasLeftKey, wasRightKey;
    private static long lastShiftTap = -1000L;

    // Sunucuya senkron
    private static int syncCounter;
    private static boolean lastSyncLeft, lastSyncRight, lastSyncBoost;

    // HUD uyarısı
    private static String warning;
    private static long warningEnd;

    /** Diğer oyuncuların kancaları. */
    private static final Map<Integer, Remote> REMOTE = new ConcurrentHashMap<>();

    private static class Remote {
        Net.HookUpdate data;
        Net.HookUpdate prev;
        long leftChanged, rightChanged, lastSync;
    }

    // ---------- Yardımcılar ----------

    private static SoundEvent sound(String name) {
        return Titans.sound(name);
    }

    private static void oneShot(String name, float volume, float pitch) {
        SoundEvent e = sound(name);
        if (e != null) Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(e, pitch, volume));
    }

    private static float odmPitch() {
        return 1.0F;
    }

    private static void warn(String text, int ms) {
        warning = text;
        warningEnd = System.currentTimeMillis() + ms;
    }

    private static Vec3[] legs(Player p, Vec3 pos, double up) {
        float yaw = (float) Math.toRadians(p.getYRot());
        double o = 0.3;
        return new Vec3[]{pos.add(Math.cos(yaw) * o, up, Math.sin(yaw) * o), pos.add(-Math.cos(yaw) * o, up, -Math.sin(yaw) * o)};
    }

    // ---------- Dayanıklılık: dolanma, aşınma, cam ----------

    /** Teller dolandı: kanca tuşuna basarak (basılı tutmak da sayılır) çözülür. */
    private static boolean tangled, wasTanglePress;
    private static int tangleNeed, tangleProgress, wearBoostTicks;

    /** Manevrayı aşındırır (sunucuya da yazar); yaratıcıda aşınmaz. */
    private static void wear(LocalPlayer player, int amount) {
        if (player.isCreative()) return;
        int before = Odm.durability(player);
        if (before <= 0) return;
        int d = Math.max(0, before - amount);
        Odm.setDurability(player, d);
        Net.CHANNEL.sendToServer(new Net.OdmWear(d));
        if (d == 0) warn("✖ Manevran hurda oldu!", 2500);
    }

    /** Dayanıklılık oranı (0-1). */
    private static float durabilityFraction(LocalPlayer player) {
        return Odm.durability(player) / (float) Odm.maxDurability();
    }

    /** Yıprandıkça çok az yavaşlar (en fazla %8). */
    private static double wearSpeedFactor(LocalPlayer player) {
        return 1.0 - 0.08 * (1.0 - durabilityFraction(player));
    }

    /** %50'nin altında kanca atarken teller dolanabilir (%0'a yakın her 4 atıştan biri). */
    private static boolean rollTangle(LocalPlayer player) {
        if (player.isCreative()) return false;
        float f = durabilityFraction(player);
        if (f >= 0.5F) return false;
        double chance = (0.5 - f) / 0.5 * KbConfig.d(KbConfig.TANGLE_CHANCE);
        if (player.getRandom().nextDouble() >= chance) return false;
        tangled = true;
        wasTanglePress = true;
        tangleProgress = 0;
        // Çözme süresi: %50'de 1 saniye, %0'a yakın 5 saniye basılı tutma
        double minT = KbConfig.ticks(KbConfig.UNTANGLE_MIN), maxT = Math.max(minT, KbConfig.ticks(KbConfig.UNTANGLE_MAX));
        tangleNeed = Math.max(1, (int) Math.round(minT + (0.5 - f) / 0.5 * (maxT - minT)));
        stopAllLocal();
        boosting = false;
        clearHooks();
        warningEnd = 0L;
        warn("✖ Manevra dolandı!", 1500);
        return true;
    }

    /** Manevrayla hızlı uçarken önündeki camları kırar (kanca camı kırmaz). */
    private static void breakGlass(LocalPlayer player) {
        Vec3 vel = player.getDeltaMovement();
        if (vel.length() < 0.6) return;
        AABB box = player.getBoundingBox().expandTowards(vel).inflate(0.05);
        java.util.List<Long> hit = new java.util.ArrayList<>();
        for (net.minecraft.core.BlockPos pos : net.minecraft.core.BlockPos.betweenClosed(
                net.minecraft.util.Mth.floor(box.minX), net.minecraft.util.Mth.floor(box.minY), net.minecraft.util.Mth.floor(box.minZ),
                net.minecraft.util.Mth.floor(box.maxX), net.minecraft.util.Mth.floor(box.maxY), net.minecraft.util.Mth.floor(box.maxZ))) {
            if (hit.size() >= 8) break;
            if (Odm.isGlass(player.level().getBlockState(pos))) hit.add(pos.asLong());
        }
        if (hit.isEmpty()) return;
        for (long l : hit) player.level().destroyBlock(net.minecraft.core.BlockPos.of(l), false);
        Net.CHANNEL.sendToServer(new Net.GlassBreak(hit.stream().mapToLong(Long::longValue).toArray()));
        // Camı kırınca biraz yavaşlar
        player.setDeltaMovement(vel.scale(0.75));
        if (storedMomentum != null) storedMomentum = storedMomentum.scale(0.75);
    }

    /** Dişi Titan'ın tel koparması: bu zamana kadar Manevra kullanılamaz. */
    private static long jamUntil;

    public static void jam(int ticks) {
        jamUntil = System.currentTimeMillis() + ticks * 50L;
        warningEnd = 0L;
    }

    public static boolean isHooked() {
        return LEFT.latched() || RIGHT.latched();
    }

    // ---------- Ana döngü ----------

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        tickRemoteSounds(mc);
        tickFov(player);
        if (player == null || mc.isPaused()) return;
        // Kükremeyle donan yerinden kıpırdayamaz, zıplayamaz (havadaysa düşer)
        if (Odm.frozen(player) && !player.isCreative() && !player.isSpectator()) {
            Vec3 v = player.getDeltaMovement();
            player.setDeltaMovement(0.0, Math.min(0.0, v.y), 0.0);
        }

        if (!Odm.wearsGear(player) || player.isSpectator()) {
            boosting = false;
            clearHooks();
            stopAllLocal();
            sync(player);
            return;
        }
        if (player.isPassenger() || Cuffs.isCuffed(player) || Net.CUFFED.contains(player.getUUID()) || Titans.inTitanForm(player)) {
            clearHooks();
            sync(player);
            return;
        }
        // Titanı yenik düşüp yorgun kalan Manevra kullanamaz: takılı teller kopar, kanca atılamaz, gaz verilemez
        boolean jammed = System.currentTimeMillis() < jamUntil;
        if (Odm.exhausted(player) || Odm.frozen(player) || jammed) {
            boolean hadHooks = LEFT.active || RIGHT.active;
            boolean pressing = ClientSetup.LEFT_HOOK.isDown() || ClientSetup.RIGHT_HOOK.isDown();
            if (hadHooks || boosting) stopAllLocal();
            boosting = false;
            clearHooks();
            if ((hadHooks || pressing) && System.currentTimeMillis() > warningEnd) warn(Odm.frozen(player) ? "Kükremeyle donup kaldın!" : jammed ? "Tellerin koparıldı!" : "Çok yorgunsun, Manevra kullanamazsın!", 1500);
            sync(player);
            return;
        }

        // Dolanma: kanca atılamaz, gaz verilemez; kanca tuşuna basmak ve basılı tutmak çözer
        if (tangled) {
            boolean pressing = (ClientSetup.LEFT_HOOK.isDown() || ClientSetup.RIGHT_HOOK.isDown()) && mc.screen == null;
            if (pressing) tangleProgress += wasTanglePress ? 1 : 5;
            wasTanglePress = pressing;
            if (LEFT.active || RIGHT.active || boosting) stopAllLocal();
            boosting = false;
            clearHooks();
            if (tangleProgress >= tangleNeed) {
                tangled = false;
                warningEnd = 0L;
                warn("✔ Dolanma çözüldü", 1500);
            } else if (System.currentTimeMillis() > warningEnd) {
                warn("✖ Manevra dolandı! Kanca tuşuna bas ya da basılı tut §7(%" + (100 * tangleProgress / Math.max(1, tangleNeed)) + ")", 400);
            }
            sync(player);
            return;
        }

        LEFT.updateEntityPosition();
        RIGHT.updateEntityPosition();
        boolean hookedBefore = LEFT.latched() || RIGHT.latched();
        Vec3 vel = player.getDeltaMovement();
        LEFT.playerVelocity = vel;
        RIGHT.playerVelocity = vel;
        Vec3[] leg = legs(player, player.position(), 0.1);

        boolean mainRight = player.getMainArm() == HumanoidArm.RIGHT;
        InteractionHand visualLeft = mainRight ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
        InteractionHand visualRight = mainRight ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND;
        boolean leftGrip = Odm.isGrip(player.getItemInHand(visualLeft));
        boolean rightGrip = Odm.isGrip(player.getItemInHand(visualRight));
        boolean hasGas = Odm.hasGas(player);

        updatePerchLock(mc, player);
        boolean leftHeld = (ClientSetup.LEFT_HOOK.isDown() && mc.screen == null) || perchLeft;
        boolean rightHeld = (ClientSetup.RIGHT_HOOK.isDown() && mc.screen == null) || perchRight;

        handleSide(player, LEFT, leftHeld, leftGrip, hasGas, leg[0], mainRight ? "sol elinde" : "ana elinde");
        handleSide(player, RIGHT, rightHeld, rightGrip, hasGas, leg[1], mainRight ? "ana elinde" : "sol elinde");

        boolean leftLatched = LEFT.latched(), rightLatched = RIGHT.latched();
        if (leftLatched && !leftWasLatched) latchSound();
        if (rightLatched && !rightWasLatched) latchSound();
        leftWasLatched = leftLatched;
        rightWasLatched = rightLatched;
        boolean hooked = leftLatched || rightLatched;

        if (hooked) {
            applyHookMovement(mc, player);
            lastHookTime = System.currentTimeMillis();
        } else {
            if (hookedBefore) lastHookTime = System.currentTimeMillis();
            boosting = false;
            LOCAL_FLIGHT.stop();
            LOCAL_BOOST.stop();
            LOCAL_REEL.stop();
            wasDual = false;
            upRamp = 0;
        }

        if (player.onGround()) {
            boostLevel = 0;
            storedMomentum = null;
            lastHookTime = 0;
        }
        // Kanca bırakıldıktan sonra momentum bir süre korunur
        if (!hooked && !player.onGround() && lastHookTime > 0 && storedMomentum != null) {
            long since = System.currentTimeMillis() - lastHookTime;
            if (since < MOMENTUM_PRESERVE_MS) {
                double blend = Mth.clamp(1.0 - since / (double) MOMENTUM_PRESERVE_MS, 0.0, 1.0);
                Vec3 cur = player.getDeltaMovement();
                player.setDeltaMovement(cur.x + storedMomentum.x * blend * 0.02, cur.y, cur.z + storedMomentum.z * blend * 0.02);
            }
        }
        // Sadece en az bir kanca bir yere takılıyken çarpılan cam kırılır
        if (!player.onGround() && hooked) breakGlass(player);
        wasHooked = hooked;
        sync(player);
    }

    private static void handleSide(LocalPlayer player, HookPoint hook, boolean held, boolean grip, boolean hasGas, Vec3 legPos, String handName) {
        if (held) {
            if (hook.active) return;
            if (!hasGas) {
                warn("✖ Gaz bitti!", 1500);
                return;
            }
            if (Odm.durability(player) <= 0) {
                warn("✖ Manevran hurda! Yenisini yapmalısın.", 1500);
                return;
            }
            HitResult hit = lookTarget(player);
            if (hit == null || hit.getType() == HitResult.Type.MISS) return;
            if (rollTangle(player)) return;
            oneShot("odm.trigger", 0.1F, odmPitch());
            wear(player, 1);
            Vec3 pos = hit.getLocation();
            // Yağmurda üstü açık bloğa saplanan kanca %25 tutmaz, geri sarılır
            if (hit instanceof BlockHitResult bh && player.level().isRainingAt(bh.getBlockPos().relative(bh.getDirection()))
                    && player.getRandom().nextFloat() < KbConfig.f(KbConfig.RAIN_SLIP)) {
                hook.setHook(pos, legPos);
                hook.startRetract(legPos);
                oneShot("odm.retract", 0.7F, odmPitch());
                warn("✖ Kanca kaydı!", 1000);
                return;
            }
            if (hit instanceof EntityHitResult eh) {
                Entity target = eh.getEntity() instanceof TitanPart part ? part.getParent() : eh.getEntity();
                hook.setHookOnEntity(pos, legPos, target);
                blood(player, pos);
            } else {
                hook.setHook(pos, legPos);
                impactParticles(player, pos, hit);
            }
            hook.maxRopeLength = legPos.distanceTo(pos);
        } else if (hook.active && !hook.isRetracting) {
            oneShot("odm.retract", 0.7F, odmPitch());
            hook.startRetract(legPos);
        }
    }

    private static String capitalize(String s) {
        return s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    private static void latchSound() {
        String shoot = lastHookSide ? "odm.hook_shoot_1" : "odm.hook_shoot_2";
        lastHookSide = !lastHookSide;
        oneShot(shoot, 0.3F, odmPitch());
        oneShot("odm.hook_impact", 0.4F, odmPitch());
    }

    /** Bakılan yer: önce canlılar (titanlar dahil), sonra bloklar. Ot ve çiçek gibi geçilebilen bloklar yok sayılır. */
    @Nullable
    private static HitResult lookTarget(LocalPlayer player) {
        Minecraft mc = Minecraft.getInstance();
        Camera camera = mc.gameRenderer.getMainCamera();
        Vec3 eye = camera.isDetached() ? camera.getPosition() : player.getEyePosition();
        Vec3 look = player.getLookAngle();
        Vec3 end = eye.add(look.scale(KbConfig.d(KbConfig.HOOK_RANGE)));
        BlockHitResult block = player.level().clip(new ClipContext(eye, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
        double blockDist = block.getType() == HitResult.Type.MISS ? Double.MAX_VALUE : eye.distanceToSqr(block.getLocation());

        AABB box = player.getBoundingBox().expandTowards(look.scale(KbConfig.d(KbConfig.HOOK_RANGE))).inflate(1.0);
        Entity best = null;
        Vec3 bestPos = null;
        double bestDist = blockDist;
        for (Entity e : player.level().getEntities(player, box, e -> !e.isSpectator() && e.isPickable())) {
            Optional<Vec3> clip = e.getBoundingBox().inflate(0.3).clip(eye, end);
            if (clip.isEmpty()) continue;
            double d = eye.distanceToSqr(clip.get());
            if (d < bestDist) {
                bestDist = d;
                best = e;
                bestPos = clip.get();
            }
        }
        if (best != null) return new EntityHitResult(best, bestPos);
        return block.getType() == HitResult.Type.MISS ? null : block;
    }

    // ---------- Fizik (DAoT applyHookMovement) ----------

    private static void applyHookMovement(Minecraft mc, LocalPlayer player) {
        Vec3 target;
        boolean both = LEFT.latched() && RIGHT.latched();
        if (both) target = LEFT.position.add(RIGHT.position).scale(0.5);
        else if (LEFT.latched()) target = LEFT.position;
        else target = RIGHT.position;

        boolean justReleasedOne = wasDual && !both;
        boolean justStartedDual = !wasDual && both;
        if (justStartedDual) dualStart = System.currentTimeMillis();
        double directness = both ? Math.min(1.0, (System.currentTimeMillis() - dualStart) / (double) DUAL_HOOK_EASE_MS) : 0.0;
        wasDual = both;

        Vec3 pos = player.position();
        Vec3 dir = target.subtract(pos).normalize();
        boolean boostKey = mc.options.keyJump.isDown();
        boolean pressA = mc.options.keyLeft.isDown(), pressD = mc.options.keyRight.isDown();
        boolean orbiting = pressA || pressD;
        upRamp = Math.max(0.0, upRamp - 0.2);
        boostLevel = boostKey ? Math.min(1.0, boostLevel + BOOST_RAMP) : Math.max(0.0, boostLevel - BOOST_DECAY);
        boosting = boostKey && boostLevel > 0.1;

        // Gaz: durup asılı kalırken harcanmaz
        double exit = perching ? 0.3 : 0.08;
        perching = !boostKey && !orbiting && !mc.options.keyUp.isDown() && !mc.options.keyDown.isDown() && !player.onGround() && player.getDeltaMovement().length() < exit;
        if (perching) {
            gasTicks = 0;
        } else if (++gasTicks >= Math.max(1, KbConfig.ticks(KbConfig.GAS_INTERVAL))) {
            gasTicks = 0;
            int cost = boostKey ? KbConfig.i(KbConfig.GAS_BOOST) : KbConfig.i(KbConfig.GAS_NORMAL);
            if (Net.ownBlood(player.getUUID()) == Bloodline.ACKERMAN) cost = (int) Math.ceil(cost * 1.15);
            if (!player.isCreative()) {
                int gas = Math.max(0, Odm.gas(player) - cost);
                Odm.setGas(player, gas);
                Net.CHANNEL.sendToServer(new Net.GasSync(gas));
                if (gas <= 0) {
                    warn("✖ Gaz bitti!", 1500);
                    forceRetract(player);
                    boostLevel = 0;
                    return;
                }
            }
        }

        double orbit = BASE_ORBIT;
        if (both && orbiting) orbit *= 1.5;
        else if (both) orbit *= DUAL_ORBIT_MULT;
        if (boostLevel > 0.01) orbit *= 1.0 + (BOOST_ORBIT_MULT - 1.0) * boostLevel;
        double pull;
        if (orbiting && !both) {
            pull = orbit * ORBIT_PULL_MULT;
        } else {
            pull = BASE_PULL;
            if (both) {
                pull *= DUAL_PULL_MULT;
                if (boostLevel > 0.01) pull *= 1.0 + (DUAL_BOOST_PULL_MULT - 1.0) * boostLevel;
            } else if (boostLevel > 0.01) {
                pull *= 1.0 + (BOOST_PULL_MULT - 1.0) * boostLevel;
            }
        }
        // Ackerman'lar gazla daha hızlı uçar, uyanmışken daha da hızlı
        if (Net.ownBlood(player.getUUID()) == Bloodline.ACKERMAN && boostLevel > 0.01) {
            double bonus = (ClientIdentity.powerActive() ? 0.35 : 0.25) * boostLevel;
            pull *= 1.0 + bonus;
            orbit *= 1.0 + bonus;
        }

        // Yıprandıkça çok az yavaşlar; gazla uçarken saniyede 1 aşınır
        double wearFactor = wearSpeedFactor(player);
        pull *= wearFactor;
        orbit *= wearFactor;
        if (boosting && ++wearBoostTicks >= 20) {
            wearBoostTicks = 0;
            wear(player, 1);
        }

        // Aynı hizada uçuş: ipin dikey çekişi yumuşatılır, yerçekimi dengelenir. W yükseltir, S alçaltır.
        Vec3 cur = player.getDeltaMovement();
        Vec3 pullForce = new Vec3(dir.x * pull, dir.y * pull * VERTICAL_PULL, dir.z * pull);
        double vertical = player.onGround() ? 0.0 : GRAVITY_COMP;
        double steer = STEER * (1.0 + boostLevel);
        if (mc.options.keyUp.isDown()) vertical += steer;
        if (mc.options.keyDown.isDown()) vertical -= steer;
        pullForce = pullForce.add(0, vertical, 0);
        Vec3 orbitForce = Vec3.ZERO;
        if (orbiting) {
            Vec3 right = dir.cross(new Vec3(0, 1, 0)).normalize();
            if (right.lengthSqr() < 0.01) right = dir.cross(new Vec3(1, 0, 0)).normalize();
            if (pressD) orbitForce = right.scale(orbit);
            if (pressA) orbitForce = right.scale(-orbit);
        }

        double drag = 0.98;
        Vec3 next;
        if (justReleasedOne) {
            Vec3 kept = storedMomentum != null ? storedMomentum : cur;
            next = kept.scale(drag).add(pullForce.scale(0.3)).add(orbitForce);
        } else if (justStartedDual) {
            next = cur.scale(drag).add(orbitForce);
        } else if (both && orbiting) {
            next = cur.scale(drag).add(pullForce).add(orbitForce);
        } else if (both) {
            Vec3 normal = cur.scale(drag).add(pullForce);
            double towards = cur.dot(dir);
            Vec3 direct = dir.scale(Math.max(0.0, towards)).scale(drag).add(pullForce);
            next = normal.lerp(direct, directness);
        } else {
            next = cur.scale(drag).add(pullForce).add(orbitForce);
        }
        // Dikey hız sınırlanır ki W/S olmadan hizadan kayılmasın
        if (!mc.options.keyUp.isDown() && !mc.options.keyDown.isDown()) {
            next = new Vec3(next.x, next.y * 0.85, next.z);
        }
        storedMomentum = next;
        player.setDeltaMovement(next);

        if (!player.onGround()) {
            LOCAL_FLIGHT.play("odm.flight", 0.6F, odmPitch());
            if (!perching && actualSpeed(player) > 0.2) LOCAL_REEL.play("odm.reeling", 1.0F, odmPitch() * reelPitch(player));
            else LOCAL_REEL.stop();
        } else {
            LOCAL_FLIGHT.stop();
            LOCAL_REEL.stop();
        }
        if (boosting) {
            LOCAL_BOOST.play("odm.gas_boost", 1.0F, odmPitch());
            boostParticles(player);
        } else {
            LOCAL_BOOST.stop();
        }
    }

    private static double actualSpeed(Entity e) {
        double dx = e.getX() - e.xo, dy = e.getY() - e.yo, dz = e.getZ() - e.zo;
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    private static float reelPitch(Entity e) {
        float share = (float) Math.sqrt(Math.min(1.0, actualSpeed(e) / 1.8));
        return 0.55F + 1.35F * share;
    }

    private static void forceRetract(LocalPlayer player) {
        Vec3[] leg = legs(player, player.position(), 0.1);
        if (LEFT.active && !LEFT.isRetracting) {
            oneShot("odm.retract", 0.7F, odmPitch());
            LEFT.startRetract(leg[0]);
        }
        if (RIGHT.active && !RIGHT.isRetracting) {
            oneShot("odm.retract", 0.7F, odmPitch());
            RIGHT.startRetract(leg[1]);
        }
        LOCAL_FLIGHT.stop();
        LOCAL_BOOST.stop();
        LOCAL_REEL.stop();
    }

    private static void clearHooks() {
        LEFT.release();
        RIGHT.release();
        perchLocked = perchLeft = perchRight = false;
        boostLevel = 0;
        storedMomentum = null;
        gasTicks = 0;
        wasDual = false;
        leftWasLatched = rightWasLatched = false;
    }

    /** İki kez hızlıca Shift: takılı telleri kilitler (tuşu bırakınca da asılı kalırsın). */
    private static void updatePerchLock(Minecraft mc, LocalPlayer player) {
        boolean shift = mc.options.keyShift.isDown() && mc.screen == null;
        boolean leftKey = ClientSetup.LEFT_HOOK.isDown(), rightKey = ClientSetup.RIGHT_HOOK.isDown();
        boolean shiftTap = shift && !wasShift;
        boolean hookTap = (leftKey && !wasLeftKey) || (rightKey && !wasRightKey);
        wasShift = shift;
        wasLeftKey = leftKey;
        wasRightKey = rightKey;
        if (perchLocked) {
            if (shiftTap || hookTap) {
                perchLocked = perchLeft = perchRight = false;
                player.displayClientMessage(Component.literal("§7Teller serbest bırakıldı."), true);
                return;
            }
            perchLeft = perchLeft && LEFT.active && !LEFT.isRetracting;
            perchRight = perchRight && RIGHT.active && !RIGHT.isRetracting;
            perchLocked = perchLeft || perchRight;
            return;
        }
        if (!shiftTap) return;
        long now = player.level().getGameTime();
        if (now - lastShiftTap <= 7L) {
            lastShiftTap = -1000L;
            perchLeft = LEFT.latched();
            perchRight = RIGHT.latched();
            perchLocked = perchLeft || perchRight;
            if (perchLocked) {
                oneShot("odm.trigger", 0.3F, 1.4F);
                player.displayClientMessage(Component.literal("§f🔒 Teller kilitlendi."), true);
            }
        } else {
            lastShiftTap = now;
        }
    }

    private static void sync(LocalPlayer player) {
        if (Minecraft.getInstance().getConnection() == null) return;
        boolean l = LEFT.active, r = RIGHT.active;
        boolean changed = l != lastSyncLeft || r != lastSyncRight || boosting != lastSyncBoost;
        boolean periodic = (l || r || boosting) && ++syncCounter >= 2;
        if (!changed && !periodic) return;
        syncCounter = 0;
        lastSyncLeft = l;
        lastSyncRight = r;
        lastSyncBoost = boosting;
        Vec3 lp = l && LEFT.position != null ? LEFT.position : Vec3.ZERO, ls = l && LEFT.startPosition != null ? LEFT.startPosition : Vec3.ZERO;
        Vec3 rp = r && RIGHT.position != null ? RIGHT.position : Vec3.ZERO, rs = r && RIGHT.startPosition != null ? RIGHT.startPosition : Vec3.ZERO;
        int le = l && LEFT.hookedEntity != null ? LEFT.hookedEntity.getId() : -1;
        int re = r && RIGHT.hookedEntity != null ? RIGHT.hookedEntity.getId() : -1;
        Net.CHANNEL.sendToServer(new Net.HookUpdate(l, l && LEFT.isExtending, l && LEFT.isRetracting, lp.x, lp.y, lp.z, ls.x, ls.y, ls.z,
                r, r && RIGHT.isExtending, r && RIGHT.isRetracting, rp.x, rp.y, rp.z, rs.x, rs.y, rs.z, boosting, le, re));
    }

    // ---------- Parçacıklar ----------

    private static void boostParticles(LocalPlayer player) {
        Vec3 v = player.getDeltaMovement(), p = player.position();
        Vec3 back = v.lengthSqr() > 1.0E-6 ? v.normalize().scale(-1.0) : Vec3.ZERO;
        var r = player.getRandom();
        for (int i = 0; i < 2; i++) {
            player.level().addParticle(ParticleTypes.CLOUD, p.x + back.x * 0.5 + (r.nextDouble() - 0.5) * 0.3, p.y + 0.5 + (r.nextDouble() - 0.5) * 0.3,
                    p.z + back.z * 0.5 + (r.nextDouble() - 0.5) * 0.3, (r.nextDouble() - 0.5) * 0.05, (r.nextDouble() - 0.5) * 0.05, (r.nextDouble() - 0.5) * 0.05);
            player.level().addParticle(ParticleTypes.POOF, p.x + back.x * 0.5 + (r.nextDouble() - 0.5) * 0.4, p.y + 0.5 + (r.nextDouble() - 0.5) * 0.4,
                    p.z + back.z * 0.5 + (r.nextDouble() - 0.5) * 0.4, (r.nextDouble() - 0.5) * 0.03, (r.nextDouble() - 0.5) * 0.03, (r.nextDouble() - 0.5) * 0.03);
        }
    }

    private static void impactParticles(LocalPlayer player, Vec3 pos, HitResult hit) {
        BlockPos bp = hit instanceof BlockHitResult bh ? bh.getBlockPos() : BlockPos.containing(pos);
        BlockState state = player.level().getBlockState(bp);
        if (state.isAir()) return;
        var r = player.getRandom();
        for (int i = 0; i < 10; i++) {
            player.level().addParticle(new BlockParticleOption(ParticleTypes.BLOCK, state), pos.x + (r.nextDouble() - 0.5) * 0.4,
                    pos.y + (r.nextDouble() - 0.5) * 0.4, pos.z + (r.nextDouble() - 0.5) * 0.4,
                    (r.nextDouble() - 0.5) * 0.3, r.nextDouble() * 0.3, (r.nextDouble() - 0.5) * 0.3);
        }
    }

    private static void blood(LocalPlayer player, Vec3 pos) {
        var r = player.getRandom();
        BlockState red = Blocks.REDSTONE_BLOCK.defaultBlockState();
        for (int i = 0; i < 10; i++) {
            player.level().addParticle(new BlockParticleOption(ParticleTypes.BLOCK, red), pos.x + (r.nextDouble() - 0.5) * 0.4,
                    pos.y + (r.nextDouble() - 0.5) * 0.4, pos.z + (r.nextDouble() - 0.5) * 0.4,
                    (r.nextDouble() - 0.5) * 0.3, r.nextDouble() * 0.3, (r.nextDouble() - 0.5) * 0.3);
        }
    }

    // ---------- Diğer oyuncular ----------

    public static void remoteSync(Net.HookSync m) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null && m.playerId() == mc.player.getId()) return;
        Remote r = REMOTE.computeIfAbsent(m.playerId(), k -> new Remote());
        long now = System.currentTimeMillis();
        Net.HookUpdate d = m.data(), old = r.data;
        if (old == null || old.leftActive() != d.leftActive() || old.leftExtending() != d.leftExtending() || old.leftRetracting() != d.leftRetracting()) {
            r.leftChanged = now;
        }
        if (old == null || old.rightActive() != d.rightActive() || old.rightExtending() != d.rightExtending() || old.rightRetracting() != d.rightRetracting()) {
            r.rightChanged = now;
        }
        r.data = d;
        r.lastSync = now;
    }

    private static Vec3 remotePos(boolean active, boolean ext, boolean ret, Vec3 pos, Vec3 start, long changed) {
        if (ret) return pos.lerp(start, Math.min(1.0F, (System.currentTimeMillis() - changed) / (float) HookPoint.RETRACT_MS));
        if (ext) return start.lerp(pos, Math.min(1.0F, (System.currentTimeMillis() - changed) / (float) HookPoint.SHOOT_MS));
        return pos;
    }

    private static float remoteProgress(boolean ext, long changed) {
        float p = (System.currentTimeMillis() - changed) / (float) (ext ? HookPoint.SHOOT_MS : HookPoint.RETRACT_MS);
        return Math.min(1.0F, p);
    }

    @SubscribeEvent
    public static void logout(ClientPlayerNetworkEvent.LoggingOut event) {
        KbConfig.clearSynced();
        REMOTE.clear();
        clearHooks();
        stopAllLocal();
        REMOTE_SLOTS.values().forEach(arr -> {
            for (LoopSlot s : arr) s.stopNow();
        });
        REMOTE_SLOTS.clear();
    }

    // ---------- Sesler ----------

    /** Sönerek açılıp kapanan sürekli ses (DAoT FadingLoopSound). */
    private static class Loop extends AbstractTickableSoundInstance {
        private final Entity entity;
        private final float fullVolume;
        private float targetPitch;
        private boolean fading;

        Loop(SoundEvent event, @Nullable Entity entity, float volume, float pitch) {
            super(event, SoundSource.PLAYERS, SoundInstance.createUnseededRandom());
            this.entity = entity;
            this.fullVolume = volume;
            this.targetPitch = pitch;
            this.looping = true;
            this.delay = 0;
            this.volume = 0.01F;
            this.pitch = pitch;
            if (entity == null) {
                this.relative = true;
                this.attenuation = Attenuation.NONE;
            } else {
                this.x = entity.getX();
                this.y = entity.getY();
                this.z = entity.getZ();
            }
        }

        @Override
        public void tick() {
            if (entity != null) {
                if (entity.isRemoved()) {
                    stop();
                    return;
                }
                x = entity.getX();
                y = entity.getY();
                z = entity.getZ();
            }
            pitch += (targetPitch - pitch) * 0.3F;
            if (fading) {
                volume -= fullVolume * 0.05F;
                if (volume <= 0.01F) stop();
            } else {
                volume = Math.min(fullVolume, volume + fullVolume * 0.1F);
            }
        }

        void fade() {
            fading = true;
        }

        void resume(float pitch) {
            fading = false;
            targetPitch = pitch;
        }

        void stopNow() {
            stop();
        }
    }

    /** Tek bir sürekli sesin yöneticisi. */
    private static class LoopSlot {
        @Nullable private final Entity entity;
        private Loop current;

        LoopSlot(@Nullable Entity entity) {
            this.entity = entity;
        }

        void play(String name, float volume, float pitch) {
            Minecraft mc = Minecraft.getInstance();
            if (current != null && !current.isStopped() && mc.getSoundManager().isActive(current)) {
                current.resume(pitch);
                return;
            }
            SoundEvent e = sound(name);
            if (e == null) return;
            current = new Loop(e, entity, volume, pitch);
            mc.getSoundManager().play(current);
        }

        void stop() {
            if (current != null && !current.isStopped()) current.fade();
        }

        void stopNow() {
            if (current != null && !current.isStopped()) current.stopNow();
            current = null;
        }
    }

    private static final LoopSlot LOCAL_FLIGHT = new LoopSlot(null), LOCAL_BOOST = new LoopSlot(null), LOCAL_REEL = new LoopSlot(null);
    private static final Map<Integer, LoopSlot[]> REMOTE_SLOTS = new HashMap<>();

    private static void stopAllLocal() {
        LOCAL_FLIGHT.stopNow();
        LOCAL_BOOST.stopNow();
        LOCAL_REEL.stopNow();
    }

    /** Diğer oyuncuların ODM sesleri: kanca atma, takılma, geri sarma, uçuş ve gaz. */
    private static void tickRemoteSounds(Minecraft mc) {
        if (mc.level == null || mc.player == null) return;
        Set<Integer> alive = new HashSet<>();
        for (Map.Entry<Integer, Remote> entry : REMOTE.entrySet()) {
            Entity e = mc.level.getEntity(entry.getKey());
            Remote r = entry.getValue();
            if (e == null || r.data == null || System.currentTimeMillis() - r.lastSync > 2000L) continue;
            alive.add(entry.getKey());
            Net.HookUpdate d = r.data, p = r.prev;
            double dist = mc.player.distanceTo(e);
            if (dist < 80.0) {
                if (d.leftActive() && d.leftExtending() && (p == null || !p.leftActive())) remoteOneShot(e, "odm.trigger", 0.1F);
                if (d.rightActive() && d.rightExtending() && (p == null || !p.rightActive())) remoteOneShot(e, "odm.trigger", 0.1F);
                if (p != null && d.leftActive() && !d.leftExtending() && !d.leftRetracting() && p.leftExtending()) {
                    remoteOneShot(e, "odm.hook_shoot_1", 0.3F);
                    remoteOneShot(e, "odm.hook_impact", 0.4F);
                }
                if (p != null && d.rightActive() && !d.rightExtending() && !d.rightRetracting() && p.rightExtending()) {
                    remoteOneShot(e, "odm.hook_shoot_2", 0.3F);
                    remoteOneShot(e, "odm.hook_impact", 0.4F);
                }
                if (d.leftRetracting() && (p == null || !p.leftRetracting())) remoteOneShot(e, "odm.retract", 0.7F);
                if (d.rightRetracting() && (p == null || !p.rightRetracting())) remoteOneShot(e, "odm.retract", 0.7F);
            }
            r.prev = d;
            LoopSlot[] slots = REMOTE_SLOTS.computeIfAbsent(entry.getKey(), k -> new LoopSlot[]{new LoopSlot(e), new LoopSlot(e)});
            boolean latched = (d.leftActive() && !d.leftExtending() && !d.leftRetracting()) || (d.rightActive() && !d.rightExtending() && !d.rightRetracting());
            if (latched && !e.onGround()) slots[0].play("odm.flight", 0.6F, 1.0F);
            else slots[0].stop();
            if (latched && d.boosting()) slots[1].play("odm.gas_boost", 1.0F, 1.0F);
            else slots[1].stop();
        }
        REMOTE_SLOTS.entrySet().removeIf(e -> {
            if (alive.contains(e.getKey())) return false;
            for (LoopSlot s : e.getValue()) s.stopNow();
            return true;
        });
    }

    private static void remoteOneShot(Entity e, String name, float volume) {
        SoundEvent s = sound(name);
        if (s != null && e.level() != null) e.level().playLocalSound(e.getX(), e.getY(), e.getZ(), s, SoundSource.PLAYERS, volume * 5.0F, 1.0F, false);
    }

    // ---------- Teller (DAoT HookLineRenderer) ----------

    private static final int SEGMENTS = 30;
    private static final float THICKNESS = 0.03F;
    private static final int[] HOOK_COLOR = {78, 80, 86};
    private static final Vec3 LIGHT = new Vec3(0.3, 1.0, 0.5).normalize();
    private static final double[][][] HOOK_SHAPE = {
            {{-0.005, -0.035}, {-0.005, 0.035}, {0.09, 0.0}, {0.09, 0.0}},
            {{-0.2, -0.014}, {-0.2, 0.014}, {-0.005, 0.014}, {-0.005, -0.014}},
            {{-0.23, -0.025}, {-0.23, 0.025}, {-0.2, 0.025}, {-0.2, -0.025}},
            {{-0.005, 0.02}, {-0.11, 0.08}, {-0.125, 0.075}, {-0.03, 0.012}},
            {{-0.005, -0.02}, {-0.11, -0.08}, {-0.125, -0.075}, {-0.03, -0.012}}};

    @SubscribeEvent
    public static void renderWires(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) return;
        PoseStack pose = event.getPoseStack();
        Vec3 cam = event.getCamera().getPosition();
        float pt = event.getPartialTick();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        VertexConsumer vc = buffers.getBuffer(RenderType.debugQuads());
        Matrix4f m = pose.last().pose();
        RenderSystem.enableDepthTest();

        LocalPlayer player = mc.player;
        Vec3[] leg = legs(player, player.getPosition(pt), 0.6);
        drawHook(vc, m, LEFT, leg[0], cam);
        drawHook(vc, m, RIGHT, leg[1], cam);

        for (Map.Entry<Integer, Remote> entry : REMOTE.entrySet()) {
            Remote r = entry.getValue();
            if (r.data == null || System.currentTimeMillis() - r.lastSync > 2000L) continue;
            if (!(mc.level.getEntity(entry.getKey()) instanceof Player other) || other == player) continue;
            Net.HookUpdate d = r.data;
            Vec3[] ol = legs(other, other.getPosition(pt), 0.6);
            if (d.leftActive()) {
                Vec3 pos = new Vec3(d.lx(), d.ly(), d.lz()), start = new Vec3(d.lsx(), d.lsy(), d.lsz());
                drawRemote(vc, m, ol[0], remotePos(true, d.leftExtending(), d.leftRetracting(), pos, start, r.leftChanged),
                        d.leftExtending() || d.leftRetracting(), remoteProgress(d.leftExtending(), r.leftChanged), cam);
            }
            if (d.rightActive()) {
                Vec3 pos = new Vec3(d.rx(), d.ry(), d.rz()), start = new Vec3(d.rsx(), d.rsy(), d.rsz());
                drawRemote(vc, m, ol[1], remotePos(true, d.rightExtending(), d.rightRetracting(), pos, start, r.rightChanged),
                        d.rightExtending() || d.rightRetracting(), remoteProgress(d.rightExtending(), r.rightChanged), cam);
            }
        }
        buffers.endBatch(RenderType.debugQuads());
    }

    private static void drawHook(VertexConsumer vc, Matrix4f m, HookPoint hook, Vec3 from, Vec3 cam) {
        if (!hook.active || hook.position == null) return;
        Vec3 end = hook.currentPosition();
        if (!hook.active) return;
        if (hook.isExtending) zigzag(vc, m, from, end, cam, hook.extensionProgress());
        else if (hook.isRetracting) zigzag(vc, m, from, end, cam, hook.retractionProgress());
        else straight(vc, m, from, end, cam);
    }

    private static void drawRemote(VertexConsumer vc, Matrix4f m, Vec3 from, Vec3 end, boolean moving, float progress, Vec3 cam) {
        if (moving) zigzag(vc, m, from, end, cam, progress);
        else straight(vc, m, from, end, cam);
    }

    private static Vec3 aim(Vec3 from, Vec3 end) {
        Vec3 a = end.subtract(from);
        return a.lengthSqr() < 1.0E-4 ? new Vec3(0, 0, 1) : a.normalize();
    }

    private static void straight(VertexConsumer vc, Matrix4f m, Vec3 from, Vec3 end, Vec3 cam) {
        Vec3 aim = aim(from, end);
        Vec3 back = end.subtract(aim.scale(0.22));
        Vec3 s = from.subtract(cam), e = back.subtract(cam);
        Vec3[] pts = new Vec3[SEGMENTS + 1];
        for (int i = 0; i <= SEGMENTS; i++) pts[i] = s.add(e.subtract(s).scale(i / (double) SEGMENTS));
        ribbon(vc, m, pts);
        hookHead(vc, m, end.subtract(cam), aim);
    }

    /** Atılırken ve geri sarılırken tel zikzak çizer (DAoT). */
    private static void zigzag(VertexConsumer vc, Matrix4f m, Vec3 from, Vec3 end, Vec3 cam, float progress) {
        double dist = from.distanceTo(end);
        if (dist < 0.1) return;
        Vec3 dir = end.subtract(from).normalize();
        Vec3 perp = dir.cross(new Vec3(0, 1, 0)).normalize();
        if (perp.lengthSqr() < 0.01) perp = dir.cross(new Vec3(1, 0, 0)).normalize();
        double freq = dist <= 65.0 ? 4.0 * (dist / 15.0) : 17.333 / Math.pow(2.0, Math.ceil((dist - 65.0) / 65.0));
        Vec3 s = from.subtract(cam), e = end.subtract(cam);
        Vec3[] pts = new Vec3[SEGMENTS + 1];
        pts[0] = s;
        for (int i = 1; i <= SEGMENTS; i++) {
            double t = i / (double) SEGMENTS;
            double wave = Math.sin(t * Math.PI * freq * 2.0) * 0.3 * (1.0 - progress);
            pts[i] = s.add(e.subtract(s).scale(t)).add(perp.scale(wave));
        }
        ribbon(vc, m, pts);
    }

    private static void ribbon(VertexConsumer vc, Matrix4f m, Vec3[] pts) {
        float half = THICKNESS / 2.0F;
        for (int i = 0; i < pts.length - 1; i++) {
            Vec3 p1 = pts[i], p2 = pts[i + 1];
            Vec3 dir = p2.subtract(p1);
            if (dir.lengthSqr() < 1.0E-4) continue;
            dir = dir.normalize();
            Vec3 toCam = p1.add(p2).scale(-0.5);
            Vec3 perp = dir.cross(toCam);
            if (perp.lengthSqr() < 1.0E-4) perp = dir.cross(new Vec3(0, 1, 0));
            perp = perp.normalize().scale(half);
            quad(vc, m, p1.add(perp), p1.subtract(perp), p2.subtract(perp), p2.add(perp), 0, 0, 0);
        }
    }

    private static void hookHead(VertexConsumer vc, Matrix4f m, Vec3 o, Vec3 aim) {
        Vec3 side = aim.cross(new Vec3(0, 1, 0));
        if (side.lengthSqr() < 1.0E-4) side = aim.cross(new Vec3(1, 0, 0));
        side = side.normalize();
        Vec3 up = side.cross(aim).normalize();
        for (Vec3 out : new Vec3[]{side, up}) {
            for (double[][] q : HOOK_SHAPE) {
                Vec3[] p = new Vec3[4];
                for (int i = 0; i < 4; i++) p[i] = o.add(aim.scale(q[i][0])).add(out.scale(q[i][1]));
                Vec3 n = p[1].subtract(p[0]).cross(p[2].subtract(p[0]));
                if (n.lengthSqr() < 1.0E-12) n = p[2].subtract(p[0]).cross(p[3].subtract(p[0]));
                double light = n.lengthSqr() < 1.0E-12 ? 0.7 : 0.55 + 0.45 * Math.abs(n.normalize().dot(LIGHT));
                quad(vc, m, p[0], p[1], p[2], p[3], (int) (HOOK_COLOR[0] * light), (int) (HOOK_COLOR[1] * light), (int) (HOOK_COLOR[2] * light));
            }
        }
    }

    /** İki yüzlü dörtgen (arkadan bakınca da görünsün). */
    private static void quad(VertexConsumer vc, Matrix4f m, Vec3 a, Vec3 b, Vec3 c, Vec3 d, int r, int g, int bl) {
        for (Vec3 v : new Vec3[]{a, b, c, d}) vc.vertex(m, (float) v.x, (float) v.y, (float) v.z).color(r, g, bl, 255).endVertex();
        for (Vec3 v : new Vec3[]{d, c, b, a}) vc.vertex(m, (float) v.x, (float) v.y, (float) v.z).color(r, g, bl, 255).endVertex();
    }

    // ---------- Gaz göstergesi (DAoT ODMGasHUD) ----------

    private static final net.minecraft.resources.ResourceLocation XP_ICONS = new net.minecraft.resources.ResourceLocation("textures/gui/icons.png");
    private static final net.minecraft.resources.ResourceLocation GAS_FILL = new net.minecraft.resources.ResourceLocation(KesifBirligi.MODID, "textures/gui/hud/xp_bar_tan.png");
    private static final net.minecraft.resources.ResourceLocation GAS_ICON = new net.minecraft.resources.ResourceLocation(KesifBirligi.MODID, "textures/gui/hud/gashudicon.png");

    /** DAoT FancyBar.barRowY: hayatta kalmada kalp ve zırh sıralarının üstü, yaratıcıda hotbar'ın üstü. */
    private static int barRowY(Minecraft mc, int bottom) {
        if (mc.gameMode == null || !mc.gameMode.canHurtPlayer()) return bottom - 31;
        LocalPlayer p = mc.player;
        float maxHealth = Math.max((float) p.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH), p.getHealth());
        int absorption = Mth.ceil(p.getAbsorptionAmount());
        int rows = Mth.ceil((maxHealth + absorption) / 2.0F / 10.0F);
        int rowHeight = Math.max(10 - (rows - 2), 3);
        int lift = Math.max(rows - 1, 0) * rowHeight;
        if (p.getArmorValue() > 0) lift += 10;
        return bottom - 47 - lift;
    }

    @SubscribeEvent
    public static void hud(RenderGuiOverlayEvent.Post event) {
        if (event.getOverlay() != VanillaGuiOverlay.HOTBAR.type()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.hideGui || !Odm.wearsGear(mc.player)) return;
        GuiGraphics g = event.getGuiGraphics();
        int w = g.guiWidth(), h = g.guiHeight();
        if (warning != null && System.currentTimeMillis() < warningEnd) {
            Component text = Component.literal("§c§l" + warning);
            g.drawString(mc.font, text, (w - mc.font.width(text)) / 2, h - 62, 0xFF5555, true);
        } else {
            warning = null;
        }
        // DAoT FancyBar: XP barı zemini, ten rengi dolgu, yanında gaz ikonu; kalplerin üstünde, solda
        int gas = Odm.gas(mc.player);
        float ratio = gas / (float) Odm.maxGas();
        int barW = 72, x = w / 2 - 91, y = barRowY(mc, h);
        // Ackerman barıyla çakışmasın: üst üste gelirse onun üstüne çık
        if (ClientIdentity.ackermanBarVisible() && x + barW > w / 2 - 45 && y + 5 > h - 80 && y < h - 61) y = h - 88;
        RenderSystem.enableBlend();
        int left = barW / 2, rightU = 182 - (barW - left);
        g.blit(XP_ICONS, x, y, 0, 64, left, 5, 256, 256);
        g.blit(XP_ICONS, x + left, y, rightU, 64, barW - left, 5, 256, 256);
        int fill = Math.round(barW * Math.max(0.0F, Math.min(1.0F, ratio)));
        if (fill > 0) {
            int lw = Math.min(fill, left);
            g.blit(GAS_FILL, x, y, 0, 0, lw, 5, 182, 5);
            if (fill > left) g.blit(GAS_FILL, x + left, y, rightU, 0, fill - left, 5, 182, 5);
        }
        g.blit(GAS_ICON, x + barW + 2, y - 2, 0, 0, 7, 10, 7, 10);
        RenderSystem.disableBlend();
        Component l = Component.literal("§f§l⋘ "), r = Component.literal(" §f§l⋙");
        if (LEFT.active) g.drawString(mc.font, l, x - 4 - mc.font.width(l), y - 1, 0xFFFFFF, true);
        if (RIGHT.active) g.drawString(mc.font, r, x + barW + 13, y - 1, 0xFFFFFF, true);
    }

    // ---------- Bıçak uyarısı ----------

    /** Kabzada bıçak yokken vurunca uyarır (eskiden 3 saniyede bir sürekli çıkıyordu). */
    @SubscribeEvent
    public static void emptyGripAttack(net.minecraftforge.client.event.InputEvent.InteractionKeyMappingTriggered event) {
        if (!event.isAttack()) return;
        LocalPlayer p = Minecraft.getInstance().player;
        if (p == null || p.getVehicle() instanceof ShifterTitan) return;
        net.minecraft.world.item.ItemStack stack = p.getItemInHand(event.getHand());
        if (stack.getItem() instanceof BladeItem && !BladeItem.isLoaded(stack)
                && BladeItem.visualState(stack, p.level().getGameTime()) == BladeItem.State.EMPTY) {
            p.displayClientMessage(Keys.line("§7Bıçak takılı değil. Takmak için: ", Keys.RELOAD, ""), true);
        }
    }

    // ---------- Boost FOV efekti (DAoT BoostFovHandler) ----------

    private static final float FOV_BOOST_AMOUNT = 20.0F, FOV_CHANGE_SPEED = 0.15F;
    private static float fov, prevFov;

    private static void tickFov(@javax.annotation.Nullable LocalPlayer player) {
        prevFov = fov;
        float target = 0.0F;
        if (player != null && Odm.wearsGear(player) && (LEFT.latched() || RIGHT.latched())
                && Minecraft.getInstance().options.keyJump.isDown()) {
            target = FOV_BOOST_AMOUNT;
        }
        fov += (target - fov) * FOV_CHANGE_SPEED;
        if (Math.abs(fov) < 0.01F) fov = 0.0F;
    }

    @SubscribeEvent
    public static void computeFov(net.minecraftforge.client.event.ViewportEvent.ComputeFov event) {
        if (!event.usedConfiguredFov() || (fov == 0.0F && prevFov == 0.0F)) return;
        event.setFOV(event.getFOV() + Mth.lerp((float) event.getPartialTick(), prevFov, fov));
    }
}
