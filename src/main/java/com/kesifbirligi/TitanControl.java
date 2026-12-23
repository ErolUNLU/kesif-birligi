package com.kesifbirligi;

import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.network.PacketDistributor;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Yeni titan emirleri: Beni Koru, Omzuna Al, İsim Ver, Seç, Nöbet; seçili titan ve titan listesi. */
@Mod.EventBusSubscriber(modid = KesifBirligi.MODID)
public class TitanControl {
    /** Oyuncu -> seçili titanları. "Sadece seçililer" modunda emirler sadece onlara, "Seçililer hariç" modunda onların dışındakilere gider. */
    private static final Map<UUID, Set<UUID>> SELECTED = new HashMap<>();
    /** "Seçililer hariç" modundaki oyuncular. */
    private static final Set<UUID> EXCLUDE = new HashSet<>();

    /**
     * Emirlerin gideceği titanlar. Seçim yoksa yakındaki bütün titanlar (nöbettekiler hariç). "Sadece seçililer" modunda
     * yakındaki seçililer (nöbettekiler dahil), "Seçililer hariç" modunda seçilmemiş ve nöbette olmayanlar. warn: kimse yoksa söyler.
     */
    public static List<PureTitan> commanded(ServerPlayer p, boolean warn) {
        List<PureTitan> all = Titans.owned(p);
        Set<UUID> set = selection(p);
        List<PureTitan> list = new ArrayList<>();
        if (set.isEmpty()) {
            for (PureTitan t : all) if (t.getMode() != PureTitan.GUARD) list.add(t);
            if (list.isEmpty() && warn) {
                p.displayClientMessage(Component.literal(all.isEmpty() ? "§c✖ Yakınında seni dinleyen bir titan yok."
                        : "§c✖ Bütün titanların nöbette. Nöbeti bozmak için Titanlarım menüsünden seç."), true);
            }
            return list;
        }
        if (EXCLUDE.contains(p.getUUID())) {
            for (PureTitan t : all) if (t.getMode() != PureTitan.GUARD && !set.contains(t.getUUID())) list.add(t);
            if (list.isEmpty() && warn) p.displayClientMessage(Component.literal("§c✖ Hariç tuttukların dışında yakında emir alacak titanın yok."), true);
        } else {
            for (PureTitan t : all) if (set.contains(t.getUUID())) list.add(t);
            if (list.isEmpty() && warn) p.displayClientMessage(Component.literal("§c✖ Seçili titanların çok uzakta."), true);
        }
        return list;
    }

    /** Oyuncunun seçimi; ölen ya da artık onun olmayan titanlar ayıklanır. */
    private static Set<UUID> selection(ServerPlayer p) {
        Set<UUID> set = SELECTED.get(p.getUUID());
        if (set == null) return Set.of();
        boolean changed = set.removeIf(id -> {
            PureTitan t = find(p.server, id);
            return t == null || !t.isAlive() || !p.getUUID().equals(t.getOwner());
        });
        if (set.isEmpty()) SELECTED.remove(p.getUUID());
        if (changed) syncGlow(p);
        return set;
    }

    /** Seçili titanlar sahibinin ekranında parlar; hariç modunda kırmızı. */
    private static void syncGlow(ServerPlayer p) {
        Set<UUID> set = SELECTED.getOrDefault(p.getUUID(), Set.of());
        List<Integer> ids = new ArrayList<>();
        for (UUID id : set) {
            if (p.serverLevel().getEntity(id) instanceof PureTitan t) ids.add(t.getId());
        }
        int[] arr = ids.stream().mapToInt(Integer::intValue).toArray();
        Net.CHANNEL.send(PacketDistributor.PLAYER.with(() -> p), new Net.Selected(arr, EXCLUDE.contains(p.getUUID())));
    }

    public static List<PureTitan> commanded(ServerPlayer p) {
        return commanded(p, false);
    }

    /** Çarkta ikinci satır için: 1 avuçta, 2 omuzda taşınıyor, 4 seçili titan var. */
    public static int wheelState(ServerPlayer p) {
        int state = 0;
        if (p.getVehicle() instanceof PureTitan t && t.isCarrying(p)) state |= t.carryMode() == 1 ? 1 : 2;
        if (!selection(p).isEmpty()) state |= 4;
        if (ShifterStamina.stealth(p)) state |= 8;
        if (KurucuEmir.hudOpen(p)) state |= 16;
        return state;
    }

    /** 12: Titanlarım menüsü. */
    public static void order(ServerPlayer p, int id) {
        if (id == 12) sendList(p);
    }

    /** Titanlarım menüsündeki butonlar: 0 seç/bırak, 2 beni koru, 3 omzuna al, 4 nöbet; id -1: 0 seçimi kaldır, 1 modu değiştir. */
    public static void action(@Nullable ServerPlayer p, int id, int action) {
        if (p == null) return;
        if (id < 0) {
            if (action == 1) toggleMode(p);
            else if (!selection(p).isEmpty()) clearSelection(p);
            sendList(p);
            return;
        }
        Entity e = p.level().getEntity(id);
        if (!(e instanceof PureTitan t) || !p.getUUID().equals(t.getOwner()) || !t.isAlive()) return;
        switch (action) {
            case 0 -> toggleSelect(p, t);
            case 2 -> carry(p, t, 1);
            case 3 -> carry(p, t, 2);
            case 4 -> guard(p, t);
            default -> {
            }
        }
        sendList(p);
    }

    // ---------- Beni Koru / Omzuna Al ----------

    /** Kurucu'nun Titanlar menüsünden (titan önce Kurucu'nun emrine alınır). */
    static void carryFor(ServerPlayer p, PureTitan t, int how) {
        carry(p, t, how);
    }

    static void guardFor(ServerPlayer p, PureTitan t) {
        guard(p, t);
    }

    private static void carry(ServerPlayer p, PureTitan t, int how) {
        if (p.getVehicle() instanceof PureTitan cur && cur.isCarrying(p)) {
            boolean same = cur == t && cur.carryMode() == how;
            cur.stopCarry();
            if (same) {
                Titans.tell(p, "§fSeni yavaşça yere bıraktı.");
                return;
            }
        }
        if (t.isSleeping()) {
            p.displayClientMessage(Component.literal("§c✖ " + label(t) + " uyuyor, sadece vurulunca uyanır."), true);
            return;
        }
        if (t.getHuman() != null || Titans.isCondemned(t) || t.isEyeHurt()) {
            p.displayClientMessage(Component.literal("§c✖ " + label(t) + " şu an seni taşıyamaz."), true);
            return;
        }
        if (t.distanceToSqr(p) > 128 * 128) {
            p.displayClientMessage(Component.literal("§c✖ " + label(t) + " çok uzakta."), true);
            return;
        }
        for (PureTitan o : Titans.owned(p)) if (o != t && o.wantsToCarry()) o.stopCarry();
        t.requestCarry(p, how);
        Titans.command(p, SoundEvents.RAVAGER_STUNNED, 1.1F, how == 1 ? "Gel, beni koru." : "Gel, beni omzuna al.");
    }

    // ---------- İsim Ver ----------

    @Nullable
    private static PureTitan lookedOwn(ServerPlayer p) {
        LivingEntity e = Titans.rayTarget(p, 96.0, false);
        return e instanceof PureTitan t && p.getUUID().equals(t.getOwner()) ? t : null;
    }

    public static void setName(@Nullable ServerPlayer p, int id, String raw) {
        if (p == null) return;
        Entity e = p.level().getEntity(id);
        if (!(e instanceof PureTitan t) || !p.getUUID().equals(t.getOwner()) || t.distanceToSqr(p) > 160 * 160) return;
        String name = raw.replaceAll("§.", "").replaceAll("[\\p{Cntrl}]", "").trim();
        if (name.length() > 24) name = name.substring(0, 24);
        name(p, t, name);
    }

    static void name(ServerPlayer p, PureTitan t, String name) {
        if (name.isEmpty()) {
            t.setCustomName(null);
            t.setCustomNameVisible(false);
            Titans.tell(p, "§fTitanın ismi silindi.");
        } else {
            t.setCustomName(Component.literal(name));
            t.setCustomNameVisible(true);
            Titans.tell(p, "§fTitanının yeni ismi: §e" + name);
        }
    }

    /** /kb titan isim için: baktığın titan. */
    @Nullable
    static PureTitan looked(ServerPlayer p) {
        return lookedOwn(p);
    }

    // ---------- Seç ----------

    public static void selectById(@Nullable ServerPlayer p, int id) {
        if (p == null) return;
        Entity e = p.level().getEntity(id);
        if (!(e instanceof PureTitan t) || !p.getUUID().equals(t.getOwner())) return;
        toggleSelect(p, t);
        sendList(p);
    }

    private static void toggleSelect(ServerPlayer p, PureTitan t) {
        Set<UUID> set = SELECTED.computeIfAbsent(p.getUUID(), k -> new HashSet<>());
        boolean exclude = EXCLUDE.contains(p.getUUID());
        if (set.remove(t.getUUID())) {
            if (set.isEmpty()) SELECTED.remove(p.getUUID());
            Titans.tell(p, "§f" + label(t) + (exclude ? " artık emir alacak." : " seçimden çıkarıldı.")
                    + (set.isEmpty() ? " §7Seçim kalmadı, emirler bütün titanlarına gidecek." : ""));
        } else {
            set.add(t.getUUID());
            Titans.tell(p, exclude ? "§fHariç tutuldu: §c" + label(t) + "§f. Emirler ona gitmeyecek."
                    : "§fSeçildi: §e" + label(t) + " §7(" + set.size() + " seçili)");
        }
        syncGlow(p);
    }

    private static void clearSelection(ServerPlayer p) {
        SELECTED.remove(p.getUUID());
        syncGlow(p);
        Titans.tell(p, "§fSeçim kaldırıldı, emirler bütün titanlarına gidecek.");
    }

    private static void toggleMode(ServerPlayer p) {
        if (!EXCLUDE.remove(p.getUUID())) EXCLUDE.add(p.getUUID());
        syncGlow(p);
        Titans.tell(p, EXCLUDE.contains(p.getUUID()) ? "§fMod: §cSeçililer hariç §7— emirler seçmediğin titanlara gidecek."
                : "§fMod: §aSadece seçililer §7— emirler sadece seçtiğin titanlara gidecek.");
    }

    @SubscribeEvent
    public static void logout(PlayerEvent.PlayerLoggedOutEvent event) {
        SELECTED.remove(event.getEntity().getUUID());
        EXCLUDE.remove(event.getEntity().getUUID());
    }

    // ---------- Nöbet ----------

    private static void guard(ServerPlayer p, PureTitan t) {
        if (t.getMode() == PureTitan.GUARD) {
            t.setGuard(null);
            t.setMode(PureTitan.STAY);
            Titans.tell(p, "§f" + label(t) + " nöbeti bıraktı, bekliyor.");
            return;
        }
        if (t.carryMode() != 0 || t.wantsToCarry()) t.stopCarry();
        t.setOrderTarget(null);
        t.setTarget(null);
        t.setGuard(t.blockPosition());
        t.setMode(PureTitan.GUARD);
        Titans.command(p, Titans.sound("command.stop"), 0.9F, label(t) + ", burayı koru.");
    }

    // ---------- Titan listesi ----------

    static String label(PureTitan t) {
        return t.hasCustomName() ? t.getCustomName().getString() : t.kind().display;
    }

    private static String state(PureTitan t) {
        if (t.getHeld() >= 0) return "§cBirini yiyor";
        if (t.isEyeHurt()) return "§7Kör";
        if (t.isSleeping()) return "§8Uyuyor";
        if (t.carryMode() == 1) return "§aSeni koruyor";
        if (t.carryMode() == 2) return "§aSeni taşıyor";
        if (t.getTarget() != null) return "§cSaldırıyor";
        return switch (t.getMode()) {
            case PureTitan.FOLLOW -> "§eTakipte";
            case PureTitan.STAY -> "§fBekliyor";
            case PureTitan.GUARD -> "§6Nöbette";
            default -> "§bSerbest";
        };
    }

    public static void sendList(@Nullable ServerPlayer p) {
        if (p == null) return;
        Set<UUID> sel = selection(p);
        List<Net.TitanEntry> entries = new ArrayList<>();
        for (ServerLevel level : p.server.getAllLevels()) {
            String dim = level.dimension().location().getPath();
            for (PureTitan t : level.getEntities(KesifBirligi.PURE_TITAN.get(), t -> t.isAlive() && p.getUUID().equals(t.getOwner()))) {
                entries.add(new Net.TitanEntry(t.getId(), t.hasCustomName() ? t.getCustomName().getString() : "", t.kind().display,
                        state(t), t.getBlockX(), t.getBlockY(), t.getBlockZ(), dim, sel.contains(t.getUUID()), level == p.level(),
                        (t.getMode() == PureTitan.GUARD ? 1 : 0) | (t.isCarrying(p) ? (t.carryMode() == 1 ? 2 : 4) : 0)));
            }
        }
        Net.CHANNEL.send(PacketDistributor.PLAYER.with(() -> p), new Net.TitanList(entries, EXCLUDE.contains(p.getUUID())));
    }

    @Nullable
    private static PureTitan find(MinecraftServer server, UUID id) {
        for (ServerLevel level : server.getAllLevels()) {
            if (level.getEntity(id) instanceof PureTitan t) return t;
        }
        return null;
    }
}
