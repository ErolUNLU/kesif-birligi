package com.kesifbirligi;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.Brain;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.MemoryStatus;
import net.minecraft.world.entity.ai.memory.WalkTarget;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Köylüler (MCA dahil) kendilerini yiyebilecek titanları görünce korkup kaçar. */
@Mod.EventBusSubscriber(modid = KesifBirligi.MODID)
public class VillagerFear {
    private static final float SPEED = 0.75F;

    @SubscribeEvent
    public static void tick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || event.getServer().getTickCount() % 10 != 0) return;
        for (ServerLevel level : event.getServer().getAllLevels()) {
            for (PureTitan t : level.getEntities(KesifBirligi.PURE_TITAN.get(), t -> t.isAlive() && dangerous(t))) {
                double r = 12.0 + t.getBbHeight() * 1.5;
                for (LivingEntity v : level.getEntitiesOfClass(LivingEntity.class, t.getBoundingBox().inflate(r),
                        v -> v.isAlive() && Titans.isVillagerLike(v) && !(v.getVehicle() instanceof PureTitan) && v.hasLineOfSight(t))) {
                    flee(v, t);
                }
            }
        }
    }

    /** Köylüye saldırabilecek titan: sahipsiz ya da serbest bırakılmış, kör değil. */
    private static boolean dangerous(PureTitan t) {
        return !t.isEyeHurt() && (t.getOwner() == null || t.getMode() == PureTitan.FREE);
    }

    private static void flee(LivingEntity v, PureTitan t) {
        Vec3 away = v.position().subtract(t.position()).multiply(1, 0, 1);
        if (away.lengthSqr() < 0.01) away = new Vec3(1, 0, 0);
        Vec3 dest = v.position().add(away.normalize().scale(16.0));
        Brain<?> brain = v.getBrain();
        if (brain.checkMemory(MemoryModuleType.WALK_TARGET, MemoryStatus.REGISTERED)) {
            brain.setMemory(MemoryModuleType.WALK_TARGET, new WalkTarget(dest, SPEED, 2));
        }
        if (v instanceof PathfinderMob mob) mob.getNavigation().moveTo(dest.x, dest.y, dest.z, SPEED);
    }
}
