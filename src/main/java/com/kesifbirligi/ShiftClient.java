package com.kesifbirligi;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * İstemci tarafı dönüşüm efektleri (DAoT PreshiftEffectTracker, TitanShiftHandler, TitanShiftSoundHandler):
 * el ısırma animasyonu, ön dönüşümde kamera arkaya geçer, elektrik ve sesler; dönüşümde gecikmeli ses (uzaklığa göre),
 * gök gürültüsü, kükreme ve patlama.
 */
@Mod.EventBusSubscriber(modid = KesifBirligi.MODID, value = Dist.CLIENT)
public class ShiftClient {
    /** DAoT: ön dönüşüm efekti 80 tick. */
    private static final int PRESHIFT_TICKS = 80;

    private record Sparking(int entityId, boolean nuke) {}

    private static final Map<Integer, Integer> SPARKS = new HashMap<>();
    private static final List<Runnable> LATER = new ArrayList<>();
    private static final List<int[]> LATER_TICKS = new ArrayList<>();
    private static CameraType previousCamera;
    private static int cameraRestore = -1;

    /** playerAnimator kuruluysa el ısırma animasyonu açılır; kurulu değilse animasyonsuz devam (zorunlu değil). */
    public static final boolean ANIMATOR = net.minecraftforge.fml.ModList.get().isLoaded("playeranimator");

    /** İstemci kurulumunda çağrılır. */
    public static void init() {
        if (ANIMATOR) ShiftAnim.init();
    }

    private static SoundEvent sound(String name) {
        return SoundEvent.createVariableRangeEvent(new ResourceLocation(KesifBirligi.MODID, name));
    }

    public static void bite(int entityId) {
        if (!ANIMATOR) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || !(mc.level.getEntity(entityId) instanceof AbstractClientPlayer player)) return;
        Runnable stop = ShiftAnim.bite(player);
        // Animasyon dönüşüm bitene kadar son karede kalır, sonra kalkar
        if (stop != null) later(PRESHIFT_TICKS / 2 + 21 + 20, stop);
    }

    public static void preshift(int entityId, boolean nuke) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) return;
        Entity e = level.getEntity(entityId);
        if (e == null) return;
        boolean self = mc.player != null && e == mc.player;
        if (self) {
            // DAoT: ön dönüşümde kamera üçüncü şahsa geçer
            if (cameraRestore < 0) previousCamera = mc.options.getCameraType();
            if (mc.options.getCameraType() == CameraType.FIRST_PERSON) mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            cameraRestore = PRESHIFT_TICKS + 40;
        }
        SPARKS.put(entityId, PRESHIFT_TICKS);
        RandomSource r = level.random;
        mc.getSoundManager().play(new SimpleSoundInstance(sound("shift.handbite"), SoundSource.PLAYERS, 1.0F, 1.0F, r, e.getX(), e.getY(), e.getZ()));
        mc.getSoundManager().play(new SimpleSoundInstance(sound("shift.chargeup"), SoundSource.PLAYERS, 1.0F, 1.0F, r, e.getX(), e.getY(), e.getZ()));
        mc.getSoundManager().play(new SimpleSoundInstance(SoundEvents.BELL_RESONATE, SoundSource.PLAYERS, 2.0F, 1.0F, r, e.getX(), e.getY(), e.getZ()));
        if (nuke) {
            // Muazzam: ayağının altında büyük bir parlama
            for (int i = 0; i < 6; i++) level.addParticle(ParticleTypes.FLASH, e.getX(), e.getY() - 3.0 + i, e.getZ(), 0, 0, 0);
            for (int i = 0; i < 40; i++) {
                level.addParticle(ParticleTypes.LARGE_SMOKE, e.getX() + r.nextGaussian() * 2.0, e.getY() - 2.0, e.getZ() + r.nextGaussian() * 2.0,
                        0, 0.15, 0);
            }
        }
    }

    public static void boom(int entityId, double x, double y, double z, int type) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null || mc.player == null) return;
        SPARKS.remove(entityId);
        RandomSource r = level.random;
        if (type != 6) {
            // DAoT shift efekti: parlama, patlama ve yükselen buhar
            level.addParticle(ParticleTypes.FLASH, x, y + 1.0, z, 0, 0, 0);
            level.addParticle(ParticleTypes.EXPLOSION_EMITTER, x, y + 1.0, z, 0, 0, 0);
        } else {
            for (int i = 0; i < 10; i++) level.addParticle(ParticleTypes.EXPLOSION_EMITTER, x + r.nextGaussian() * 3, y + i * 2.0, z + r.nextGaussian() * 3, 0, 0, 0);
        }
        int steam = type == 6 ? 400 : 160;
        for (int i = 0; i < steam; i++) {
            double h = r.nextDouble() * (type == 6 ? 40.0 : 15.0);
            level.addParticle(ParticleTypes.CLOUD, x + r.nextGaussian() * 1.5, y + h, z + r.nextGaussian() * 1.5,
                    r.nextGaussian() * 0.05, 0.05 + r.nextDouble() * 0.1, r.nextGaussian() * 0.05);
        }
        double dist = mc.player.position().distanceTo(new net.minecraft.world.phys.Vec3(x, y, z));
        if (dist > 1000.0) return;
        // Ses uzaklıkla gecikir (saniyede 200 blok), DAoT TitanShiftSoundHandler
        int delay = (int) Math.min(dist / 10.0, 100.0);
        later(delay <= 2 ? 0 : delay, () -> playShiftSound(x, y, z, type));
    }

    private static void playShiftSound(double x, double y, double z, int type) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;
        RandomSource r = mc.level.random;
        double dist = mc.player.position().distanceTo(new net.minecraft.world.phys.Vec3(x, y, z));
        float volume = 15.0F * (float) Math.max(0.1, 1.0 / (1.0 + dist / 100.0));
        float pitch = type == 2 ? 0.75F : 0.8F + r.nextFloat() * 0.2F;
        mc.getSoundManager().play(new SimpleSoundInstance(sound("shift.titanshift"), SoundSource.HOSTILE, volume, pitch, r, x, y, z));
        mc.getSoundManager().play(new SimpleSoundInstance(SoundEvents.TRIDENT_THUNDER, SoundSource.HOSTILE, 3.0F, 0.5F, r, x, y, z));
        if (type == 1) {
            mc.getSoundManager().play(new SimpleSoundInstance(sound("shift.attackroar"), SoundSource.HOSTILE, volume, 0.9F + r.nextFloat() * 0.2F, r, x, y, z));
        } else if (type == 3) {
            mc.getSoundManager().play(new SimpleSoundInstance(sound("shift.attackroar"), SoundSource.HOSTILE, volume, 1.3F, r, x, y, z));
        } else if (type == 2) {
            mc.getSoundManager().play(new SimpleSoundInstance(sound("shift.armoredroar"), SoundSource.HOSTILE, volume * 4.0F, 0.9F + r.nextFloat() * 0.2F, r, x, y, z));
        }
    }

    private static void later(int ticks, Runnable r) {
        LATER.add(r);
        LATER_TICKS.add(new int[]{ticks});
    }

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            SPARKS.clear();
            LATER.clear();
            LATER_TICKS.clear();
            cameraRestore = -1;
            return;
        }
        for (int i = LATER.size() - 1; i >= 0; i--) {
            if (--LATER_TICKS.get(i)[0] <= 0) {
                Runnable r = LATER.remove(i);
                LATER_TICKS.remove(i);
                r.run();
            }
        }
        // Ön dönüşüm: vücudun etrafında elektrik kıvılcımları
        SPARKS.entrySet().removeIf(e -> {
            Entity ent = mc.level.getEntity(e.getKey());
            if (ent == null || e.getValue() <= 0) return true;
            e.setValue(e.getValue() - 1);
            RandomSource r = mc.level.random;
            for (int i = 0; i < 4; i++) {
                mc.level.addParticle(ParticleTypes.ELECTRIC_SPARK, ent.getX() + r.nextGaussian() * 0.5, ent.getY() + r.nextDouble() * 2.0,
                        ent.getZ() + r.nextGaussian() * 0.5, r.nextGaussian() * 0.2, r.nextGaussian() * 0.2, r.nextGaussian() * 0.2);
            }
            if (r.nextInt(3) == 0) mc.level.addParticle(ParticleTypes.CLOUD, ent.getX(), ent.getY() + 1.0, ent.getZ(), 0, 0.05, 0);
            return false;
        });
        if (cameraRestore > 0 && --cameraRestore == 0) {
            if (previousCamera != null) mc.options.setCameraType(previousCamera);
            cameraRestore = -1;
        }
    }
}
