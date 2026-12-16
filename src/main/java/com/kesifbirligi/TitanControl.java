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
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Yeni titan emirleri: Beni Koru, Omzuna Al, İsim Ver, Seç, Nöbet; seçili titan ve titan listesi. */
@Mod.EventBusSubscriber(modid = KesifBirligi.MODID)
public class TitanControl {
    /** Oyuncu -> seçili titanı. Seçiliyken emirler sadece ona gider. */
    private static final Map<UUID, UUID> SELECTED = new HashMap<>();

    /** Emirlerin gideceği titanlar: seçili titan varsa sadece o, yoksa yakındaki bütün titanlar. */
    public static List<PureTitan> commanded(ServerPlayer p) {
        List<PureTitan> all = Titans.owned(p);
        UUID sel = SELECTED.get(p.getUUID());
        if (sel != null) {
            for (PureTitan t : all) {
                if (t.getUUID().equals(sel)) return new ArrayList<>(List.of(t));
            }
            PureTitan far = find(p.server, sel);
            if (far == null || !p.getUUID().equals(far.getOwner())) {
                SELECTED.remove(p.getUUID());
                Net.CHANNEL.send(PacketDistributor.PLAYER.with(() -> p), new Net.Selected(-1));
            } else {
                return new ArrayList<>(); // seçili titan çok uzakta
            }
        }
        return all;
    }

    /** Çarkta ikinci satır için: 1 avuçta, 2 omuzda taşınıyor, 4 seçili titan var. */
    public static int wheelState(ServerPlayer p) {
        int state = 0;
        if (p.getVehicle() instanceof PureTitan t && t.isCarrying(p)) state |= t.carryMode() == 1 ? 1 : 2;
        if (SELECTED.containsKey(p.getUUID())) state |= 4;
        return state;
    }

    public static void order(ServerPlayer p, int id) {
        switch (id) {
            case 12 -> carry(p, 1);
            case 13 -> carry(p, 2);
            case 14 -> nameLooked(p);
            case 15 -> selectLooked(p);
            case 16 -> guard(p);
            default -> {
            }
        }
    }

    // ---------- Beni Koru / Omzuna Al ----------

    private static void carry(ServerPlayer p, int how) {
        if (p.getVehicle() instanceof PureTitan t && t.isCarrying(p)) {
            boolean same = t.carryMode() == how;
            t.stopCarry();
            if (same) {
                Titans.tell(p, "§fSeni yavaşça yere bıraktı.");
                return;
            }
        }
        List<PureTitan> titans = commanded(p);
        PureTitan best = null;
        double bestDist = Double.MAX_VALUE;
        for (PureTitan t : titans) {
            if (!t.isAlive() || t.getHuman() != null || Titans.isCondemned(t) || t.isEyeHurt()) continue;
            double d = t.distanceToSqr(p);
            if (d < bestDist) {
                bestDist = d;
                best = t;
            }
        }
        if (best == null) {
            p.displayClientMessage(Component.literal("§c✖ Seni taşıyabilecek bir titanın yok."), true);
            return;
        }
        for (PureTitan t : titans) if (t != best && t.wantsToCarry()) t.stopCarry();
        best.requestCarry(p, how);
        Titans.command(p, SoundEvents.RAVAGER_STUNNED, 1.1F, how == 1 ? "Gel, beni koru." : "Gel, beni omzuna al.");
    }

    // ---------- İsim Ver ----------

    @Nullable
    private static PureTitan lookedOwn(ServerPlayer p) {
        LivingEntity e = Titans.rayTarget(p, 96.0, false);
        return e instanceof PureTitan t && p.getUUID().equals(t.getOwner()) ? t : null;
    }

    private static void nameLooked(ServerPlayer p) {
        PureTitan t = lookedOwn(p);
        if (t == null) {
            p.displayClientMessage(Component.literal("§c✖ İsim vermek için titanlarından birine bak."), true);
            return;
        }
        Net.CHANNEL.send(PacketDistributor.PLAYER.with(() -> p),
                new Net.NameOpen(t.getId(), t.hasCustomName() ? t.getCustomName().getString() : ""));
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

    private static void selectLooked(ServerPlayer p) {
        PureTitan t = lookedOwn(p);
        UUID cur = SELECTED.get(p.getUUID());
        if (t == null || t.getUUID().equals(cur)) {
            if (cur == null && t == null) {
                p.displayClientMessage(Component.literal("§c✖ Seçmek için titanlarından birine bak."), true);
                return;
            }
            select(p, null);
            return;
        }
        select(p, t);
    }

    public static void selectById(@Nullable ServerPlayer p, int id) {
        if (p == null) return;
        Entity e = p.level().getEntity(id);
        if (!(e instanceof PureTitan t) || !p.getUUID().equals(t.getOwner())) return;
        select(p, t.getUUID().equals(SELECTED.get(p.getUUID())) ? null : t);
        sendList(p);
    }

    private static void select(ServerPlayer p, @Nullable PureTitan t) {
        if (t == null) {
            SELECTED.remove(p.getUUID());
            Net.CHANNEL.send(PacketDistributor.PLAYER.with(() -> p), new Net.Selected(-1));
            Titans.tell(p, "§fSeçim kaldırıldı, emirler bütün titanlarına gidecek.");
            return;
        }
        SELECTED.put(p.getUUID(), t.getUUID());
        Net.CHANNEL.send(PacketDistributor.PLAYER.with(() -> p), new Net.Selected(t.getId()));
        Titans.tell(p, "§fSeçildi: §e" + label(t) + "§f. Emirler artık sadece ona gidecek.");
    }

    @SubscribeEvent
    public static void logout(PlayerEvent.PlayerLoggedOutEvent event) {
        SELECTED.remove(event.getEntity().getUUID());
    }

    // ---------- Nöbet ----------

    private static void guard(ServerPlayer p) {
        List<PureTitan> titans = commanded(p);
        if (titans.isEmpty()) {
            p.displayClientMessage(Component.literal("§c✖ Yakınında seni dinleyen bir titan yok."), true);
            return;
        }
        for (PureTitan t : titans) {
            if (t.carryMode() != 0 || t.wantsToCarry()) continue;
            t.setOrdered(false);
            t.setTarget(null);
            t.setGuard(t.blockPosition());
            t.setMode(PureTitan.GUARD);
        }
        Titans.command(p, Titans.sound("command.stop"), 0.9F, "Burayı koruyun.");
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
        UUID sel = SELECTED.get(p.getUUID());
        List<Net.TitanEntry> entries = new ArrayList<>();
        for (ServerLevel level : p.server.getAllLevels()) {
            String dim = level.dimension().location().getPath();
            for (PureTitan t : level.getEntities(KesifBirligi.PURE_TITAN.get(), t -> t.isAlive() && p.getUUID().equals(t.getOwner()))) {
                entries.add(new Net.TitanEntry(t.getId(), t.hasCustomName() ? t.getCustomName().getString() : "", t.kind().display,
                        state(t), t.getBlockX(), t.getBlockY(), t.getBlockZ(), dim, t.getUUID().equals(sel), level == p.level()));
            }
        }
        Net.CHANNEL.send(PacketDistributor.PLAYER.with(() -> p), new Net.TitanList(entries));
    }

    @Nullable
    private static PureTitan find(MinecraftServer server, UUID id) {
        for (ServerLevel level : server.getAllLevels()) {
            if (level.getEntity(id) instanceof PureTitan t) return t;
        }
        return null;
    }
}
