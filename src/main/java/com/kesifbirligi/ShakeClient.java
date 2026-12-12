package com.kesifbirligi;

import net.minecraft.util.Mth;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Kraliyet Çığlığı'nın kamera sallanması: 6 saniye, son saniyede sönen çift dalga. */
@Mod.EventBusSubscriber(modid = KesifBirligi.MODID, value = Dist.CLIENT)
public class ShakeClient {
    private static int ticks;
    private static float intensity;
    private static int counter;
    private static float curX, curY, prevX, prevY;

    public static void start(int duration, float power) {
        ticks = duration;
        intensity = power;
    }

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        prevX = curX;
        prevY = curY;
        float targetX = 0, targetY = 0;
        if (ticks > 0) {
            ticks--;
            float phase = counter++ * 0.25F;
            float fade = ticks < 20 ? ticks / 20.0F : 1.0F;
            float amount = 1.4F * fade * intensity;
            targetX = (float) Math.sin(phase * 1.7) * 5.0F * amount;
            targetY = (float) Math.cos(phase * 1.3) * 5.0F * amount * 0.5F;
        } else {
            counter = 0;
        }
        curX += (targetX - curX) * 0.2F;
        curY += (targetY - curY) * 0.2F;
    }

    @SubscribeEvent
    public static void camera(ViewportEvent.ComputeCameraAngles event) {
        if (ticks <= 0 && Math.abs(curX) < 0.01F && Math.abs(curY) < 0.01F) return;
        float t = (float) event.getPartialTick();
        event.setYaw(event.getYaw() + Mth.lerp(t, prevX, curX));
        event.setPitch(event.getPitch() + Mth.lerp(t, prevY, curY));
    }
}
