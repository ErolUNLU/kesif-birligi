package com.strongerscouts;

import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderNameTagEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Kapüşon takılıyken isim etiketi kimseye görünmez. */
@Mod.EventBusSubscriber(modid = StrongerScouts.MODID, value = Dist.CLIENT)
public class HoodClient {
    @SubscribeEvent
    public static void nametag(RenderNameTagEvent event) {
        if (event.getEntity() instanceof Player p && Net.HOODED.contains(p.getUUID())
                && p.getItemBySlot(EquipmentSlot.HEAD).getItem() instanceof CloakItem) {
            event.setResult(Event.Result.DENY);
        }
    }
}
