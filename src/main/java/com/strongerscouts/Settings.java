package com.strongerscouts;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Oyuncu başına ayarlanabilir yetenek değerleri. */
public class Settings extends SavedData {
    // 0 zayıflık sn, 1 madenci yorgunluğu sn, 2 yavaşlık sn, 3 hız, 4 güç, 5 dayanıklılık, 6 kalp artışı (seviye)
    public static final int[] DEFAULTS = {3, 3, 3, 2, 2, 1, 2};

    private final Map<UUID, int[]> map = new HashMap<>();

    public static Settings get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(Settings::load, Settings::new, "stronger_scouts_settings");
    }

    public int get(UUID id, int index) {
        int[] v = map.get(id);
        return v == null ? DEFAULTS[index] : v[index];
    }

    public void set(UUID id, int index, int value) {
        map.computeIfAbsent(id, u -> DEFAULTS.clone())[index] = value;
        setDirty();
    }

    private static Settings load(CompoundTag tag) {
        Settings s = new Settings();
        for (String key : tag.getAllKeys()) {
            int[] v = tag.getIntArray(key);
            if (v.length == DEFAULTS.length) s.map.put(UUID.fromString(key), v);
        }
        return s;
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        map.forEach((id, v) -> tag.putIntArray(id.toString(), v));
        return tag;
    }
}
