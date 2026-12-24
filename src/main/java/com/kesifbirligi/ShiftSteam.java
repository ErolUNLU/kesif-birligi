package com.kesifbirligi;

import net.minecraft.client.Minecraft;
import net.minecraft.client.ParticleStatus;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import software.bernie.geckolib.cache.object.GeoBone;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/**
 * DAoT ShiftSteam: dönüşüm boyunca (ve sonra 6 saniye azalarak) buhar titanın iskeleti boyunca çıkar: kemikten kemiğe
 * uzanan parçalara her tick 12 ince buhar ve 4 büyük bulut, ilk tickte 2,5 kat patlama. Ayak tarafı daha yoğun.
 */
public final class ShiftSteam {
    private static final int LINGER_TICKS = 120;
    private static final float WISPS_PER_TICK = 12.0F;
    private static final float PLUMES_PER_TICK = 4.0F;
    private static final Map<Integer, State> STATES = new HashMap<>();

    private ShiftSteam() {
    }

    /** Buhar sürüyor mu (kemiklerin dünya konumları gerekir mi). */
    public static boolean wants(ShifterTitan titan) {
        if (titan.isTransforming()) return true;
        State s = STATES.get(titan.getId());
        return s != null && titan.level().getGameTime() - s.lastTransformTick <= LINGER_TICKS;
    }

    /** Çizimden sonra: kemiklerin dünya konumları (ölçeklenmiş) ile buhar saçar. */
    public static void onRender(ShifterTitan titan, Map<GeoBone, Vec3> world, float partialTick) {
        if (!(titan.level() instanceof ClientLevel level)) return;
        long now = level.getGameTime();
        boolean transforming = titan.isTransforming();
        State state = STATES.get(titan.getId());
        if (transforming) {
            if (state == null) {
                if (STATES.size() > 8) STATES.values().removeIf(s -> now - s.lastTransformTick > LINGER_TICKS);
                state = new State();
                STATES.put(titan.getId(), state);
            }
            state.lastTransformTick = now;
        } else if (state == null) {
            return;
        }
        long since = now - state.lastTransformTick;
        if (since > LINGER_TICKS) {
            STATES.remove(titan.getId());
            return;
        }
        if (state.lastEmitTick == now) return;
        state.lastEmitTick = now;
        float intensity = transforming ? 1.0F : (float) Math.pow(1.0F - (float) since / LINGER_TICKS, 1.5);
        intensity *= particleSetting();
        if (intensity <= 0.01F) return;
        Vec3 base = titan.getPosition(partialTick);
        List<Segment> skeleton = skeleton(world, base);
        if (skeleton.isEmpty()) return;
        float height = 0.0F;
        for (Segment s : skeleton) height = (float) Math.max(height, Math.max(s.a.y, s.b.y) - base.y);
        if (height < 2.0F) height = titan.getBbHeight();
        float burst = 1.0F;
        if (!state.burstDone) {
            state.burstDone = true;
            burst = 2.5F;
        }
        RandomSource rand = titan.getRandom();
        Minecraft mc = Minecraft.getInstance();
        for (int i = count(WISPS_PER_TICK * intensity * burst, rand); i > 0; i--) {
            Vec3 p = pointOn(pick(skeleton, rand), rand, height * 0.05F);
            Vec3 out = outward(p, base, rand).scale(0.01 + rand.nextDouble() * 0.02);
            spawn(mc, KesifBirligi.COLOSSAL_NAPE_TRAIL.get(), p, out);
        }
        for (int i = count(PLUMES_PER_TICK * intensity * burst, rand); i > 0; i--) {
            Vec3 p = pointOn(pick(skeleton, rand), rand, height * 0.06F);
            Vec3 vel = outward(p, base, rand).scale(0.02 + rand.nextDouble() * 0.03).add(0.0, 0.04 + rand.nextDouble() * 0.08, 0.0);
            spawn(mc, KesifBirligi.COLOSSAL_BODY_STEAM.get(), p, vel);
        }
    }

    private static void spawn(Minecraft mc, ParticleOptions type, Vec3 p, Vec3 v) {
        mc.particleEngine.createParticle(type, p.x, p.y, p.z, v.x, v.y, v.z);
    }

    private static List<Segment> skeleton(Map<GeoBone, Vec3> world, Vec3 base) {
        float top = 0.0F;
        for (Vec3 v : world.values()) top = (float) Math.max(top, v.y - base.y);
        if (top <= 0.0F) top = 1.0F;
        List<Segment> out = new ArrayList<>();
        for (Map.Entry<GeoBone, Vec3> e : world.entrySet()) {
            Vec3 parent = world.get(e.getKey().getParent());
            if (parent == null) continue;
            Vec3 child = e.getValue();
            float len = (float) parent.distanceTo(child);
            if (len < 0.05F) continue;
            float mid = (float) ((parent.y + child.y) * 0.5 - base.y) / top;
            out.add(new Segment(parent, child, len * (1.3F - 0.7F * Mth.clamp(mid, 0.0F, 1.0F))));
        }
        return out;
    }

    /** Buhar çıkmayan kemikler (vuruş kutuları, işaretler, kamera). */
    public static boolean ignored(GeoBone bone) {
        String name = bone.getName().toLowerCase(java.util.Locale.ROOT);
        return bone.isHidden() || name.contains("hitbox") || name.contains("locator") || name.contains("camera");
    }

    public static Map<GeoBone, Vec3> newMap() {
        return new IdentityHashMap<>();
    }

    private static Segment pick(List<Segment> skeleton, RandomSource rand) {
        float total = 0.0F;
        for (Segment s : skeleton) total += s.weight;
        float r = rand.nextFloat() * total;
        for (Segment s : skeleton) {
            r -= s.weight;
            if (r <= 0.0F) return s;
        }
        return skeleton.get(skeleton.size() - 1);
    }

    private static Vec3 pointOn(Segment s, RandomSource rand, float jitter) {
        Vec3 p = s.a.lerp(s.b, rand.nextDouble());
        double ang = rand.nextDouble() * Math.PI * 2.0;
        double r = jitter * Math.sqrt(rand.nextDouble());
        return p.add(Math.cos(ang) * r, (rand.nextDouble() - 0.5) * jitter, Math.sin(ang) * r);
    }

    private static Vec3 outward(Vec3 p, Vec3 base, RandomSource rand) {
        Vec3 d = new Vec3(p.x - base.x, 0.0, p.z - base.z);
        if (d.lengthSqr() < 1.0E-4) {
            double ang = rand.nextDouble() * Math.PI * 2.0;
            return new Vec3(Math.cos(ang), 0.0, Math.sin(ang));
        }
        return d.normalize();
    }

    private static int count(float expected, RandomSource rand) {
        int n = (int) expected;
        return rand.nextFloat() < expected - n ? n + 1 : n;
    }

    private static float particleSetting() {
        ParticleStatus status = Minecraft.getInstance().options.particles().get();
        return switch (status) {
            case ALL -> 1.0F;
            case DECREASED -> 0.5F;
            case MINIMAL -> 0.2F;
        };
    }

    private static final class State {
        long lastTransformTick;
        long lastEmitTick = -1L;
        boolean burstDone;
    }

    private record Segment(Vec3 a, Vec3 b, float weight) {
    }
}
