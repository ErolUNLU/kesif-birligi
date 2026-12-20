package com.kesifbirligi;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.network.PacketDistributor;

import java.util.List;

/**
 * Yetenek yerleşimi: iki sayfa, her biri 9 yuva. Her yuvada bir gücün bir yeteneği (AbilityCatalog numarası) ya da boşluk.
 * İlk hali: 1. sayfa bedenin (ilk gücün) klasik yerleri, 2. sayfa ikinci gücün klasik yerleri. Oyuncu yetenek ekranından
 * istediği gibi dizer; ölünce de kalır.
 */
@Mod.EventBusSubscriber(modid = KesifBirligi.MODID)
public final class AbilityLoadout {
    public static final int SLOTS = 18;
    private static final String KEY = "kb_loadout";

    private AbilityLoadout() {
    }

    private static CompoundTag root(ServerPlayer p) {
        CompoundTag persisted = p.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
        p.getPersistentData().put(Player.PERSISTED_NBT_TAG, persisted);
        return persisted;
    }

    /** Kurucu bedeni: kraliyet kanı yoksa Eldian, varsa seçilen varyant. */
    public static int kurucuForm(ServerPlayer p) {
        if (IdentityData.get(p.server).of(p.getUUID()).blood() != Bloodline.ROYAL) return AbilityCatalog.FORM_ELDIAN;
        return p.getTags().contains(KurucuEmir.YMIR_TAG) ? AbilityCatalog.FORM_YMIR : AbilityCatalog.FORM_EREN;
    }

    private static int[] signature(ServerPlayer p) {
        return Titans.powersOf(p.server, p.getUUID()).stream().mapToInt(Enum::ordinal).toArray();
    }

    /** Varsayılan: 1. sayfa beden, 2. sayfa ikinci güç (klasik yuvalarında). */
    public static int[] defaults(ServerPlayer p) {
        int[] out = new int[SLOTS];
        List<TitanPowers.Power> powers = Titans.powersOf(p.server, p.getUUID());
        TitanPowers.Power body = Titans.bodyPower(p.server, p.getUUID());
        if (body != null) for (int s = 1; s <= 9; s++) out[s - 1] = AbilityCatalog.ref(body, s);
        int form = kurucuForm(p);
        for (TitanPowers.Power second : powers) {
            if (second == body) continue;
            for (int s = 1; s <= 9; s++) {
                if (AbilityCatalog.get(second, s, form) != null) out[9 + s - 1] = AbilityCatalog.ref(second, s);
            }
            break;
        }
        return out;
    }

    /** Oyuncunun yerleşimi; güçleri değiştiyse güncellenir. */
    public static int[] get(ServerPlayer p) {
        CompoundTag tag = root(p).getCompound(KEY);
        int[] sig = signature(p);
        int[] slots = tag.getIntArray("Slots");
        boolean custom = tag.getBoolean("Custom");
        if (slots.length != SLOTS || !java.util.Arrays.equals(sig, tag.getIntArray("Sig"))) {
            if (!custom || slots.length != SLOTS) {
                slots = defaults(p);
            } else {
                // Elden çıkan güçlerin yetenekleri yuvalardan kalkar
                List<TitanPowers.Power> held = Titans.powersOf(p.server, p.getUUID());
                for (int i = 0; i < SLOTS; i++) {
                    TitanPowers.Power pw = AbilityCatalog.power(slots[i]);
                    if (pw == null || !held.contains(pw)) slots[i] = 0;
                }
            }
            store(p, slots, sig, custom);
        }
        return slots;
    }

    private static void store(ServerPlayer p, int[] slots, int[] sig, boolean custom) {
        CompoundTag tag = new CompoundTag();
        tag.putIntArray("Slots", slots);
        tag.putIntArray("Sig", sig);
        tag.putBoolean("Custom", custom);
        root(p).put(KEY, tag);
    }

    /** Güç eklendi/çıktı: yerleşim güncellenir, yeni güç varsa haber verilir. */
    public static void powersChanged(ServerPlayer p) {
        CompoundTag tag = root(p).getCompound(KEY);
        int[] before = tag.getIntArray("Sig");
        int[] now = signature(p);
        boolean custom = tag.getBoolean("Custom");
        get(p);
        if (custom && now.length > before.length) {
            p.sendSystemMessage(Component.literal("§6⚡ Yeni yetenekler var. Yetenek ekranından (K) yerleştirebilirsin."));
        }
        sync(p);
    }

    /** Yetenek ekranından gelen yerleşim (boş dizi: varsayılana dön). */
    public static void set(ServerPlayer p, int[] slots) {
        if (slots.length == 0) {
            store(p, defaults(p), signature(p), false);
            p.displayClientMessage(Component.literal("§6⚡ Yetenekler varsayılan yerlerine döndü."), true);
            sync(p);
            return;
        }
        if (slots.length != SLOTS) return;
        List<TitanPowers.Power> held = Titans.powersOf(p.server, p.getUUID());
        int form = kurucuForm(p);
        int[] clean = new int[SLOTS];
        for (int i = 0; i < SLOTS; i++) {
            TitanPowers.Power pw = AbilityCatalog.power(slots[i]);
            int s = AbilityCatalog.slot(slots[i]);
            if (pw != null && held.contains(pw) && s >= 1 && s <= 9 && AbilityCatalog.get(pw, s, form) != null) clean[i] = slots[i];
        }
        store(p, clean, signature(p), true);
        p.displayClientMessage(Component.literal("§6⚡ Yetenek yerleşimi kaydedildi."), true);
        sync(p);
    }

    public static void sync(ServerPlayer p) {
        Net.CHANNEL.send(PacketDistributor.PLAYER.with(() -> p), new Net.LoadoutSync(get(p), signature(p), kurucuForm(p)));
    }

    @SubscribeEvent
    public static void login(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer p) sync(p);
    }

    /** Yetenek tuşu: page 0/1, slot 1-9. Kurucu emir modu açıksa 1-8 emir, 9 kapat. */
    public static void use(ServerPlayer p, ShifterTitan titan, int page, int slot, int target) {
        if (KurucuEmir.hudOpen(p)) {
            if (slot == 9) KurucuEmir.toggleHud(p);
            else KurucuEmir.command(p, slot);
            return;
        }
        int[] slots = get(p);
        int index = Math.max(0, Math.min(1, page)) * 9 + slot - 1;
        if (index < 0 || index >= SLOTS) return;
        int ref = slots[index];
        TitanPowers.Power pw = AbilityCatalog.power(ref);
        if (pw == null) return;
        int s = AbilityCatalog.slot(ref);
        if (!Titans.powersOf(p.server, p.getUUID()).contains(pw)) return;
        if (pw == AbilityCatalog.bodyOf(titan)) {
            titan.ability(p, s, target);
            return;
        }
        CrossAbilities.use(p, titan, pw, s);
    }
}
