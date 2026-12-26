package com.kesifbirligi;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Titan bedenindeyken (titan kullanıcısı ya da saf titan oyuncu) envanter açılmaz, Q ile eşya atılmaz. */
@Mod.EventBusSubscriber(modid = KesifBirligi.MODID, value = Dist.CLIENT)
public class TitanInputClient {
    private static long lastWarn;

    public static boolean inTitan(Player p) {
        Entity v = p.getVehicle();
        if (v instanceof ShifterTitan t) return t.isShifter(p);
        return v instanceof PureTitan pt && p.getUUID().equals(pt.getHuman());
    }

    private static void warn(Player p, String text) {
        long now = p.level().getGameTime();
        if (now - lastWarn < 20) return;
        lastWarn = now;
        p.displayClientMessage(Component.literal(text), true);
    }

    /** Ense (çıkış) halinde belden yukarısı dışarıda: envanter ve eşya atma serbest. */
    private static boolean blocked(Player p) {
        return inTitan(p) && !(p.getVehicle() instanceof ShifterTitan t && t.isDismounting());
    }

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent event) {
        // Tik başında: oyun Q basışını işlemeden önce yutulur (Ctrl+Q dahil)
        if (event.phase != TickEvent.Phase.START) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || !blocked(mc.player)) return;
        boolean dropped = false;
        while (mc.options.keyDrop.consumeClick()) dropped = true;
        if (dropped) warn(mc.player, "§7Titandayken eşya atılamaz.");
    }

    @SubscribeEvent
    public static void opening(ScreenEvent.Opening event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || !blocked(mc.player)) return;
        if (event.getNewScreen() instanceof InventoryScreen || event.getNewScreen() instanceof CreativeModeInventoryScreen) {
            event.setCanceled(true);
            warn(mc.player, "§7Titandayken envanter açılmaz.");
        }
    }
}
