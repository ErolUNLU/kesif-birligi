package com.kesifbirligi;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.entity.PartEntity;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/**
 * DAoT TitanTossManager + BeastTitanEntity.tickThrownEntities: Zırhlı Titan'ın fırlattığı saf titan uçar (en fazla 5 sn),
 * çarptığı canlıya 15 hasar verir, duvara ya da yere çarpınca durur ve 3 saniye yerde yatar.
 */
@Mod.EventBusSubscriber(modid = KesifBirligi.MODID)
public final class TitanToss {
    private static final Map<Integer, State> STATES = new HashMap<>();

    private static final class State {
        final Mob titan;
        final int throwerId;
        final boolean hadNoAi;
        Vec3 vel;
        int life = 100;
        int downed = -1;

        State(Mob titan, int throwerId, boolean hadNoAi, Vec3 vel) {
            this.titan = titan;
            this.throwerId = throwerId;
            this.hadNoAi = hadNoAi;
            this.vel = vel;
        }
    }

    private TitanToss() {
    }

    public static boolean isTossed(Entity e) {
        return STATES.containsKey(e.getId());
    }

    /** DAoT throwTitan: 4,7 hızla, fırlatanın 8 blok önünden ve 12 blok yukarısından. */
    public static void throwTitan(Mob titan, Vec3 dir, LivingEntity thrower) {
        Vec3 d = dir.lengthSqr() < 1.0E-4 ? new Vec3(0.0, 0.3, 1.0) : dir.normalize();
        Vec3 launch = d.scale(4.7).add(0.0, 1.0, 0.0);
        double horiz = Math.sqrt(d.x * d.x + d.z * d.z);
        double x = horiz > 0.001 ? thrower.getX() + d.x / horiz * 8.0 : thrower.getX();
        double z = horiz > 0.001 ? thrower.getZ() + d.z / horiz * 8.0 : thrower.getZ();
        State old = STATES.get(titan.getId());
        boolean hadNoAi = old != null ? old.hadNoAi : titan.isNoAi();
        titan.setNoAi(true);
        titan.fallDistance = 0.0F;
        titan.setPos(x, thrower.getY() + 12.0, z);
        STATES.put(titan.getId(), new State(titan, thrower.getId(), hadNoAi, launch));
    }

    @SubscribeEvent
    public static void tick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || STATES.isEmpty()) return;
        Iterator<State> it = STATES.values().iterator();
        while (it.hasNext()) {
            State st = it.next();
            Mob t = st.titan;
            if (t.isRemoved() || !t.isAlive() || !(t.level() instanceof ServerLevel level)) {
                if (!t.isRemoved()) t.setNoAi(st.hadNoAi);
                it.remove();
                continue;
            }
            t.setNoAi(true);
            if (st.downed >= 0) {
                if (--st.downed <= 0) {
                    t.setNoAi(st.hadNoAi);
                    it.remove();
                }
                continue;
            }
            if (--st.life <= 0 || st.vel.lengthSqr() < 0.5) {
                land(st, level);
                continue;
            }
            Vec3 vel = st.vel;
            t.setDeltaMovement(vel);
            t.move(MoverType.SELF, vel);
            t.hasImpulse = true;
            t.hurtMarked = true;
            t.fallDistance = 0.0F;
            if (t.horizontalCollision || t.verticalCollision) {
                t.hurt(t.damageSources().flyIntoWall(), (float) vel.length() * 3.0F);
                land(st, level);
                continue;
            }
            st.vel = new Vec3(vel.x * 0.98, (vel.y - 0.06) * 0.98, vel.z * 0.98);
            List<LivingEntity> near = level.getEntitiesOfClass(LivingEntity.class, t.getBoundingBox().inflate(1.5), e -> e != t && e.isAlive()
                    && e.getId() != st.throwerId && (e.getVehicle() == null || e.getVehicle().getId() != st.throwerId) && !(e instanceof PartEntity<?>)
                    && !(e.getVehicle() == t));
            if (near.isEmpty()) continue;
            LivingEntity target = near.get(0);
            target.hurt(t.damageSources().mobAttack(t), 15.0F);
            double kx = vel.x, kz = vel.z, kl = Math.sqrt(kx * kx + kz * kz);
            if (kl > 0.001) {
                kx /= kl;
                kz /= kl;
            }
            target.setDeltaMovement(target.getDeltaMovement().add(kx * 2.5, 0.5, kz * 2.5));
            target.hurtMarked = true;
            target.hasImpulse = true;
            t.hurt(t.damageSources().flyIntoWall(), 7.5F);
            land(st, level);
        }
    }

    /** Uçuş biter: titan yere düşer, 3 saniye kalkamaz (DAoT downedTicks 60). */
    private static void land(State st, ServerLevel level) {
        Mob t = st.titan;
        st.downed = 60;
        st.vel = Vec3.ZERO;
        t.setDeltaMovement(Vec3.ZERO);
        t.hurtMarked = true;
        level.playSound(null, t.getX(), t.getY(), t.getZ(), Titans.sound("titan.stomp"), SoundSource.HOSTILE, 6.0F, 0.3F);
    }
}
