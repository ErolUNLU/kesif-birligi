package com.kesifbirligi;

import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraftforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** /kb titan panel: güçler, sahipleri, sıraları, varyantları, Kurucu uyanışı ve kristal uyku; tıklayarak ver, al, değiştir. */
public final class AdminPanel {
    public static final int GIVE = 0, TAKE = 1, VARIANT = 2, AWAKEN = 3;

    private AdminPanel() {
    }

    public static void open(ServerPlayer p) {
        MinecraftServer server = p.server;
        TitanPowers powers = TitanPowers.get(server);
        List<Net.PanelRow> rows = new ArrayList<>();
        for (TitanPowers.Power pw : Titans.COMMAND_POWERS) {
            TitanPowers.Holder h = powers.map.get(pw);
            String holder = "", variant = "";
            boolean villager = false, online = false;
            int order = 0, awake = -1, crystal = -1;
            if (h != null) {
                villager = h.villager();
                ServerPlayer hp = server.getPlayerList().getPlayer(h.id());
                online = hp != null;
                holder = villager ? "Köylü" : Titans.rpName(server, h.id());
                order = Titans.powersOf(server, h.id()).indexOf(pw) + 1;
                Entity holderEntity = hp != null ? hp : find(server, h.id());
                variant = variantName(pw, holderEntity);
                if (pw == TitanPowers.Power.KURUCU) {
                    awake = IdentityData.get(server).of(h.id()).blood() == Bloodline.ROYAL ? 2 : powers.awakened(h.id()) ? 1 : 0;
                }
                KristalUyku c = crystalOf(server, h.id());
                if (c != null) crystal = Math.max(0, (c.remaining() + 19) / 20);
            }
            rows.add(new Net.PanelRow(pw.ordinal(), holder, villager, online, order, variant, awake, crystal));
        }
        List<Net.PanelPlayer> players = new ArrayList<>();
        for (ServerPlayer other : server.getPlayerList().getPlayers()) {
            int[] held = Titans.powersOf(server, other.getUUID()).stream().mapToInt(Enum::ordinal).toArray();
            players.add(new Net.PanelPlayer(other.getUUID(), Titans.rpName(server, other.getUUID()), held));
        }
        Net.CHANNEL.send(PacketDistributor.PLAYER.with(() -> p), new Net.PanelData(rows, players));
    }

    private static String variantName(TitanPowers.Power pw, Entity holder) {
        if (holder == null) return "?";
        if (pw == TitanPowers.Power.CENE) {
            int v = JawTitan.variantOf(holder);
            return v >= 0 && v < JawTitan.VARIANT_IDS.length ? JawTitan.VARIANT_IDS[v] : JawTitan.VARIANT_IDS[0];
        }
        if (pw == TitanPowers.Power.KURUCU) return holder.getTags().contains(KurucuEmir.YMIR_TAG) ? "ymir" : "eren";
        if (pw == TitanPowers.Power.SAVAS_CEKICI) {
            if (holder instanceof ServerPlayer sp && Titans.powersOf(sp.server, sp.getUUID()).contains(TitanPowers.Power.KURUCU)) return "iii (Kurucu)";
            return SavasCekiciTitan.VARIANT_IDS[SavasCekiciTitan.variantOf(holder)];
        }
        return "varsayılan";
    }

    private static Entity find(MinecraftServer server, UUID id) {
        for (ServerLevel level : server.getAllLevels()) {
            Entity e = level.getEntity(id);
            if (e != null) return e;
        }
        return null;
    }

    private static KristalUyku crystalOf(MinecraftServer server, UUID id) {
        for (ServerLevel level : server.getAllLevels()) {
            for (KristalUyku c : level.getEntities(KesifBirligi.CRYSTAL_SLEEP.get(), c -> id.equals(c.shifter()))) return c;
        }
        return null;
    }

    public static void action(ServerPlayer p, int action, int powerIndex, UUID target) {
        if (!p.hasPermissions(2) || powerIndex < 0 || powerIndex >= TitanPowers.Power.values().length) return;
        TitanPowers.Power pw = TitanPowers.Power.values()[powerIndex];
        MinecraftServer server = p.server;
        TitanPowers powers = TitanPowers.get(server);
        TitanPowers.Holder h = powers.map.get(pw);
        ServerPlayer holder = h == null ? null : server.getPlayerList().getPlayer(h.id());
        switch (action) {
            case GIVE -> {
                ServerPlayer to = server.getPlayerList().getPlayer(target);
                if (to == null) return;
                if (h != null && h.id().equals(to.getUUID())) return;
                powers.set(pw, new TitanPowers.Holder(to.getUUID(), false));
                if (holder != null) {
                    AbilityLoadout.powersChanged(holder);
                    holder.sendSystemMessage(Component.literal("§7⚡ " + pw.label + " gücü senden alındı."));
                }
                if (pw == TitanPowers.Power.CENE) JawTitan.assignRandomVariant(to, -1);
                if (pw == TitanPowers.Power.SAVAS_CEKICI) SavasCekiciTitan.assignRandomVariant(to);
                AbilityLoadout.powersChanged(to);
                to.sendSystemMessage(Component.literal("§6⚡ " + pw.label + " gücü sana geçti."));
                p.displayClientMessage(Component.literal("§a✔ " + pw.label + " → " + Titans.rpName(server, to.getUUID())), true);
            }
            case TAKE -> {
                if (h == null) return;
                powers.set(pw, null);
                if (holder != null) {
                    AbilityLoadout.powersChanged(holder);
                    holder.sendSystemMessage(Component.literal("§7⚡ " + pw.label + " gücü senden alındı."));
                }
                p.displayClientMessage(Component.literal("§a✔ " + pw.label + " gücü kaldırıldı."), true);
            }
            case VARIANT -> {
                Entity e = holder != null ? holder : h == null ? null : find(server, h.id());
                if (e == null) {
                    p.displayClientMessage(Component.literal("§c✖ Sahibi çevrimiçi değil."), true);
                    return;
                }
                if (pw == TitanPowers.Power.CENE) {
                    // Panel yönetici aracı: Wildmutt dahil bütün varyantlar döner (rastgele verilişte Wildmutt çıkmaz)
                    int next = (Math.max(0, JawTitan.variantOf(e)) + 1) % JawTitan.VARIANT_IDS.length;
                    JawTitan.setVariantTag(e, next);
                } else if (pw == TitanPowers.Power.SAVAS_CEKICI) {
                    SavasCekiciTitan.setVariantTag(e, 1 - SavasCekiciTitan.variantOf(e));
                } else if (pw == TitanPowers.Power.KURUCU) {
                    if (e.getTags().contains(KurucuEmir.YMIR_TAG)) e.removeTag(KurucuEmir.YMIR_TAG);
                    else e.addTag(KurucuEmir.YMIR_TAG);
                    if (holder != null) AbilityLoadout.sync(holder);
                } else {
                    p.displayClientMessage(Component.literal("§7Bu gücün başka varyantı yok."), true);
                    return;
                }
            }
            case AWAKEN -> {
                if (pw != TitanPowers.Power.KURUCU || h == null || h.villager()) return;
                if (IdentityData.get(server).of(h.id()).blood() == Bloodline.ROYAL) {
                    p.displayClientMessage(Component.literal("§7Kraliyet kanı var, Kurucu'nun güçleri zaten açık."), true);
                    return;
                }
                if (powers.awakened(h.id())) {
                    powers.setAwakened(null);
                    if (holder != null) {
                        AbilityLoadout.sync(holder);
                        holder.displayClientMessage(Component.literal("§7Koordinat uykuya daldı."), false);
                    }
                } else if (holder != null) {
                    BloodOath.awaken(holder, null);
                } else {
                    powers.setAwakened(h.id());
                }
            }
            default -> {
                return;
            }
        }
        open(p);
    }
}
