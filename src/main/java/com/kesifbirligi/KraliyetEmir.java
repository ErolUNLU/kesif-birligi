package com.kesifbirligi;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.network.PacketDistributor;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/**
 * Kraliyet Emirleri: kendi saf titanlarına emir veren (kraliyet kanı / sıvısını verdiği titanlar) için Kurucu emirleri gibi
 * aşağıda açılan liste. 1 Dur, 2 Serbest, 3 Gel, 4 Saldır, 5 Titanlarım, 6 Dokunulmaz, 9 Kapat. Kurucu olan bunu görmez.
 */
@Mod.EventBusSubscriber(modid = KesifBirligi.MODID)
public final class KraliyetEmir {
    private static final Set<UUID> OPEN = new HashSet<>();

    private KraliyetEmir() {
    }

    private static boolean allowed(ServerPlayer p) {
        return !Titans.owned(p).isEmpty() && !KurucuEmir.canCommand(p) && !Titans.inTitanForm(p);
    }

    public static void toggle(ServerPlayer p) {
        boolean open = !OPEN.contains(p.getUUID()) && allowed(p);
        if (open) OPEN.add(p.getUUID());
        else OPEN.remove(p.getUUID());
        sync(p, open);
    }

    private static void sync(ServerPlayer p, boolean open) {
        Net.CHANNEL.send(PacketDistributor.PLAYER.with(() -> p), new Net.RoyalHud(open));
    }

    public static void command(ServerPlayer p, int slot) {
        if (!OPEN.contains(p.getUUID())) return;
        if (slot == 9 || !allowed(p)) {
            OPEN.remove(p.getUUID());
            sync(p, false);
            if (slot != 9) p.displayClientMessage(Component.literal("§7Emir verebileceğin titan kalmadı."), true);
            return;
        }
        switch (slot) {
            case 1 -> Titans.order(p, 8);   // Dur
            case 2 -> Titans.order(p, 11);  // Serbest
            case 3 -> Titans.order(p, 9);   // Gel (takip)
            case 4 -> Titans.order(p, 10);  // Saldır
            case 5 -> Titans.order(p, 12);  // Titanlarım
            case 6 -> Dokunulmaz.give(p, false);
            default -> {
            }
        }
    }

    @SubscribeEvent
    public static void logout(PlayerEvent.PlayerLoggedOutEvent event) {
        OPEN.remove(event.getEntity().getUUID());
    }
}
