package com.kesifbirligi;

import net.minecraft.client.Minecraft;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashSet;
import java.util.Set;

/** Zeke'nin Gözlüğü: sunucunun gönderdiği varlıklar sadece bu oyuncunun ekranında parlar (DAoT ZekesGlassesGlowTracker). */
@Mod.EventBusSubscriber(modid = KesifBirligi.MODID, value = Dist.CLIENT)
public class ZekeGlowClient {
    private static final int GLOW_BIT = 1 << 6;
    private static Set<Integer> ids = new HashSet<>();
    /** Seçili titanlar (sadece sahibinin ekranında parlar; "hariç" modunda kırmızı). */
    private static Set<Integer> selected = new HashSet<>();
    /** Kurucu (uyanmış ya da uyanmamış): menzildeki insan halindeki titan gücü taşıyanlar; her zaman parlar, açılıp kapanmaz. */
    private static Set<Integer> founder = new HashSet<>();

    public static void founder(int[] list) {
        Set<Integer> next = new HashSet<>();
        for (int id : list) next.add(id);
        Level level = Minecraft.getInstance().level;
        if (level != null) {
            for (int old : founder) {
                if (!next.contains(old) && !ids.contains(old) && !selected.contains(old)) setGlow(level.getEntity(old), false);
            }
        }
        founder = next;
    }

    public static void selected(int[] list, boolean exclude) {
        Set<Integer> next = new HashSet<>();
        for (int id : list) next.add(id);
        Level level = Minecraft.getInstance().level;
        if (level != null) {
            for (int old : selected) {
                if (!next.contains(old) && !ids.contains(old)) setGlow(level.getEntity(old), false);
            }
        }
        selected = next;
        PureTitan.RED_GLOW.clear();
        if (exclude) PureTitan.RED_GLOW.addAll(next);
    }

    public static void receive(int[] list) {
        Set<Integer> next = new HashSet<>();
        for (int id : list) next.add(id);
        Level level = Minecraft.getInstance().level;
        if (level != null) {
            for (int old : ids) {
                if (!next.contains(old)) setGlow(level.getEntity(old), false);
            }
        }
        ids = next;
    }

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END || (ids.isEmpty() && selected.isEmpty() && founder.isEmpty())) return;
        Level level = Minecraft.getInstance().level;
        if (level == null) return;
        for (int id : ids) setGlow(level.getEntity(id), true);
        for (int id : selected) setGlow(level.getEntity(id), true);
        for (int id : founder) setGlow(level.getEntity(id), true);
    }

    @SubscribeEvent
    public static void logout(ClientPlayerNetworkEvent.LoggingOut event) {
        ids = new HashSet<>();
        selected = new HashSet<>();
        founder = new HashSet<>();
        PureTitan.RED_GLOW.clear();
    }

    static void setGlow(Entity e, boolean on) {
        if (e == null) return;
        byte flags = e.getEntityData().get(Flags.get());
        byte next = (byte) (on ? flags | GLOW_BIT : flags & ~GLOW_BIT);
        if (next != flags) e.getEntityData().set(Flags.get(), next);
    }

    /** Entity'nin korumalı paylaşılan bayrak verisine erişim için. */
    private abstract static class Flags extends Entity {
        private Flags(EntityType<?> type, Level level) {
            super(type, level);
        }

        static EntityDataAccessor<Byte> get() {
            return DATA_SHARED_FLAGS_ID;
        }
    }
}
