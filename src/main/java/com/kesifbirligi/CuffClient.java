package com.kesifbirligi;

import net.minecraft.client.player.Input;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.MovementInputUpdateEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Kelepçeli oyuncunun kendi ekranında hareket tuşları çalışmaz (eğilmek hariç). */
@Mod.EventBusSubscriber(modid = KesifBirligi.MODID, value = Dist.CLIENT)
public class CuffClient {
    @SubscribeEvent
    public static void input(MovementInputUpdateEvent event) {
        if (Net.CUFFED.contains(event.getEntity().getUUID())) {
            Input in = event.getInput();
            in.up = false;
            in.down = false;
            in.left = false;
            in.right = false;
            in.forwardImpulse = 0.0F;
            in.leftImpulse = 0.0F;
            in.jumping = false;
        }
    }

    @SubscribeEvent
    public static void logout(ClientPlayerNetworkEvent.LoggingOut event) {
        Net.CUFFED.clear();
    }
}
