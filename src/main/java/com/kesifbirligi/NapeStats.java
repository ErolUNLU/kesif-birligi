package com.kesifbirligi;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.network.PacketDistributor;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Ense sayacı: her oyuncunun kestiği titan ensesi sayısı. */
@Mod.EventBusSubscriber(modid = KesifBirligi.MODID)
public class NapeStats extends SavedData {
    public final Map<UUID, Integer> map = new HashMap<>();

    public static NapeStats get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(NapeStats::load, NapeStats::new, "kesif_birligi_napes");
    }

    private static NapeStats load(CompoundTag tag) {
        NapeStats s = new NapeStats();
        CompoundTag m = tag.getCompound("Napes");
        for (String key : m.getAllKeys()) {
            try {
                s.map.put(UUID.fromString(key), m.getInt(key));
            } catch (IllegalArgumentException ignored) {
            }
        }
        return s;
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        CompoundTag m = new CompoundTag();
        map.forEach((id, n) -> m.putInt(id.toString(), n));
        tag.put("Napes", m);
        return tag;
    }

    public int of(UUID id) {
        return map.getOrDefault(id, 0);
    }

    /** Ense kesildi: sayaç artar, herkese gönderilir. */
    public static void add(ServerPlayer p) {
        NapeStats s = get(p.server);
        int n = s.map.merge(p.getUUID(), 1, Integer::sum);
        s.setDirty();
        p.displayClientMessage(net.minecraft.network.chat.Component.literal("§c§l⚔ Ense kesildi! §7(toplam §f" + n + "§7)"), true);
        Net.CHANNEL.send(PacketDistributor.ALL.noArg(), new Net.NapeSync(Map.copyOf(s.map)));
    }

    @SubscribeEvent
    public static void login(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer p) {
            Net.CHANNEL.send(PacketDistributor.PLAYER.with(() -> p), new Net.NapeSync(Map.copyOf(get(p.server).map)));
        }
    }

    /** İstemci: gelen sayılar. */
    public static final Map<UUID, Integer> CLIENT = new HashMap<>();
}
