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
    public static final int GIVE = 0, TAKE = 1, VARIANT = 2, AWAKEN = 3, NAPE = 4, BREAK_CRYSTAL = 5, HARDENING = 6,
            STAMINA_FILL = 7, STAMINA_EMPTY = 8, CRYSTAL_TIME = 9, INJECT = 10, CLEAN = 11, UNPROTECT = 12,
            /** Köylü titanı: power alanında KoyluTitan.A_* * 100 + parametre gider. */
            VILLAGER = 13;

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
            int order = 0, awake = -1, crystal = -1, nape = -1;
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
                if (pw == TitanPowers.Power.SAVAS_CEKICI) {
                    if (holderEntity != null) nape = SavasCekiciTitan.napeState(holderEntity);
                    else if (villager) {
                        // Titan halindeki köylü: seçimi titanda saklanan kaydında
                        ShifterTitan vt = KoyluTitan.titanOf(server, h.id());
                        if (vt != null) nape = vt.villagerTags().contains(SavasCekiciTitan.NAPE_TAG) ? 3 : 0;
                    }
                }
                KristalUyku c = crystalOf(server, h.id());
                if (c != null) crystal = Math.max(0, (c.remaining() + 19) / 20);
            }
            rows.add(new Net.PanelRow(pw.ordinal(), holder, villager, online, order, variant, awake, crystal, nape));
        }
        List<Net.PanelPlayer> players = new ArrayList<>();
        for (ServerPlayer other : server.getPlayerList().getPlayers()) {
            int[] held = Titans.powersOf(server, other.getUUID()).stream().mapToInt(Enum::ordinal).toArray();
            int hardening = Titans.innateHardening(other) ? 2 : other.getTags().contains(JawTitan.HARDENING_TAG) ? 1 : 0;
            int stamina = ShifterStamina.isShifter(other)
                    ? Math.round(100.0F * ShifterStamina.get(other) / Math.max(1.0F, ShifterStamina.maxStamina(other))) : -1;
            players.add(new Net.PanelPlayer(other.getUUID(), Titans.rpName(server, other.getUUID()), held, KristalUyku.sealed(other), hardening,
                    stamina, other.getTags().contains(Titans.INJECTED)));
        }
        // Kontrol: gücü olan köylüler ve enjekte edilmişler
        List<Net.PanelVillager> villagers = new ArrayList<>();
        java.util.Set<UUID> listed = new java.util.HashSet<>();
        for (TitanPowers.Power pw : Titans.COMMAND_POWERS) {
            TitanPowers.Holder h = powers.map.get(pw);
            if (h == null || !h.villager() || !listed.add(h.id())) continue;
            ShifterTitan titan = KoyluTitan.titanOf(server, h.id());
            Entity v = titan != null ? titan : find(server, h.id());
            KoyluTitan.Settings cfg = KoyluTitan.settings(server, h.id());
            TitanPowers.Power body = KoyluTitan.body(server, h.id());
            float max = KoyluTitan.maxStamina(body);
            float stamina = titan != null ? titan.villagerStamina() : KoyluTitan.stamina(server, h.id());
            String name = titan != null ? titan.villagerName() : v != null ? v.getName().getString() : "Köylü";
            String status = titan == null ? "insan" : titan.puppet() != null ? "kontrol ediliyor"
                    : titan.founderCommand() != 0 ? "Kurucu emrinde" : KoyluTitan.orderName(titan.villagerOrder());
            villagers.add(new Net.PanelVillager(h.id(), pw.ordinal(), v == null ? "yüklü değil"
                    : v.getBlockX() + " " + v.getBlockY() + " " + v.getBlockZ(), name, cfg.mode, cfg.side, cfg.autoRevert,
                    Math.round(100.0F * stamina / max), titan != null, status, cfg.difficulty, KoyluTitan.hardeningState(server, h.id())));
        }
        // Gücü alınmış ama hâlâ titan halinde olan köylüler: titandan inene kadar listede kalır
        for (net.minecraft.server.level.ServerLevel level : server.getAllLevels()) {
            for (Entity e : level.getAllEntities()) {
                if (!(e instanceof ShifterTitan st) || !st.isVillagerTitan() || st.getShifter() == null || !listed.add(st.getShifter())) continue;
                float max = KoyluTitan.maxStamina(st.bodyPowerOf());
                KoyluTitan.Settings cfg = KoyluTitan.settings(server, st.getShifter());
                String status = (st.puppet() != null ? "kontrol ediliyor" : st.founderCommand() != 0 ? "Kurucu emrinde"
                        : KoyluTitan.orderName(st.villagerOrder())) + ", güçsüz";
                villagers.add(new Net.PanelVillager(st.getShifter(), st.bodyPowerOf().ordinal(),
                        st.getBlockX() + " " + st.getBlockY() + " " + st.getBlockZ(), st.villagerName() + " §7(güçsüz)", cfg.mode, cfg.side,
                        cfg.autoRevert, Math.round(100.0F * st.villagerStamina() / max), true, status, cfg.difficulty,
                        KoyluTitan.hardeningState(server, st.getShifter())));
            }
        }
        List<Net.PanelProtected> protectedList = new ArrayList<>();
        for (Dokunulmaz.Entry en : Dokunulmaz.list(server)) protectedList.add(new Net.PanelProtected(en.id(), en.name(), en.by()));
        List<Net.PanelInjected> injected = new ArrayList<>();
        for (Titans.Injected in : Titans.injectedList(server)) {
            injected.add(new Net.PanelInjected(in.id(), in.name(), in.source(), in.owner(), in.transforming()));
        }
        Net.CHANNEL.send(PacketDistributor.PLAYER.with(() -> p), new Net.PanelData(rows, players, powers.crystalSeconds(), villagers, injected, protectedList));
    }

    private static String variantName(TitanPowers.Power pw, Entity holder) {
        if (holder == null) return "?";
        if (pw == TitanPowers.Power.CENE) {
            int v = JawTitan.variantOf(holder);
            return v >= 0 && v < JawTitan.VARIANT_NAMES.length ? JawTitan.VARIANT_NAMES[v] : JawTitan.VARIANT_NAMES[0];
        }
        if (pw == TitanPowers.Power.KURUCU) {
            boolean royal = holder instanceof ServerPlayer sp && KurucuEmir.isRoyal(sp);
            if (royal) return holder.getTags().contains(KurucuEmir.YMIR_TAG) ? "Ymir" : "Eren";
            return KurucuTitan.friedaOf(holder) == 1 ? "Frieda" : "Kurucu Titan";
        }
        if (pw == TitanPowers.Power.SALDIRI) return SaldiriTitan.VARIANT_NAMES[SaldiriTitan.variantOf(holder)];
        if (pw == TitanPowers.Power.ZIRHLI) return ZirhliTitan.VARIANT_IDS[ZirhliTitan.variantOf(holder)];
        if (pw == TitanPowers.Power.SAVAS_CEKICI) {
            if (holder instanceof ServerPlayer sp && SavasCekiciTitan.awakenedFounder(sp)) return "iii (Kurucu)";
            return SavasCekiciTitan.VARIANT_NAMES[SavasCekiciTitan.variantOf(holder)];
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

    public static void action(ServerPlayer p, int action, int powerIndex, UUID target, UUID extra) {
        if (!p.hasPermissions(2)) return;
        if (action == STAMINA_FILL || action == STAMINA_EMPTY) {
            ServerPlayer t = p.server.getPlayerList().getPlayer(target);
            if (t != null && ShifterStamina.isShifter(t)) {
                ShifterStamina.set(t, action == STAMINA_FILL ? ShifterStamina.maxStamina(t) : 0.0F);
                p.displayClientMessage(Component.literal(action == STAMINA_FILL ? "§a✔ Dayanıklılık dolduruldu." : "§a✔ Dayanıklılık boşaltıldı."), true);
            }
            open(p);
            return;
        }
        if (action == CRYSTAL_TIME) {
            int sec = Math.max(10, Math.min(3600, powerIndex));
            TitanPowers.get(p.server).setCrystalSeconds(sec);
            open(p);
            return;
        }
        if (action == INJECT) {
            ServerPlayer t = p.server.getPlayerList().getPlayer(target);
            ServerPlayer src = extra.getMostSignificantBits() == 0L && extra.getLeastSignificantBits() == 0L ? null
                    : p.server.getPlayerList().getPlayer(extra);
            if (t != null) {
                String error = Titans.panelInject(t, src);
                p.displayClientMessage(Component.literal(error != null ? "§c✖ " + error : "§a✔ Enjekte edildi."), true);
            }
            open(p);
            return;
        }
        if (action == UNPROTECT) {
            p.displayClientMessage(Component.literal(Dokunulmaz.remove(p.server, target) ? "§a✔ Dokunulmazlık kaldırıldı." : "§7Bulunamadı."), true);
            open(p);
            return;
        }
        if (action == VILLAGER) {
            KoyluTitan.panel(p, target, powerIndex / 100, powerIndex % 100);
            // Kontrol Et: panel kapanır (istemci kapatır), yeniden açılmaz
            if (powerIndex / 100 != KoyluTitan.A_PUPPET) open(p);
            return;
        }
        if (action == CLEAN) {
            p.displayClientMessage(Component.literal(Titans.panelClean(p.server, target) ? "§a✔ Sıvı temizlendi." : "§7Bulunamadı."), true);
            open(p);
            return;
        }
        if (action == BREAK_CRYSTAL || action == HARDENING) {
            ServerPlayer t = p.server.getPlayerList().getPlayer(target);
            if (action == BREAK_CRYSTAL) {
                if (!KristalUyku.breakFor(p.server, target)) p.displayClientMessage(Component.literal("§7Kristal bulunamadı."), true);
                else p.displayClientMessage(Component.literal("§a✔ Kristal kırıldı."), true);
            } else if (t != null) {
                if (Titans.innateHardening(t)) {
                    p.displayClientMessage(Component.literal("§7Bu oyuncunun sertleşmesi doğuştan (Savaş Çekici ya da uyanmış Kurucu)."), true);
                } else if (t.getTags().contains(JawTitan.HARDENING_TAG)) {
                    t.removeTag(JawTitan.HARDENING_TAG);
                    t.displayClientMessage(Component.literal("§7Sertleşme yeteneğin kapandı."), false);
                } else {
                    t.addTag(JawTitan.HARDENING_TAG);
                    t.displayClientMessage(Component.literal("§bSertleşme yeteneğin açıldı."), false);
                }
            }
            open(p);
            return;
        }
        if (powerIndex < 0 || powerIndex >= TitanPowers.Power.values().length) return;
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
                    boolean shifted = h != null && h.villager() && KoyluTitan.titanOf(server, h.id()) != null;
                    p.displayClientMessage(Component.literal(shifted ? "§7Köylü titan halinde. Titandan inince değiştirebilirsin."
                            : "§c✖ Sahibi çevrimiçi değil."), true);
                    return;
                }

                if (pw == TitanPowers.Power.CENE) {
                    // Panel yönetici aracı: Wildmutt dahil bütün varyantlar döner (rastgele verilişte Wildmutt çıkmaz)
                    int next = (Math.max(0, JawTitan.variantOf(e)) + 1) % JawTitan.VARIANT_IDS.length;
                    JawTitan.setVariantTag(e, next);
                } else if (pw == TitanPowers.Power.SAVAS_CEKICI) {
                    SavasCekiciTitan.setVariantTag(e, 1 - SavasCekiciTitan.variantOf(e));
                } else if (pw == TitanPowers.Power.ZIRHLI) {
                    ZirhliTitan.setVariantTag(e, 1 - ZirhliTitan.variantOf(e));
                } else if (pw == TitanPowers.Power.SALDIRI) {
                    SaldiriTitan.setVariantTag(e, (SaldiriTitan.variantOf(e) + 1) % SaldiriTitan.VARIANT_NAMES.length);
                } else if (pw == TitanPowers.Power.KURUCU) {
                    if (e instanceof ServerPlayer sp && KurucuEmir.isRoyal(sp)) {
                        // Kraliyet kanlı ya da uyanmış: Eren ↔ Ymir
                        if (e.getTags().contains(KurucuEmir.YMIR_TAG)) e.removeTag(KurucuEmir.YMIR_TAG);
                        else e.addTag(KurucuEmir.YMIR_TAG);
                    } else if (e.getTags().contains(KurucuTitan.FRIEDA_TAG)) {
                        // Uyanmamış Kurucu ve köylü Kurucu: Kurucu Titan ↔ Frieda
                        e.removeTag(KurucuTitan.FRIEDA_TAG);
                    } else {
                        e.addTag(KurucuTitan.FRIEDA_TAG);
                    }
                    if (holder != null) AbilityLoadout.sync(holder);
                } else {
                    p.displayClientMessage(Component.literal("§7Bu gücün başka varyantı yok."), true);
                    return;
                }
            }
            case NAPE -> {
                // Oyuncu ya da köylü sahibi: seçim kişinin etiketinde saklanır
                Entity napeOwner = holder != null ? holder : h != null && h.villager() ? find(server, h.id()) : null;
                if (pw != TitanPowers.Power.SAVAS_CEKICI || napeOwner == null) {
                    boolean shifted = h != null && h.villager() && KoyluTitan.titanOf(server, h.id()) != null;
                    p.displayClientMessage(Component.literal(shifted ? "§7Köylü titan halinde. Titandan inince değiştirebilirsin."
                            : "§c✖ Savaş Çekici'nin sahibi çevrimiçi olmalı (köylüyse yüklü olmalı)."), true);
                    return;
                }
                if (napeOwner instanceof ServerPlayer sp && SavasCekiciTitan.awakenedFounder(sp)) {
                    p.displayClientMessage(Component.literal("§7Uyanmış Kurucu'da ense her zaman bedende."), true);
                    return;
                }
                boolean inBody = napeOwner.getTags().contains(SavasCekiciTitan.NAPE_TAG);
                napeOwner.removeTag(SavasCekiciTitan.COCOON_TAG);
                if (inBody) napeOwner.removeTag(SavasCekiciTitan.NAPE_TAG);
                else napeOwner.addTag(SavasCekiciTitan.NAPE_TAG);
                if (napeOwner instanceof ServerPlayer sp) {
                    sp.displayClientMessage(Component.literal("§7Savaş Çekici bedeninde artık " + (inBody ? "koza çıkacak." : "ense bedende olacak.")), false);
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
