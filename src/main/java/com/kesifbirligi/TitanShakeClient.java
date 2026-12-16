package com.kesifbirligi;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Yakında yürüyen büyük titanların adımları yeri sarsar: ekran hafifçe sallanır. */
@Mod.EventBusSubscriber(modid = KesifBirligi.MODID, value = Dist.CLIENT)
public class TitanShakeClient {
    private static final double RANGE = 64.0;
    private static float shake, shakeO;

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        shakeO = shake;
        float target = 0.0F;
        if (p != null && mc.level != null && !mc.isPaused()) {
            for (PureTitan t : mc.level.getEntitiesOfClass(PureTitan.class, p.getBoundingBox().inflate(RANGE))) {
                if (!t.isAlive() || t.isDeadOrDying() || !t.onGround() || p.getVehicle() == t) continue;
                double dx = t.getX() - t.xo, dz = t.getZ() - t.zo;
                if (dx * dx + dz * dz < 0.0004) continue;
                double dist = Math.sqrt(t.distanceToSqr(p));
                if (dist > RANGE) continue;
                float size = Math.min(1.5F, t.getBbHeight() / 15.0F);
                float falloff = (float) (1.0 - dist / RANGE);
                target += size * size * falloff * falloff * 0.8F;
            }
        }
        target = Math.min(target, 1.2F);
        shake += (target - shake) * 0.15F;
    }

    @SubscribeEvent
    public static void camera(ViewportEvent.ComputeCameraAngles event) {
        float s = shakeO + (shake - shakeO) * (float) event.getPartialTick();
        if (s < 0.01F) return;
        Minecraft mc = Minecraft.getInstance();
        float time = (mc.level != null ? mc.level.getGameTime() : 0) + (float) event.getPartialTick();
        // Adım vuruşu gibi: düzenli darbeler ve küçük titreşim
        float pulse = (float) Math.pow(Math.abs(Math.sin(time * 0.35)), 6.0);
        event.setPitch(event.getPitch() + (float) Math.sin(time * 2.1) * s * 0.6F * pulse + pulse * s * 0.4F);
        event.setRoll(event.getRoll() + (float) Math.sin(time * 1.7) * s * 0.5F * pulse);
    }
}
