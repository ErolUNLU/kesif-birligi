package com.kesifbirligi;

import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Ackerman uyanırken ekranın kısa süreli kararması. */
@Mod.EventBusSubscriber(modid = KesifBirligi.MODID, value = Dist.CLIENT)
public class DarkClient {
    private static int ticks, total;
    private static float strength;

    public static void start(int duration, float power) {
        ticks = duration;
        total = duration;
        strength = power;
    }

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent event) {
        if (event.phase == TickEvent.Phase.END && ticks > 0) ticks--;
    }

    @SubscribeEvent
    public static void overlay(RenderGuiEvent.Pre event) {
        if (ticks <= 0) return;
        int elapsed = total - ticks;
        float envelope = Math.min(1.0F, elapsed / 8.0F) * Math.min(1.0F, ticks / 20.0F);
        float flicker = 0.85F + 0.15F * (float) Math.sin(elapsed * 1.3);
        int alpha = Math.max(0, Math.min(255, (int) (200 * strength * envelope * flicker)));
        event.getGuiGraphics().fill(0, 0, event.getWindow().getGuiScaledWidth(),
                event.getWindow().getGuiScaledHeight(), alpha << 24);
    }
}
