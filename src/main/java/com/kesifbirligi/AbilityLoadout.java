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
    private static final String KEY = "kb_loadout", BODY_KEY = "kb_kurucu_body";
    /** Uyanmış Kurucu'nun seçebildiği bedenler (Kurucu Titan: varyant komutundaki Eren ya da Ymir). */
    public static final List<TitanPowers.Power> BODY_CHOICES = List.of(TitanPowers.Power.KURUCU, TitanPowers.Power.SALDIRI,
            TitanPowers.Power.ZIRHLI, TitanPowers.Power.DISI, TitanPowers.Power.CENE, TitanPowers.Power.SAVAS_CEKICI, TitanPowers.Power.YUK);

    private AbilityLoadout() {
    }

    private static CompoundTag root(ServerPlayer p) {
        CompoundTag persisted = p.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
        p.getPersistentData().put(Player.PERSISTED_NBT_TAG, persisted);
        return persisted;
    }

    /** Kurucu bedeni: kraliyet kanı yoksa Eldian, varsa seçilen varyant. */
    public static int kurucuForm(ServerPlayer p) {
        if (!KurucuEmir.isRoyal(p)) return AbilityCatalog.FORM_ELDIAN;
        return p.getTags().contains(KurucuEmir.YMIR_TAG) ? AbilityCatalog.FORM_YMIR : AbilityCatalog.FORM_EREN;
    }

    /** Bedeni Kurucu olan uyanmış Kurucu: beden seçebilir ve bütün titanların yeteneklerini dizebilir. */
    public static boolean canChooseBody(ServerPlayer p) {
        return KurucuEmir.holdsFounding(p) && KurucuEmir.isRoyal(p);
    }

    /** Seçilen beden (seçemiyorsa null). */
    @javax.annotation.Nullable
    public static TitanPowers.Power chosenBody(ServerPlayer p) {
        if (!canChooseBody(p)) return null;
        TitanPowers.Power pw = TitanPowers.Power.byId(root(p).getString(BODY_KEY));
        if (pw != null && BODY_CHOICES.contains(pw)) return pw;
        TitanPowers.Power real = Titans.bodyPower(p.server, p.getUUID());
        return real != null && BODY_CHOICES.contains(real) ? real : TitanPowers.Power.KURUCU;
    }

    /** Dönüşülecek beden. */
    @javax.annotation.Nullable
    public static TitanPowers.Power effectiveBody(ServerPlayer p) {
        TitanPowers.Power chosen = chosenBody(p);
        return chosen != null ? chosen : Titans.bodyPower(p.server, p.getUUID());
    }

    /** Kurucu başka bir titanın bedenine dönüşüyor. */
    public static boolean foreignBody(ServerPlayer p) {
        TitanPowers.Power chosen = chosenBody(p);
        return chosen != null && chosen != TitanPowers.Power.KURUCU && chosen != Titans.bodyPower(p.server, p.getUUID());
    }

    /** Yetenek ekranında dizilebilen güçler: taşıdıkları, uyanmış Kurucu'da bütün titanlar. */
    public static List<TitanPowers.Power> available(ServerPlayer p) {
        List<TitanPowers.Power> held = Titans.powersOf(p.server, p.getUUID());
        if (!canChooseBody(p)) return held;
        List<TitanPowers.Power> out = new java.util.ArrayList<>(held);
        for (TitanPowers.Power pw : BODY_CHOICES) if (!out.contains(pw)) out.add(pw);
        return out;
    }

    /** K menüsünden beden seçimi. */
    public static void setBody(ServerPlayer p, int ordinal) {
        if (!canChooseBody(p) || ordinal < 0 || ordinal >= TitanPowers.Power.values().length) return;
        TitanPowers.Power pw = TitanPowers.Power.values()[ordinal];
        if (!BODY_CHOICES.contains(pw)) return;
        root(p).putString(BODY_KEY, pw.id);
        boolean inTitan = p.getVehicle() instanceof ShifterTitan t && t.isShifter(p);
        p.displayClientMessage(Component.literal("§6⚡ Dönüşeceğin titan: §f" + pw.label + (inTitan ? " §7(bir sonraki dönüşümde)" : "")), true);
        sync(p);
    }

    private static int bodyKey(ServerPlayer p) {
        // Beden ve Kurucu formu (Eldian/Eren/Ymir) değişince varsayılan yerleşim yenilenir
        TitanPowers.Power body = effectiveBody(p);
        return (body == null ? 0 : body.ordinal() + 1) * 10 + kurucuForm(p) + 1;
    }

    private static int[] signature(ServerPlayer p) {
        return available(p).stream().mapToInt(Enum::ordinal).toArray();
    }

    /** Varsayılan: 1. sayfa beden, 2. sayfa ikinci güç (klasik yuvalarında). */
    public static int[] defaults(ServerPlayer p) {
        int[] out = new int[SLOTS];
        List<TitanPowers.Power> powers = Titans.powersOf(p.server, p.getUUID());
        TitanPowers.Power body = effectiveBody(p);
        int bodyForm = kurucuForm(p);
        if (body != null) for (int s = 1; s <= 9; s++) {
            if (AbilityCatalog.get(body, s, bodyForm) != null) out[s - 1] = AbilityCatalog.ref(body, s);
        }
        // DAoT Dişi Titan: kristal koza 9. yuvada
        if (body == TitanPowers.Power.DISI) out[8] = AbilityCatalog.CRYSTAL;
        int form = kurucuForm(p);
        boolean royal = KurucuEmir.isRoyal(p);
        // 2. sayfa: ikinci gücün bu bedende de çalışan yetenekleri (sadece o bedene ait olanlar konmaz).
        // Uyanmış Kurucu bütün titanların yeteneklerini kendisi dizer: 2. sayfa boş başlar.
        if (!canChooseBody(p)) for (TitanPowers.Power second : powers) {
            if (second == body) continue;
            for (int s = 1; s <= 9; s++) {
                AbilityCatalog.Info info = AbilityCatalog.get(second, s, form);
                if (info != null && info.cross() && (!info.royal() || royal)) out[9 + s - 1] = AbilityCatalog.ref(second, s);
            }
            break;
        }
        placeCrystal(out);
        if (fortressAllowed(p)) place(out, AbilityCatalog.FORTRESS);
        return out;
    }

    /** Kristal Kale: kraliyet kanlı (uyanmış) Kurucu, Eren bedeni. */
    public static boolean fortressAllowed(ServerPlayer p) {
        return KurucuEmir.holdsFounding(p) && KurucuEmir.isRoyal(p) && kurucuForm(p) == AbilityCatalog.FORM_EREN;
    }

    private static void place(int[] out, int ref) {
        for (int v : out) if (v == ref) return;
        for (int i = 0; i < out.length; i++) {
            if (out[i] == 0) {
                out[i] = ref;
                return;
            }
        }
    }

    /** Kristal Uyku yerleşimde yoksa ilk boş yuvaya (1. sayfa, sonra 2. sayfa) konur. */
    private static void placeCrystal(int[] out) {
        for (int v : out) if (v == AbilityCatalog.CRYSTAL) return;
        for (int i = 0; i < out.length; i++) {
            if (out[i] == 0) {
                out[i] = AbilityCatalog.CRYSTAL;
                return;
            }
        }
    }

    /** Oyuncunun yerleşimi; güçleri değiştiyse güncellenir. */
    public static int[] get(ServerPlayer p) {
        CompoundTag tag = root(p).getCompound(KEY);
        int[] sig = signature(p);
        int[] slots = tag.getIntArray("Slots");
        boolean custom = tag.getBoolean("Custom");
        if (slots.length != SLOTS || !java.util.Arrays.equals(sig, tag.getIntArray("Sig")) || tag.getInt("Body") != bodyKey(p)) {
            if (!custom || slots.length != SLOTS) {
                slots = defaults(p);
            } else {
                // Elden çıkan güçlerin yetenekleri yuvalardan kalkar
                List<TitanPowers.Power> held = available(p);
                for (int i = 0; i < SLOTS; i++) {
                    if (slots[i] == AbilityCatalog.CRYSTAL) continue;
                    if (slots[i] == AbilityCatalog.FORTRESS) {
                        if (!fortressAllowed(p)) slots[i] = 0;
                        continue;
                    }
                    TitanPowers.Power pw = AbilityCatalog.power(slots[i]);
                    if (pw == null || !held.contains(pw)) slots[i] = 0;
                }
            }
            store(p, slots, sig, custom);
        } else if (!custom) {
            // Elle düzenlenmemiş yerleşim kurallar değişince (uyanma, yeni kural) kendiliğinden güncellenir
            int[] fresh = defaults(p);
            if (!java.util.Arrays.equals(fresh, slots)) {
                slots = fresh;
                store(p, slots, sig, false);
            }
        }
        return slots;
    }

    private static void store(ServerPlayer p, int[] slots, int[] sig, boolean custom) {
        CompoundTag tag = new CompoundTag();
        tag.putIntArray("Slots", slots);
        tag.putIntArray("Sig", sig);
        tag.putBoolean("Custom", custom);
        tag.putInt("Body", bodyKey(p));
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
        ShifterTitan puppet = puppetTitan(p);
        if (puppet != null) {
            setPuppet(p, puppet, slots);
            return;
        }
        if (slots.length == 0) {
            store(p, defaults(p), signature(p), false);
            p.displayClientMessage(Component.literal("§6⚡ Yetenekler varsayılan yerlerine döndü."), true);
            sync(p);
            return;
        }
        if (slots.length != SLOTS) return;
        List<TitanPowers.Power> held = available(p);
        int form = kurucuForm(p);
        int[] clean = new int[SLOTS];
        for (int i = 0; i < SLOTS; i++) {
            if (slots[i] == AbilityCatalog.CRYSTAL || slots[i] == AbilityCatalog.FORTRESS && fortressAllowed(p)) {
                clean[i] = slots[i];
                continue;
            }
            TitanPowers.Power pw = AbilityCatalog.power(slots[i]);
            int s = AbilityCatalog.slot(slots[i]);
            if (pw != null && held.contains(pw) && s >= 1 && s <= 9 && AbilityCatalog.get(pw, s, form) != null) clean[i] = slots[i];
        }
        store(p, clean, signature(p), true);
        p.displayClientMessage(Component.literal("§6⚡ Yetenek yerleşimi kaydedildi."), true);
        sync(p);
    }

    // ---------- Köylü titanını kontrol eden admin (kukla): yerleşim köylünün ----------

    /** Kontrol edilen köylü titanı (yoksa null). */
    @javax.annotation.Nullable
    public static ShifterTitan puppetTitan(ServerPlayer p) {
        return p.getVehicle() instanceof ShifterTitan t && t.isPuppet(p) && t.isVillagerTitan() ? t : null;
    }

    private static int[] villagerSignature(ShifterTitan t) {
        if (t.getServer() == null || t.getShifter() == null) return new int[0];
        return Titans.powersOf(t.getServer(), t.getShifter()).stream().mapToInt(Enum::ordinal).toArray();
    }

    /** Köylünün varsayılanı: 1. sayfa bedenin yetenekleri, 2. sayfa diğer gücün bu bedende de çalışan yetenekleri. */
    private static int[] villagerDefaults(ShifterTitan t) {
        int[] out = new int[SLOTS];
        TitanPowers.Power body = AbilityCatalog.bodyOf(t);
        int form = AbilityCatalog.FORM_ELDIAN;
        if (body != null) for (int s = 1; s <= 9; s++) {
            if (AbilityCatalog.get(body, s, form) != null) out[s - 1] = AbilityCatalog.ref(body, s);
        }
        if (t.getServer() == null || t.getShifter() == null) return out;
        for (TitanPowers.Power second : Titans.powersOf(t.getServer(), t.getShifter())) {
            if (second == body) continue;
            for (int s = 1; s <= 9; s++) {
                AbilityCatalog.Info info = AbilityCatalog.get(second, s, form);
                if (info != null && info.cross() && !info.royal()) out[9 + s - 1] = AbilityCatalog.ref(second, s);
            }
            break;
        }
        return out;
    }

    /** Köylünün yerleşimi (köylünün güçleriyle temizlenmiş). */
    private static int[] villagerSlots(ShifterTitan t) {
        if (t.getServer() == null || t.getShifter() == null) return villagerDefaults(t);
        KoyluTitan.Settings cfg = KoyluTitan.settings(t.getServer(), t.getShifter());
        if (cfg.slots.length != SLOTS) return villagerDefaults(t);
        List<TitanPowers.Power> held = Titans.powersOf(t.getServer(), t.getShifter());
        int[] out = cfg.slots.clone();
        for (int i = 0; i < SLOTS; i++) {
            TitanPowers.Power pw = AbilityCatalog.power(out[i]);
            if (pw == null || !held.contains(pw)) out[i] = 0;
        }
        // Yeni gelen gücün yetenekleri boş 2. sayfaya eklenir
        boolean page2Empty = true;
        for (int i = 9; i < SLOTS; i++) if (out[i] != 0) page2Empty = false;
        if (page2Empty) {
            int[] def = villagerDefaults(t);
            System.arraycopy(def, 9, out, 9, 9);
        }
        return out;
    }

    private static void syncPuppet(ServerPlayer p, ShifterTitan t) {
        TitanPowers.Power body = AbilityCatalog.bodyOf(t);
        Net.CHANNEL.send(PacketDistributor.PLAYER.with(() -> p), new Net.LoadoutSync(villagerSlots(t), villagerSignature(t),
                AbilityCatalog.FORM_ELDIAN, body == null ? -1 : body.ordinal(), false, involuntary(p)));
    }

    private static void setPuppet(ServerPlayer p, ShifterTitan t, int[] slots) {
        if (t.getServer() == null || t.getShifter() == null) return;
        KoyluTitan.Settings cfg = KoyluTitan.settings(t.getServer(), t.getShifter());
        if (slots.length == 0) {
            cfg.slots = new int[0];
            p.displayClientMessage(Component.literal("§6⚡ Köylünün yetenekleri varsayılan yerlerine döndü."), true);
        } else if (slots.length == SLOTS) {
            List<TitanPowers.Power> held = Titans.powersOf(t.getServer(), t.getShifter());
            int[] clean = new int[SLOTS];
            for (int i = 0; i < SLOTS; i++) {
                TitanPowers.Power pw = AbilityCatalog.power(slots[i]);
                int s = AbilityCatalog.slot(slots[i]);
                if (pw != null && held.contains(pw) && s >= 1 && s <= 9 && AbilityCatalog.get(pw, s, AbilityCatalog.FORM_ELDIAN) != null) clean[i] = slots[i];
            }
            cfg.slots = clean;
            p.displayClientMessage(Component.literal("§6⚡ Köylünün yetenek yerleşimi kaydedildi."), true);
        }
        KoyluTitan.get(t.getServer()).setDirty();
        syncPuppet(p, t);
    }

    public static void sync(ServerPlayer p) {
        ShifterTitan puppet = puppetTitan(p);
        if (puppet != null) {
            syncPuppet(p, puppet);
            return;
        }
        TitanPowers.Power linger = lingeringBody(p);
        if (linger != null) {
            // Gücü değişti ama hâlâ eski bedeninde: çubukta o bedenin kendi yetenekleri durur (kaydedilmez)
            LINGER.add(p.getUUID());
            int[] slots = new int[SLOTS];
            for (int s = 1; s <= 9; s++) {
                if (AbilityCatalog.get(linger, s, kurucuForm(p)) != null) slots[s - 1] = AbilityCatalog.ref(linger, s);
            }
            int[] sig = java.util.stream.IntStream.concat(java.util.Arrays.stream(signature(p)), java.util.stream.IntStream.of(linger.ordinal())).toArray();
            Net.CHANNEL.send(PacketDistributor.PLAYER.with(() -> p), new Net.LoadoutSync(slots, sig, kurucuForm(p), linger.ordinal(), false, involuntary(p)));
            return;
        }
        TitanPowers.Power body = effectiveBody(p);
        Net.CHANNEL.send(PacketDistributor.PLAYER.with(() -> p), new Net.LoadoutSync(get(p), signature(p), kurucuForm(p),
                body == null ? -1 : body.ordinal(), canChooseBody(p), involuntary(p)));
    }

    private static final String NO_INVOLUNTARY = "kb_no_involuntary";

    /** İstemsiz dönüşüm açık mı (K ekranından kapatılabilir; gücünü yedirerek devretmek isteyen için). */
    public static boolean involuntary(ServerPlayer p) {
        return !root(p).getBoolean(NO_INVOLUNTARY);
    }

    public static void toggleInvoluntary(ServerPlayer p) {
        boolean off = involuntary(p);
        root(p).putBoolean(NO_INVOLUNTARY, off);
        p.displayClientMessage(Component.literal(off ? "§7İstemsiz dönüşüm kapandı: ölümcül hasarda titana dönüşmeyeceksin."
                : "§aİstemsiz dönüşüm açıldı."), true);
        sync(p);
    }

    /** /kb titan değiştir ile gücü değişip eski bedeninde kalanlar (bedenden çıkınca yetenek çubuğu yenilenir). */
    private static final java.util.Set<java.util.UUID> LINGER = new java.util.HashSet<>();

    /** Oyuncu artık sahip olmadığı bir gücün bedenindeyse o güç (yoksa null). */
    @javax.annotation.Nullable
    public static TitanPowers.Power lingeringBody(ServerPlayer p) {
        if (!(p.getVehicle() instanceof ShifterTitan t) || !t.isShifter(p)) return null;
        TitanPowers.Power body = AbilityCatalog.bodyOf(t);
        if (body == null || available(p).contains(body)) return null;
        return body;
    }

    @SubscribeEvent
    public static void lingerTick(net.minecraftforge.event.TickEvent.PlayerTickEvent event) {
        if (event.phase != net.minecraftforge.event.TickEvent.Phase.END || !(event.player instanceof ServerPlayer p)) return;
        if (p.tickCount % 10 != 0 || !LINGER.contains(p.getUUID())) return;
        if (lingeringBody(p) == null) {
            LINGER.remove(p.getUUID());
            sync(p);
        }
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
        ShifterTitan puppet = puppetTitan(p);
        if (puppet != null) {
            // Köylü titanını kontrol eden admin: köylünün yerleşimi ve güçleri
            int[] vs = villagerSlots(puppet);
            int vi = Math.max(0, Math.min(1, page)) * 9 + slot - 1;
            if (vi < 0 || vi >= SLOTS) return;
            TitanPowers.Power vp = AbilityCatalog.power(vs[vi]);
            if (vp == null) return;
            int vsl = AbilityCatalog.slot(vs[vi]);
            boolean handles = !(vp == TitanPowers.Power.SAVAS_CEKICI && vsl == 6);
            if (vp == AbilityCatalog.bodyOf(titan) && handles) titan.ability(p, vsl, target);
            else CrossAbilities.use(p, titan, vp, vsl);
            return;
        }
        TitanPowers.Power linger = lingeringBody(p);
        if (linger != null) {
            // Eski bedende: sadece o bedenin kendi yetenekleri (1. sayfa, klasik yuvalar)
            if (page == 0 && slot >= 1 && slot <= 9 && AbilityCatalog.get(linger, slot, kurucuForm(p)) != null) titan.ability(p, slot, target);
            return;
        }
        int[] slots = get(p);
        int index = Math.max(0, Math.min(1, page)) * 9 + slot - 1;
        if (index < 0 || index >= SLOTS) return;
        int ref = slots[index];
        if (ref == AbilityCatalog.CRYSTAL) {
            KristalUyku.seal(p, titan);
            return;
        }
        if (ref == AbilityCatalog.FORTRESS) {
            if (titan instanceof KurucuDevTitan dev) dev.startCrystalFortress(p);
            else p.displayClientMessage(Component.literal("§c✖ Kristal kale sadece Kurucu Titan'ın (Eren) bedeninde kurulabilir."), true);
            return;
        }
        TitanPowers.Power pw = AbilityCatalog.power(ref);
        if (pw == null) return;
        int s = AbilityCatalog.slot(ref);
        if (!available(p).contains(pw)) return;
        // Savaş Çekici'nin sert bloğu DAoT bedeninde boş: her bedende bizim kristal duvarımız çalışır
        boolean bodyHandles = !(pw == TitanPowers.Power.SAVAS_CEKICI && s == 6);
        if (pw == AbilityCatalog.bodyOf(titan) && bodyHandles) {
            titan.ability(p, s, target);
            return;
        }
        CrossAbilities.use(p, titan, pw, s);
    }
}
