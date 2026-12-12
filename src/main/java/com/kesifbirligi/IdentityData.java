package com.kesifbirligi;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public class IdentityData extends SavedData {
    /** first boşsa oyuncu henüz kayıt olmamıştır. */
    public record Identity(String first, String surname, int height, Bloodline blood) {
        public static final Identity NONE = new Identity("", "Yeager", 180, Bloodline.ELDIAN);

        public boolean registered() {
            return !first.isEmpty();
        }
    }

    public final Map<UUID, Identity> map = new HashMap<>();

    public static IdentityData get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(IdentityData::load, IdentityData::new, "kesif_birligi_identity");
    }

    public Identity of(UUID id) {
        return map.getOrDefault(id, Identity.NONE);
    }

    public void put(UUID id, Identity identity) {
        map.put(id, identity);
        setDirty();
    }

    private static IdentityData load(CompoundTag tag) {
        IdentityData data = new IdentityData();
        for (String key : tag.getAllKeys()) {
            CompoundTag e = tag.getCompound(key);
            data.map.put(UUID.fromString(key), new Identity(e.getString("first"), e.getString("surname"),
                    e.getInt("height"), Bloodline.values()[e.getInt("blood")]));
        }
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        map.forEach((id, i) -> {
            CompoundTag e = new CompoundTag();
            e.putString("first", i.first());
            e.putString("surname", i.surname());
            e.putInt("height", i.height());
            e.putInt("blood", i.blood().ordinal());
            tag.put(id.toString(), e);
        });
        return tag;
    }
}
