package com.kesifbirligi;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Dünyayla birlikte kaydedilen meslek listesi. */
public class JobData extends SavedData {
    public record Entry(String name, Job job) {}

    private final Map<UUID, Entry> entries = new HashMap<>();

    public static JobData get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(JobData::load, JobData::new, "kesif_birligi_jobs");
    }

    private static JobData load(CompoundTag tag) {
        JobData data = new JobData();
        for (String key : tag.getAllKeys()) {
            CompoundTag e = tag.getCompound(key);
            Job job = Job.byId(e.getString("job"));
            if (job != null) data.entries.put(UUID.fromString(key), new Entry(e.getString("name"), job));
        }
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        entries.forEach((id, entry) -> {
            CompoundTag e = new CompoundTag();
            e.putString("name", entry.name());
            e.putString("job", entry.job().id());
            tag.put(id.toString(), e);
        });
        return tag;
    }

    public Job getJob(UUID id) {
        Entry e = entries.get(id);
        return e == null ? Job.CITIZEN : e.job();
    }

    public void setJob(ServerPlayer player, Job job) {
        entries.put(player.getUUID(), new Entry(player.getGameProfile().getName(), job));
        setDirty();
    }

    public Map<UUID, Entry> map() {
        return entries;
    }
}
