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
    /** bite.json uzunluğu 1,54 sn. */
    private static final int BITE_ANIM_TICKS = 31;

    private record Sparking(int entityId, boolean nuke) {}

    private static final Map<Integer, Integer> SPARKS = new HashMap<>();
    /** Titana bağlı dönüşüm dumanları: 15 saniye sonra ya da titan yok olunca söner (havada asılı kalmasın). */
    private static final Map<Integer, Integer> SMOKES = new HashMap<>();
    private static final int SMOKE_TICKS = 300;
    private static final List<Runnable> LATER = new ArrayList<>();
    private static final List<int[]> LATER_TICKS = new ArrayList<>();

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
        // Isırma bir kez oynar (~1,5 sn), sonra yumuşakça normal duruşa döner
        if (stop != null) later(BITE_ANIM_TICKS, stop);
    }

    /** Bıçakla el kesme: sol avuç öne, sağ eldeki bıçak avucun üstünden çekilir. */
    public static void knifeCut(int entityId) {
        if (!ANIMATOR) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || !(mc.level.getEntity(entityId) instanceof AbstractClientPlayer player)) return;
        ShiftAnim.knifeCut(player);
    }

    public static void preshift(int entityId, boolean nuke, boolean quiet) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) return;
        Entity e = level.getEntity(entityId);
        if (e == null) return;
        boolean self = mc.player != null && e == mc.player;
        if (self) {
            // DAoT TitanShiftHandler.onPreshiftStart: kamera üçüncü şahsa geçer, titandan inince eski haline döner
            ShifterView.onPreshiftStart();
        }
        if (quiet) return; // kesik elle anında dönüşüm: ses ve ön dönüşüm efekti yok
        // DAoT PreshiftEffectTracker: oyuncuya bağlı preshift efekti (AAA Particles), Muazzam'da ayrıca nükleer patlama
        AaaFx.bound(level, "preshift", "preshift_" + entityId, e, 0.4F, 0.0);
        RandomSource r = level.random;
        mc.getSoundManager().play(new SimpleSoundInstance(sound("shift.handbite"), SoundSource.PLAYERS, 1.0F, 1.0F, r, e.getX(), e.getY(), e.getZ()));
        mc.getSoundManager().play(new SimpleSoundInstance(sound("shift.chargeup"), SoundSource.PLAYERS, 1.0F, 1.0F, r, e.getX(), e.getY(), e.getZ()));
        mc.getSoundManager().play(new SimpleSoundInstance(SoundEvents.BELL_RESONATE, SoundSource.PLAYERS, 2.0F, 1.0F, r, e.getX(), e.getY(), e.getZ()));
        if (nuke) AaaFx.play(level, "colossal_nuke", e.getX(), e.getY() - 3.0, e.getZ(), 1.0F);
    }

    public static void boom(int entityId, double x, double y, double z, int type) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null || mc.player == null) return;
        // DAoT TitanShiftSoundHandler.onTitanSpawn: shift efekti (Muazzam hariç), titan belirince üstünde duman
        AaaFx.stopNamed("preshift", "preshift_" + entityId);
        if (type != 6) AaaFx.play(level, "shift", x, y + 1.0, z, 0.5F);
        SPARKS.put(entityId, 40);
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
            SMOKES.clear();
            LATER.clear();
            LATER_TICKS.clear();
            return;
        }
        for (int i = LATER.size() - 1; i >= 0; i--) {
            if (--LATER_TICKS.get(i)[0] <= 0) {
                Runnable r = LATER.remove(i);
                LATER_TICKS.remove(i);
                r.run();
            }
        }
        // DAoT pendingSmokeEffects: dönüşen oyuncunun titanı belirince titana bağlı duman (60 blok yukarıda)
        SPARKS.entrySet().removeIf(e -> {
            Entity ent = mc.level.getEntity(e.getKey());
            if (ent != null && ent.getVehicle() instanceof ShifterTitan titan) {
                AaaFx.bound(mc.level, "smoke", smokeEmitter(titan.getId()), titan, 1.0F, 60.0);
                SMOKES.put(titan.getId(), SMOKE_TICKS);
                return true;
            }
            e.setValue(e.getValue() - 1);
            return e.getValue() <= 0;
        });
        SMOKES.entrySet().removeIf(e -> {
            Entity titan = mc.level.getEntity(e.getKey());
            e.setValue(e.getValue() - 1);
            if (e.getValue() > 0 && titan != null && titan.isAlive()) return false;
            AaaFx.stopNamed("smoke", smokeEmitter(e.getKey()));
            return true;
        });
    }

    private static String smokeEmitter(int titanId) {
        return "shift_smoke_" + titanId;
    }
}
