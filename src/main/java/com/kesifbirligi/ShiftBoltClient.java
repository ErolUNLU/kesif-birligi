package com.kesifbirligi;

import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.EntityType;
import net.minecraft.server.level.ServerLevel;
import net.minecraftforge.network.PacketDistributor;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

/** DAoT ShiftLightningClientTracker: dönüşüm şimşeklerini sarı çizmek için id listesi (3 sn ömür). */
public final class ShiftBoltClient {
    private static final long TTL_MS = 3000L;
    private static final Map<Integer, Long> BOLTS = new HashMap<>();
    /** Şu an çizilen şimşek sarı mı (renderer mixin'i ayarlar). */
    public static boolean renderingYellow = false;

    private ShiftBoltClient() {}

    public static void mark(int id) {
        synchronized (BOLTS) {
            BOLTS.put(id, System.currentTimeMillis() + TTL_MS);
        }
    }

    public static boolean isYellow(int id) {
        long now = System.currentTimeMillis();
        synchronized (BOLTS) {
            Iterator<Map.Entry<Integer, Long>> it = BOLTS.entrySet().iterator();
            while (it.hasNext()) if (it.next().getValue() < now) it.remove();
            return BOLTS.containsKey(id);
        }
    }

    /** Sunucu: görsel dönüşüm şimşeği çak ve yakındakilere sarı olduğunu bildir. */
    public static void strike(ServerLevel level, double x, double y, double z) {
        LightningBolt bolt = EntityType.LIGHTNING_BOLT.create(level);
        if (bolt == null) return;
        bolt.moveTo(x, y, z);
        bolt.setVisualOnly(true);
        Net.CHANNEL.send(PacketDistributor.TRACKING_CHUNK.with(() -> level.getChunkAt(bolt.blockPosition())), new Net.ShiftBolt(bolt.getId()));
        level.addFreshEntity(bolt);
    }
}
