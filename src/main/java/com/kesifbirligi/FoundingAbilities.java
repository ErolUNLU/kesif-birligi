package com.kesifbirligi;

import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.entity.PartEntity;

import java.util.UUID;

/**
 * Spring DAoT eklentisi FoundingColossalAbilities: Kurucu II ve Ymir'in Muazzam yetenekleri.
 * 4 buhar (15 sn, 35 sn bekleme), 5 dev tekme (4,5 sn, vuruş 3. saniyede, 6,5 sn bekleme), 6 patlama (35 sn bekleme),
 * 8 cehennem sıcağı (aç/kapa).
 */
final class FoundingAbilities {
    static final int STEAM_TICKS = 300, KICK_TICKS = 90, KICK_EFFECT_TICK = 60;

    private int steamAnimationTicks, steamCooldown, kickAnimationTicks, kickCooldown, blastCooldown;
    private boolean kickEffectTriggered, infernalHeatActive;
    private int infernalHeatTicksElapsed;
    /** Kükreme animasyonu (3 sn) sürüyor: buhar, cehennem sıcağı ve patlama başlarken. */
    static final int ROAR_ANIM_TICKS = 60;
    private int roarTicks;

    /** true: yuva bu yeteneklerden biri (titan meşgulken de yutulur). */
    boolean trigger(ShifterTitan titan, int slot) {
        if (titan.isDefeated() || titan.isTransforming() || titan.isDismounting()) {
            return slot == 4 || slot == 5 || slot == 6 || slot == 8;
        }
        switch (slot) {
            case 4 -> triggerSteam(titan);
            case 5 -> triggerKick();
            case 6 -> triggerBlast(titan);
            case 8 -> triggerInfernalHeat(titan);
            default -> {
                return false;
            }
        }
        return true;
    }

    /** Titan yokken de bekleme süreleri işler (başka gücün yetenekleri oyuncuya bağlı). */
    void tickCooldowns() {
        if (steamCooldown > 0) steamCooldown--;
        if (kickCooldown > 0) kickCooldown--;
        if (blastCooldown > 0) blastCooldown--;
    }

    /** Yeni bedende süren animasyonlar ve cehennem sıcağı sıfırlanır (bekleme süreleri kalır). */
    void resetBody() {
        steamAnimationTicks = 0;
        kickAnimationTicks = 0;
        infernalHeatActive = false;
        infernalHeatTicksElapsed = 0;
        roarTicks = 0;
    }

    void tick(ShifterTitan titan) {
        if (roarTicks > 0) roarTicks--;
        tickCooldowns();
        if (steamAnimationTicks > 0) {
            steamAnimationTicks--;
            if (STEAM_TICKS - steamAnimationTicks >= 50) performSteamEffect(titan, false);
        }
        if (infernalHeatActive) {
            if (titan.isTransforming() || titan.isDismounting() || titan.isDefeated()) {
                infernalHeatActive = false;
                infernalHeatTicksElapsed = 0;
            } else if (++infernalHeatTicksElapsed >= 50) {
                performSteamEffect(titan, true);
            }
        } else if (infernalHeatTicksElapsed != 0) {
            infernalHeatTicksElapsed = 0;
        }
        if (kickAnimationTicks > 0) {
            kickAnimationTicks--;
            if (!kickEffectTriggered && KICK_TICKS - kickAnimationTicks >= KICK_EFFECT_TICK) {
                performKick(titan);
                kickEffectTriggered = true;
            }
        }
    }

    // ---------- Ekran için ----------

    int steamCooldown() {
        return steamCooldown;
    }

    int kickCooldown() {
        return kickCooldown;
    }

    int blastCooldown() {
        return blastCooldown;
    }

    boolean steaming() {
        return steamAnimationTicks > 0;
    }

    boolean kicking() {
        return kickAnimationTicks > 0;
    }

    boolean heatActive() {
        return infernalHeatActive;
    }

    boolean roaring() {
        return roarTicks > 0;
    }

    // ---------- Tetikleme ----------

    private void triggerSteam(ShifterTitan titan) {
        if (steamCooldown > 0 || steamAnimationTicks > 0 || infernalHeatActive || kickAnimationTicks > 0) return;
        steamAnimationTicks = STEAM_TICKS;
        steamCooldown = cdSteam();
        playVentRoar(titan);
    }

    private void triggerKick() {
        if (kickCooldown > 0 || kickAnimationTicks > 0 || steamAnimationTicks > 0 || infernalHeatActive) return;
        kickAnimationTicks = KICK_TICKS;
        kickCooldown = cdKick();
        kickEffectTriggered = false;
    }

    private void triggerInfernalHeat(ShifterTitan titan) {
        if (infernalHeatActive) {
            infernalHeatActive = false;
            return;
        }
        if (steamAnimationTicks > 0 || kickAnimationTicks > 0) return;
        infernalHeatActive = true;
        infernalHeatTicksElapsed = 0;
        playVentRoar(titan);
    }

    private void triggerBlast(ShifterTitan titan) {
        if (blastCooldown > 0 || steamAnimationTicks > 0 || kickAnimationTicks > 0) return;
        blastCooldown = cdBlast();
        playVentRoar(titan);
        performColossalBlast(titan);
    }

    /** Saldırı Titanı kükremesi, çok kalın; eklentideki gibi başın önünde (8 blok ileri, 56 yukarı) kükreme efekti. */
    private void playVentRoar(ShifterTitan titan) {
        roarTicks = ROAR_ANIM_TICKS;
        titan.level().playSound(null, titan.getX(), titan.getY() + 30.0, titan.getZ(), Titans.sound("shifter.attack_roar"),
                SoundSource.HOSTILE, 10.0F, 0.2F);
        double yaw = Math.toRadians(titan.getYRot());
        AaaFx.play(titan.level(), "roar", titan.getX() - Math.sin(yaw) * 8.0, titan.getY() + 56.0, titan.getZ() + Math.cos(yaw) * 8.0, 1.5F);
    }

    // ---------- Etkiler ----------

    private static void send(ServerLevel sl, ParticleOptions type, double x, double y, double z, double vx, double vy, double vz) {
        sl.sendParticles(type, x, y, z, 0, vx, vy, vz, 1.0);
    }

    private void performSteamEffect(ShifterTitan titan, boolean withFire) {
        if (!(titan.level() instanceof ServerLevel sl)) return;
        RandomSource r = titan.getRandom();
        for (int i = 0; i < 150; i++) {
            double angle = r.nextDouble() * Math.PI * 2.0, dist = r.nextDouble() * 5.0;
            double y = titan.getY() + 5.0 + r.nextDouble() * 55.0, speed = 0.8 + r.nextDouble() * 1.5;
            send(sl, withFire && r.nextFloat() < 0.5F ? ParticleTypes.FLAME : ParticleTypes.CLOUD,
                    titan.getX() + Math.cos(angle) * dist, y, titan.getZ() + Math.sin(angle) * dist,
                    Math.cos(angle) * speed, (r.nextDouble() - 0.3) * 0.5, Math.sin(angle) * speed);
        }
        for (int i = 0; i < 100; i++) {
            double angle = r.nextDouble() * Math.PI * 2.0, dist = r.nextDouble() * 3.0;
            double y = titan.getY() + r.nextDouble() * 60.0, speed = 1.0 + r.nextDouble() * 2.0;
            send(sl, withFire && r.nextFloat() < 0.5F ? ParticleTypes.LAVA : ParticleTypes.SMOKE,
                    titan.getX() + Math.cos(angle) * dist, y, titan.getZ() + Math.sin(angle) * dist,
                    Math.cos(angle) * speed, (r.nextDouble() - 0.2) * 0.3, Math.sin(angle) * speed);
        }
        for (int i = 0; i < 80; i++) {
            double angle = r.nextDouble() * Math.PI * 2.0, dist = r.nextDouble() * 4.0;
            double y = titan.getY() + 10.0 + r.nextDouble() * 50.0, speed = 1.2 + r.nextDouble() * 1.8;
            send(sl, ParticleTypes.FLAME, titan.getX() + Math.cos(angle) * dist, y, titan.getZ() + Math.sin(angle) * dist,
                    Math.cos(angle) * speed, (r.nextDouble() - 0.1) * 0.4, Math.sin(angle) * speed);
        }
        for (int i = 0; i < 60; i++) {
            double angle = r.nextDouble() * Math.PI * 2.0, dist = 3.0 + r.nextDouble() * 5.0;
            double y = titan.getY() + 1.0 + r.nextDouble() * 3.0, speed = 1.5 + r.nextDouble() * 2.0;
            send(sl, withFire && r.nextFloat() < 0.5F ? ParticleTypes.LAVA : ParticleTypes.LARGE_SMOKE,
                    titan.getX() + Math.cos(angle) * dist, y, titan.getZ() + Math.sin(angle) * dist,
                    Math.cos(angle) * speed, 0.1 + r.nextDouble() * 0.3, Math.sin(angle) * speed);
        }
        if (titan.tickCount % 5 == 0) {
            titan.level().playSound(null, titan.getX(), titan.getY() + 30.0, titan.getZ(), SoundEvents.FIRE_EXTINGUISH,
                    SoundSource.HOSTILE, 8.0F, 0.2F);
        }
        AABB area = titan.getBoundingBox().inflate(KbConfig.d(KbConfig.STEAM_PUSH));
        for (Entity e : sl.getEntities(titan, area)) {
            if (shouldSkip(titan, e)) continue;
            if (withFire && e.distanceTo(titan) <= 100.0F) e.setRemainingFireTicks(Math.max(e.getRemainingFireTicks(), 80));
            boolean titanLike = e instanceof PureTitan || e instanceof ShifterTitan;
            Vec3 to = e.position().subtract(titan.position());
            double distance = to.length();
            if (!titanLike || distance < 5.0 || distance > KbConfig.d(KbConfig.STEAM_PUSH)) continue;
            double intensity = 1.0 - distance / KbConfig.d(KbConfig.STEAM_PUSH);
            Vec3 dir = new Vec3(to.x, 0.0, to.z).normalize();
            double strength = 0.5 + intensity * intensity;
            applyKnockback(e, dir.scale(strength).add(0.0, 0.05 * intensity, 0.0));
            if (e instanceof ShifterTitan st) st.hurt(titan.damageSources().generic(), 0.1F);
        }
    }

    private void performKick(ShifterTitan titan) {
        if (!(titan.level() instanceof ServerLevel sl)) return;
        double yaw = Math.toRadians(titan.getYRot());
        double fx = -Math.sin(yaw), fz = Math.cos(yaw);
        double radius = 70.0;
        AABB area = new AABB(titan.getX() - radius, titan.getY(), titan.getZ() - radius,
                titan.getX() + radius, titan.getY() + 30.0, titan.getZ() + radius);
        for (LivingEntity target : sl.getEntitiesOfClass(LivingEntity.class, area)) {
            if (shouldSkip(titan, target)) continue;
            Vec3 to = target.position().subtract(titan.position());
            if (to.normalize().dot(new Vec3(fx, 0.0, fz)) <= 0.0 || to.length() >= 70.0) continue;
            if (target instanceof PureTitan) {
                applyKnockback(target, to.normalize().multiply(100.0, 60.0, 100.0));
                continue;
            }
            boolean shifter = target instanceof ShifterTitan;
            target.hurt(titan.damageSources().mobAttack(titan), shifter ? 150.0F : 100.0F);
            titan.level().playSound(null, target.getX(), target.getY(), target.getZ(), Titans.sound("shifter.flesh_impact_4"),
                    SoundSource.HOSTILE, 8.0F, 0.9F);
            Vec3 knock = new Vec3(fx, 0.5, fz).normalize().multiply(shifter ? 150.0 : 50.0, shifter ? 75.0 : 25.0, shifter ? 150.0 : 50.0);
            applyKnockback(target, knock);
            if (target instanceof ServerPlayer player) player.hurtMarked = true;
        }
        titan.level().playSound(null, titan.getX() + fx * 30.0, titan.getY(), titan.getZ() + fz * 30.0, SoundEvents.GENERIC_EXPLODE,
                SoundSource.HOSTILE, 12.0F, 0.3F);
        sl.sendParticles(ParticleTypes.EXPLOSION, titan.getX() + fx * 30.0, titan.getY() + 4.0, titan.getZ() + fz * 30.0, 20, 8.0, 3.0, 8.0, 0.2);
    }

    private void performColossalBlast(ShifterTitan titan) {
        if (!(titan.level() instanceof ServerLevel sl)) return;
        double maxRange = 200.0;
        for (Entity e : sl.getEntities(titan, titan.getBoundingBox().inflate(maxRange))) {
            if (shouldSkip(titan, e)) continue;
            Vec3 to = e.position().subtract(titan.position());
            double distance = to.length();
            if (distance <= 0.0 || distance >= maxRange) continue;
            double intensity = (maxRange - distance) / maxRange;
            Vec3 knock = to.normalize().scale(intensity * 15.0).add(0.0, intensity * 8.0, 0.0);
            if (e instanceof LivingEntity living && !(e instanceof Player)) living.setRemainingFireTicks(400);
            applyKnockback(e, knock);
            if (!(e instanceof LivingEntity living)) continue;
            float damage = (float) (30.0 * intensity * intensity);
            if (e instanceof Player) damage *= 0.3F;
            living.hurt(titan.damageSources().explosion(titan, titan), damage);
        }
        titan.level().playSound(null, titan.getX(), titan.getY() + 30.0, titan.getZ(), SoundEvents.GENERIC_EXPLODE,
                SoundSource.HOSTILE, 15.0F, 0.2F);
        float blast = 50.0F * KbConfig.f(KbConfig.FOUNDER_BLAST);
        if (blast > 0.0F) sl.explode(titan, titan.getX(), titan.getY() + 30.0, titan.getZ(), blast, true,
                titan.griefing() ? Level.ExplosionInteraction.TNT : Level.ExplosionInteraction.NONE);
        sl.sendParticles(ParticleTypes.EXPLOSION_EMITTER, titan.getX(), titan.getY() + 30.0, titan.getZ(), 8, 20.0, 10.0, 20.0, 0.0);
    }

    /** Eklentideki applyTitanKnockback: titan kullanıcısı kayar ve yavaşlar, saf titan savrulur, diğerleri itilir. */
    private static void applyKnockback(Entity e, Vec3 knock) {
        if (e instanceof ShifterTitan st) {
            st.setPendingKnockback(knock);
            st.applyHitSlow(20);
        } else if (e instanceof PureTitan pure) {
            pure.setDeltaMovement(knock);
            pure.hurtMarked = true;
        } else {
            e.setDeltaMovement(e.getDeltaMovement().add(knock));
            e.hurtMarked = true;
        }
    }

    private static boolean shouldSkip(ShifterTitan titan, Entity e) {
        if (e == titan || !e.isAlive()) return true;
        UUID shifter = titan.getShifter();
        if (shifter != null && e.getUUID().equals(shifter)) return true;
        if (e.getVehicle() == titan || e instanceof PartEntity<?>) return true;
        return e instanceof Player && e.getVehicle() instanceof ShifterTitan;
    }

    public static int cdSteam() {
        return KbConfig.ticks(KbConfig.CD_STEAM);
    }

    public static int cdKick() {
        return KbConfig.ticks(KbConfig.CD_FKICK);
    }

    public static int cdBlast() {
        return KbConfig.ticks(KbConfig.CD_BLAST);
    }
}
