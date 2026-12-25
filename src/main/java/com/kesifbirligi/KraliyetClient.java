package com.kesifbirligi;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** İstemci: Kraliyet Emirleri listesi açıkken 1-9 tuşları emir verir (hotbar değişmez). */
@Mod.EventBusSubscriber(modid = KesifBirligi.MODID, value = Dist.CLIENT)
public final class KraliyetClient {
    private static boolean open;

    private KraliyetClient() {
    }

    public static void hud(boolean value) {
        open = value;
    }

    public static boolean open() {
        return open;
    }

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.START) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) {
            open = false;
            return;
        }
        if (!open || mc.screen != null || KurucuClient.open() || mc.player.getVehicle() instanceof ShifterTitan) return;
        for (int i = 0; i < 9; i++) {
            boolean pressed = drain(ClientSetup.ABILITY_KEYS[i]) | drain(mc.options.keyHotbarSlots[i]);
            if (pressed) Net.CHANNEL.sendToServer(new Net.RoyalCmd(i + 1));
        }
    }

    private static boolean drain(KeyMapping key) {
        boolean pressed = false;
        while (key.consumeClick()) pressed = true;
        return pressed;
    }
}
