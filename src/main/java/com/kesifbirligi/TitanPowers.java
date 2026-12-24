package com.kesifbirligi;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

import javax.annotation.Nullable;
import java.util.EnumMap;
import java.util.Map;
import java.util.UUID;

/** Dokuz titan gücünün kimde olduğu. Şimdilik güçlerin bir etkisi yok, sadece kayıt. */
public class TitanPowers extends SavedData {
    public enum Power {
        KURUCU("kurucu", "Kurucu Titan"),
        SALDIRI("saldiri", "Saldırı Titanı"),
        MUAZZAM("muazzam", "Muazzam Titan"),
        ZIRHLI("zirhli", "Zırhlı Titan"),
        DISI("disi", "Dişi Titan"),
        CANAVAR("canavar", "Canavar Titan"),
        CENE("cene", "Çene Titanı"),
        YUK("yuk", "Yük Titanı"),
        SAVAS_CEKICI("savas_cekici", "Savaş Çekici Titanı");

        public final String id, label;

        /** Komutlarda yazılan Türkçe ad. */
        public String word() {
            return switch (this) {
                case KURUCU -> "kurucu";
                case SALDIRI -> "saldırı";
                case MUAZZAM -> "muazzam";
                case ZIRHLI -> "zırhlı";
                case DISI -> "dişi";
                case CANAVAR -> "canavar";
                case CENE -> "çene";
                case YUK -> "yük";
                case SAVAS_CEKICI -> "savaş_çekici";
            };
        }

        Power(String id, String label) {
            this.id = id;
            this.label = label;
        }

        @Nullable
        public static Power byId(String id) {
            for (Power p : values()) if (p.id.equalsIgnoreCase(id)) return p;
            return null;
        }
    }

    public record Holder(UUID id, boolean villager) {}

    public final Map<Power, Holder> map = new EnumMap<>(Power.class);
    /** Gücün alındığı sıra: bir kişinin ilk aldığı güç bedenidir, diğerleri yetenek ekranında. */
    private final Map<Power, Long> order = new EnumMap<>(Power.class);
    private long nextOrder = 1L;
    /** Kan yeminiyle Koordinat'ı uyanmış Kurucu (güç başkasına geçince silinir). */
    @Nullable private UUID awakened;
    /** Kristal Uyku süresi (saniye, adminler ayarlar). */
    private int crystalSeconds = 60;

    public int crystalSeconds() {
        return crystalSeconds;
    }

    public void setCrystalSeconds(int seconds) {
        crystalSeconds = Math.max(1, Math.min(3600, seconds));
        setDirty();
    }

    /** Kurucu gücünü taşıyan bu kişi kan yeminiyle uyandı mı (kraliyet kanı ayrıca bakılır). */
    public boolean awakened(UUID id) {
        Holder h = map.get(Power.KURUCU);
        return awakened != null && awakened.equals(id) && h != null && h.id().equals(id);
    }

    public void setAwakened(@Nullable UUID id) {
        awakened = id;
        setDirty();
    }

    public long orderOf(Power power) {
        return order.getOrDefault(power, 0L);
    }

    public static TitanPowers get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(TitanPowers::load, TitanPowers::new, "kesif_birligi_titans");
    }

    public boolean holds(UUID id) {
        return map.values().stream().anyMatch(h -> h.id().equals(id));
    }

    public void set(Power power, @Nullable Holder holder) {
        if (power == Power.KURUCU) awakened = null; // güç el değiştirdi: uyanış silinir
        if (holder == null) {
            map.remove(power);
            order.remove(power);
        } else {
            map.put(power, holder);
            order.put(power, nextOrder++);
        }
        setDirty();
    }

    /** Bu kişinin/köylünün tüm güçlerini kaldırır, kaç güç kaldırıldığını döner. */
    public int removeAll(UUID id) {
        int before = map.size();
        map.values().removeIf(h -> h.id().equals(id));
        order.keySet().removeIf(p -> !map.containsKey(p));
        if (!map.containsKey(Power.KURUCU)) awakened = null;
        if (map.size() != before) setDirty();
        return before - map.size();
    }

    private static TitanPowers load(CompoundTag tag) {
        TitanPowers data = new TitanPowers();
        for (String key : tag.getAllKeys()) {
            Power p = Power.byId(key);
            if (p == null) continue;
            CompoundTag e = tag.getCompound(key);
            if (!e.hasUUID("Id")) continue;
            data.map.put(p, new Holder(e.getUUID("Id"), e.getBoolean("Villager")));
            long o = e.getLong("Order");
            data.order.put(p, o);
            data.nextOrder = Math.max(data.nextOrder, o + 1);
        }
        if (tag.hasUUID("Awakened")) data.awakened = tag.getUUID("Awakened");
        if (tag.contains("CrystalSeconds")) data.crystalSeconds = tag.getInt("CrystalSeconds");
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        map.forEach((p, h) -> {
            CompoundTag e = new CompoundTag();
            e.putUUID("Id", h.id());
            e.putBoolean("Villager", h.villager());
            e.putLong("Order", orderOf(p));
            tag.put(p.id, e);
        });
        if (awakened != null) tag.putUUID("Awakened", awakened);
        tag.putInt("CrystalSeconds", crystalSeconds);
        return tag;
    }
}
