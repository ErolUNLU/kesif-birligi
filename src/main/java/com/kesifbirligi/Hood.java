package com.kesifbirligi;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.network.PacketDistributor;

@Mod.EventBusSubscriber(modid = KesifBirligi.MODID)
public class Hood {
    public static final String TAG = "ss_hood_up";

    public static void toggle(ServerPlayer p) {
        boolean up = !p.getTags().contains(TAG);
        if (up) p.addTag(TAG);
        else p.removeTag(TAG);
        p.level().playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.ARMOR_EQUIP_LEATHER,
                SoundSource.PLAYERS, 1.0F, up ? 1.0F : 0.8F);
        p.displayClientMessage(Component.literal(up
                ? "§7🧥 Kapüşon takıldı. §8İsim etiketin artık görünmüyor."
                : "§7🧥 Kapüşon indirildi."), true);
        broadcast(p);
    }

    public static void broadcast(ServerPlayer p) {
        Net.CHANNEL.send(PacketDistributor.ALL.noArg(), new Net.HoodSync(p.getUUID(), p.getTags().contains(TAG)));
    }

    @SubscribeEvent
    public static void login(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer joiner)) return;
        for (ServerPlayer other : joiner.server.getPlayerList().getPlayers()) {
            if (other.getTags().contains(TAG)) {
                Net.CHANNEL.send(PacketDistributor.PLAYER.with(() -> joiner), new Net.HoodSync(other.getUUID(), true));
            }
        }
        broadcast(joiner);
    }

    @SubscribeEvent
    public static void respawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer p) broadcast(p);
    }
}
