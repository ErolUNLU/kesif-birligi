package com.kesifbirligi;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.Brain;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.MemoryStatus;
import net.minecraft.world.entity.ai.memory.WalkTarget;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingChangeTargetEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import javax.annotation.Nullable;

/**
 * Köylüler (MCA dahil) titanlardan korkup kaçar: kendilerini yiyebilecek saf titanlardan her zaman, titan kullanıcılarının
 * titanlarından sadece o titan saldırıyorsa (son 10 saniyede vurdu, yetenek kullandı, tuttu ya da kükredi). Muhafızlar
 * dahil hiçbir köylü titan kullanıcısının titanına (ya da içindeki titan kullanıcısına) saldırmaz.
 */
@Mod.EventBusSubscriber(modid = KesifBirligi.MODID)
public class VillagerFear {
    private static final float SPEED = 0.75F;

    @SubscribeEvent
    public static void tick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || event.getServer().getTickCount() % 10 != 0) return;
        for (ServerLevel level : event.getServer().getAllLevels()) {
            for (PureTitan t : level.getEntities(KesifBirligi.PURE_TITAN.get(), t -> t.isAlive() && dangerous(t))) {
                scare(level, t);
            }
            for (Entity e : level.getAllEntities()) {
                if (e instanceof ShifterTitan st && st.isAlive() && attacking(st)) scare(level, st);
            }
        }
    }

    private static void scare(ServerLevel level, LivingEntity t) {
        double r = 12.0 + t.getBbHeight() * 1.5;
        for (LivingEntity v : level.getEntitiesOfClass(LivingEntity.class, t.getBoundingBox().inflate(r),
                v -> v.isAlive() && Titans.isVillagerLike(v) && !(v.getVehicle() instanceof PureTitan)
                        && !(v.getVehicle() instanceof ShifterTitan) && v.hasLineOfSight(t))) {
            flee(v, t);
        }
    }

    /** Köylüye saldırabilecek titan: sahipsiz ya da serbest bırakılmış, kör değil. */
    private static boolean dangerous(PureTitan t) {
        return !t.isEyeHurt() && (t.getOwner() == null || t.getMode() == PureTitan.FREE);
    }

    /** Titan kullanıcısının (ya da köylünün) titanı saldırıyor mu; dururken korkulmaz. */
    private static boolean attacking(ShifterTitan t) {
        if (t.isDefeated() || t.isTransforming() || t.isDismounting()) return false;
        return t.isTitanAttacking() || t.isGrabbing() || t.recentlyAggressive()
                || t instanceof ZirhliTitan z && z.isBreaching() || t.crossCharging();
    }

    private static void flee(LivingEntity v, LivingEntity t) {
        Vec3 away = v.position().subtract(t.position()).multiply(1, 0, 1);
        if (away.lengthSqr() < 0.01) away = new Vec3(1, 0, 0);
        Vec3 dest = v.position().add(away.normalize().scale(16.0));
        Brain<?> brain = v.getBrain();
        if (brain.checkMemory(MemoryModuleType.WALK_TARGET, MemoryStatus.REGISTERED)) {
            brain.setMemory(MemoryModuleType.WALK_TARGET, new WalkTarget(dest, SPEED, 2));
        }
        // Muhafız titana kilitlenmişse vazgeçer
        if (titanTarget(attackTarget(v))) forget(v);
        if (v instanceof PathfinderMob mob) mob.getNavigation().moveTo(dest.x, dest.y, dest.z, SPEED);
    }

    // ---------- Muhafızlar titana saldırmaz ----------

    /** Titan kullanıcısının titanı, ensesi/gözü ya da titan halindeki (titanın içindeki) biri. */
    private static boolean titanTarget(@Nullable Entity e) {
        if (e == null) return false;
        if (e instanceof ShifterTitan || e instanceof ShifterTitan.ShifterPart) return true;
        return e.getVehicle() instanceof ShifterTitan || Titans.inTitanForm(e);
    }

    @Nullable
    private static LivingEntity attackTarget(LivingEntity v) {
        Brain<?> brain = v.getBrain();
        if (brain.checkMemory(MemoryModuleType.ATTACK_TARGET, MemoryStatus.REGISTERED)) {
            LivingEntity t = brain.getMemory(MemoryModuleType.ATTACK_TARGET).orElse(null);
            if (t != null) return t;
        }
        return v instanceof Mob mob ? mob.getTarget() : null;
    }

    private static void forget(LivingEntity v) {
        Brain<?> brain = v.getBrain();
        if (brain.checkMemory(MemoryModuleType.ATTACK_TARGET, MemoryStatus.REGISTERED)) brain.eraseMemory(MemoryModuleType.ATTACK_TARGET);
        if (brain.checkMemory(MemoryModuleType.ANGRY_AT, MemoryStatus.REGISTERED)) brain.eraseMemory(MemoryModuleType.ANGRY_AT);
        if (v instanceof Mob mob && titanTarget(mob.getTarget())) mob.setTarget(null);
    }

    /** Köylü (muhafız dahil) titana ya da titanın içindekine hedef alamaz. */
    @SubscribeEvent
    public static void target(LivingChangeTargetEvent event) {
        LivingEntity v = event.getEntity();
        if (!v.level().isClientSide() && Titans.isVillagerLike(v) && titanTarget(event.getNewTarget())) event.setCanceled(true);
    }

    /** Muhafız sonradan titana kilitlendiyse (MCA kendi beyniyle) her saniye unutturulur. */
    @SubscribeEvent
    public static void guardTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || event.getServer().getTickCount() % 20 != 5) return;
        for (ServerLevel level : event.getServer().getAllLevels()) {
            for (Entity e : level.getAllEntities()) {
                if (e instanceof LivingEntity v && v.isAlive() && Titans.isVillagerLike(v) && titanTarget(attackTarget(v))) forget(v);
            }
        }
    }

    // ---------- Köylüler golem çağıramaz ----------

    private static final String NO_GOLEM = "kb_villager_golem";

    /** Köylülerin (MCA dahil) çağırdığı demir golem doğmaz; elle yapılan, yumurtadan ve komutla çıkan golemler çalışır. */
    @SubscribeEvent
    public static void golemSpawn(net.minecraftforge.event.entity.living.MobSpawnEvent.FinalizeSpawn event) {
        if (event.getEntity() instanceof net.minecraft.world.entity.animal.IronGolem golem
                && event.getSpawnType() == net.minecraft.world.entity.MobSpawnType.MOB_SUMMONED) {
            event.setSpawnCancelled(true);
            golem.addTag(NO_GOLEM);
        }
    }

    @SubscribeEvent
    public static void golemJoin(net.minecraftforge.event.entity.EntityJoinLevelEvent event) {
        if (!event.loadedFromDisk() && event.getEntity() instanceof net.minecraft.world.entity.animal.IronGolem
                && event.getEntity().getTags().contains(NO_GOLEM)) event.setCanceled(true);
    }

    /** Titanın (ya da içindeki titan kullanıcısının) verdiği her hasar onu "saldıran" yapar. */
    @SubscribeEvent
    public static void hurt(LivingHurtEvent event) {
        Entity src = event.getSource().getEntity();
        if (src instanceof ShifterTitan st) st.markAggro();
        else if (src != null && src.getVehicle() instanceof ShifterTitan st) st.markAggro();
    }
}
