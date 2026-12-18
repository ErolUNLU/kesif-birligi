package com.kesifbirligi;

import net.minecraft.client.Minecraft;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.concurrent.ThreadLocalRandom;

/** DAoT kaçınma efekti: süpürme sesi, titanın çevresinde toz ve binicinin kamerasında kısa bir savrulma (dodge lunge). */
@Mod.EventBusSubscriber(modid = KesifBirligi.MODID, value = Dist.CLIENT)
public final class ShifterDodgeClient {
    private static float lungeX, lungeY, prevX, prevY, ampX, ampY;
    private static int lungeTick = -1;

    private ShifterDodgeClient() {
    }

    public static void effect(Net.ShifterDodgeFx m) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        Entity titan = mc.level.getEntity(m.titanId());
        if (titan == null) return;
        AABB bb = titan.getBoundingBox();
        mc.level.playLocalSound((bb.minX + bb.maxX) * 0.5, (bb.minY + bb.maxY) * 0.5, (bb.minZ + bb.maxZ) * 0.5,
                SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 3.0F, 0.8F, false);
        // DAoT'taki DUST_PLUME bu sürümde yok; en yakını POOF
        ThreadLocalRandom rng = ThreadLocalRandom.current();
        for (int i = 0; i < 80; i++) {
            mc.level.addParticle(ParticleTypes.POOF, bb.minX + rng.nextDouble() * (bb.maxX - bb.minX),
                    bb.minY + rng.nextDouble() * (bb.maxY - bb.minY), bb.minZ + rng.nextDouble() * (bb.maxZ - bb.minZ), 0.0, 0.0, 0.0);
        }
        if (mc.player != null && titan.hasPassenger(mc.player)) {
            float dodgeYaw = (float) Math.toDegrees(Math.atan2(-m.dirX(), m.dirZ()));
            float rel = (float) Math.toRadians(dodgeYaw - mc.player.getYRot());
            ampX = (float) Math.sin(rel) * 4.6F;
            ampY = (float) -Math.cos(rel) * 4.6F * 0.35F;
            lungeTick = 0;
        }
    }

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        prevX = lungeX;
        prevY = lungeY;
        if (lungeTick >= 0 && lungeTick < 14) {
            float t = lungeTick;
            float envelope = (float) Math.exp(-0.18F * t);
            float wave = (float) Math.sin(1.0471976F * t);
            lungeX = ampX * envelope * wave;
            lungeY = ampY * envelope * wave;
            lungeTick++;
        } else if (lungeTick >= 0) {
            lungeX *= 0.75F;
            lungeY *= 0.75F;
            if (Math.abs(lungeX) < 0.01F && Math.abs(lungeY) < 0.01F) {
                lungeX = 0.0F;
                lungeY = 0.0F;
                lungeTick = -1;
            }
        }
    }

    @SubscribeEvent
    public static void camera(ViewportEvent.ComputeCameraAngles event) {
        if (lungeTick < 0 && prevX == 0.0F && prevY == 0.0F) return;
        float t = (float) event.getPartialTick();
        event.setYaw(event.getYaw() - Mth.lerp(t, prevX, lungeX));
        event.setPitch(event.getPitch() + Mth.lerp(t, prevY, lungeY));
    }
}
