package com.kesifbirligi;

import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Vector3f;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

/**
 * Kan yemini: uyanmamış Eldian Kurucu, kraliyet kanlı birine bakarken emir çarkından yemin ister; o da Kurucu'ya bakarken
 * kabul eder. İkisi 10 saniye 5 blok içinde kalırsa Koordinat kalıcı olarak uyanır (güç başkasına geçerse silinir).
 */
@Mod.EventBusSubscriber(modid = KesifBirligi.MODID)
public final class BloodOath {
    private static int offerTicks() {
        return Math.max(20, KbConfig.ticks(KbConfig.OATH_OFFER));
    }

    private static int ritualTicks() {
        return Math.max(20, KbConfig.ticks(KbConfig.OATH_RITUAL));
    }
    private static final double LOOK_RANGE = 8.0, RITUAL_RANGE = 5.0;
    private static final DustParticleOptions GOLD = new DustParticleOptions(new Vector3f(1.0F, 0.75F, 0.2F), 1.2F);

    private record Offer(UUID founder, long until) {}

    private static final class Ritual {
        final UUID royal;
        int ticks;

        Ritual(UUID royal) {
            this.royal = royal;
        }
    }

    /** Kraliyet kanlı -> teklif eden Kurucu. */
    private static final Map<UUID, Offer> OFFERS = new HashMap<>();
    /** Kurucu -> süren yemin. */
    private static final Map<UUID, Ritual> RITUALS = new HashMap<>();

    private BloodOath() {
    }

    private static boolean royalBlood(ServerPlayer p) {
        return IdentityData.get(p.server).of(p.getUUID()).blood() == Bloodline.ROYAL;
    }

    /** Kraliyet kanlı ortağın da bir titan gücü taşıması gerekir (dizideki Zeke gibi). */
    private static boolean titanUser(ServerPlayer p) {
        return !Titans.powersOf(p.server, p.getUUID()).isEmpty();
    }

    /** Kan yemini isteyebilir: Kurucu gücü var, Koordinat uyanmamış, kraliyet kanlı birine bakıyor. */
    @Nullable
    private static ServerPlayer requestTarget(ServerPlayer p) {
        if (!p.isAlive() || !KurucuEmir.holdsFounding(p) || KurucuEmir.isRoyal(p) || RITUALS.containsKey(p.getUUID())) return null;
        ServerPlayer look = looked(p);
        return look != null && royalBlood(look) ? look : null;
    }

    /** Kabul edebilir: kraliyet kanlı, bekleyen teklif var ve teklif eden Kurucu'ya bakıyor. */
    @Nullable
    private static ServerPlayer acceptTarget(ServerPlayer p) {
        Offer offer = OFFERS.get(p.getUUID());
        if (offer == null || !p.isAlive() || p.server.getTickCount() > offer.until()) return null;
        ServerPlayer look = looked(p);
        return look != null && look.getUUID().equals(offer.founder()) ? look : null;
    }

    public static boolean canRequest(ServerPlayer p) {
        return requestTarget(p) != null;
    }

    public static boolean canAccept(ServerPlayer p) {
        return acceptTarget(p) != null;
    }

    @Nullable
    private static ServerPlayer looked(ServerPlayer p) {
        Vec3 eye = p.getEyePosition();
        Vec3 dir = p.getLookAngle();
        Vec3 end = eye.add(dir.scale(LOOK_RANGE));
        AABB box = p.getBoundingBox().expandTowards(dir.scale(LOOK_RANGE)).inflate(1.0);
        EntityHitResult hit = ProjectileUtil.getEntityHitResult(p, eye, end, box,
                e -> e instanceof ServerPlayer other && other != p && !other.isSpectator(), LOOK_RANGE * LOOK_RANGE);
        return hit != null && hit.getEntity() instanceof ServerPlayer other ? other : null;
    }

    private static String name(ServerPlayer p) {
        return Titans.rpName(p.server, p.getUUID());
    }

    /** Çark 18: Kan Yemini İste. */
    public static void request(ServerPlayer p) {
        ServerPlayer royal = requestTarget(p);
        if (royal == null) {
            p.displayClientMessage(Component.literal("§c✖ Kan yemini için kraliyet kanlı birine bakmalısın."), true);
            return;
        }
        if (!titanUser(royal)) {
            p.displayClientMessage(Component.literal("§c✖ Kan yemini için kraliyet kanlı bir titan kullanıcısı lazım."), true);
            return;
        }
        OFFERS.put(royal.getUUID(), new Offer(p.getUUID(), p.server.getTickCount() + offerTicks()));
        p.displayClientMessage(Component.literal("§6✦ §f" + name(royal) + " kişisine kan yemini teklif ettin. §7(60 sn)"), true);
        royal.sendSystemMessage(Component.literal("§6✦ §f" + name(p) + " sana kan yemini teklif ediyor. §7Ona bakıp emir çarkından "
                + "§eKan Yeminini Kabul Et§7'i seç (" + offerTicks() / 20 + " saniye)."));
        royal.playNotifySound(SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.PLAYERS, 1.0F, 0.8F);
    }

    /** Çark 19: Kan Yeminini Kabul Et. */
    public static void accept(ServerPlayer p) {
        ServerPlayer founder = acceptTarget(p);
        if (founder == null) {
            p.displayClientMessage(Component.literal("§c✖ Teklif eden Kurucu'ya bakmalısın."), true);
            return;
        }
        if (!titanUser(p)) {
            OFFERS.remove(p.getUUID());
            p.displayClientMessage(Component.literal("§c✖ Kan yemini için titan kullanıcısı olmalısın."), true);
            return;
        }
        OFFERS.remove(p.getUUID());
        RITUALS.put(founder.getUUID(), new Ritual(p.getUUID()));
        String text = "§6✦ §fKan yemini başladı. §7" + ritualTicks() / 20 + " saniye birbirinizden ayrılmayın (5 blok).";
        p.displayClientMessage(Component.literal(text), true);
        founder.displayClientMessage(Component.literal(text), true);
    }

    @SubscribeEvent
    public static void tick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        MinecraftServer server = event.getServer();
        long now = server.getTickCount();
        if (now % 20 == 0) OFFERS.values().removeIf(o -> now > o.until());
        for (Iterator<Map.Entry<UUID, Ritual>> it = RITUALS.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<UUID, Ritual> e = it.next();
            ServerPlayer founder = server.getPlayerList().getPlayer(e.getKey());
            ServerPlayer royal = server.getPlayerList().getPlayer(e.getValue().royal);
            String broken = null;
            if (founder == null || royal == null || !founder.isAlive() || !royal.isAlive()) broken = "biri gitti";
            else if (founder.level() != royal.level() || founder.distanceTo(royal) > RITUAL_RANGE) broken = "birbirinizden uzaklaştınız";
            else if (!KurucuEmir.holdsFounding(founder)) broken = "Kurucu gücü artık sende değil";
            else if (!titanUser(royal)) broken = "kraliyet kanlının titan gücü kalmadı";
            if (broken != null) {
                it.remove();
                Component msg = Component.literal("§c✖ Kan yemini bozuldu: " + broken + ".");
                if (founder != null) founder.displayClientMessage(msg, true);
                if (royal != null) royal.displayClientMessage(msg, true);
                continue;
            }
            Ritual r = e.getValue();
            r.ticks++;
            bond((ServerLevel) founder.level(), founder, royal, r.ticks);
            if (r.ticks % 20 == 0 && r.ticks < ritualTicks()) {
                Component left = Component.literal("§6✦ Kan yemini §f" + (ritualTicks() - r.ticks) / 20 + " §6saniye");
                founder.displayClientMessage(left, true);
                royal.displayClientMessage(left, true);
            }
            if (r.ticks >= ritualTicks()) {
                it.remove();
                awaken(founder, royal);
            }
        }
    }

    /** İkisinin arasında altın parçacık bağı. */
    private static void bond(ServerLevel level, ServerPlayer a, ServerPlayer b, int ticks) {
        if (ticks % 2 != 0) return;
        Vec3 from = a.position().add(0.0, 1.2, 0.0), to = b.position().add(0.0, 1.2, 0.0);
        Vec3 d = to.subtract(from);
        int steps = Math.max(4, (int) (d.length() * 4.0));
        for (int i = 0; i <= steps; i++) {
            Vec3 at = from.add(d.scale((double) i / steps));
            level.sendParticles(GOLD, at.x, at.y + Math.sin(ticks * 0.3 + i * 0.5) * 0.15, at.z, 1, 0.0, 0.0, 0.0, 0.0);
        }
        if (ticks % 20 == 0) level.playSound(null, a.getX(), a.getY(), a.getZ(), SoundEvents.BEACON_AMBIENT, SoundSource.PLAYERS, 1.0F, 1.4F);
    }

    /** Koordinat uyanır (yeminle ya da admin komutuyla; royal null ise komut). */
    public static void awaken(ServerPlayer founder, @Nullable ServerPlayer royal) {
        TitanPowers.get(founder.server).setAwakened(founder.getUUID());
        AbilityLoadout.sync(founder);
        ServerLevel level = founder.serverLevel();
        double x = founder.getX(), y = founder.getY(), z = founder.getZ();
        level.playSound(null, x, y, z, Titans.sound("shifter.ymir_scream"), SoundSource.PLAYERS, 6.0F, 1.0F);
        level.playSound(null, x, y, z, SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 3.0F, 0.6F);
        for (ServerPlayer other : level.players()) {
            if (other.distanceToSqr(x, y, z) > 400.0 * 400.0) continue;
            for (int h = 0; h < 160; h += 2) {
                level.sendParticles(other, ParticleTypes.END_ROD, true, x, y + h, z, 2, 0.4, 0.8, 0.4, 0.01);
            }
            for (int line = 0; line < 12; line++) {
                double a = Math.PI * 2.0 * line / 12.0;
                for (int d = 4; d <= 60; d += 4) {
                    level.sendParticles(other, ParticleTypes.END_ROD, true, x + Math.cos(a) * d, y + 140.0 + d * 0.15,
                            z + Math.sin(a) * d, 1, 0.2, 0.2, 0.2, 0.0);
                }
            }
            level.sendParticles(other, GOLD, true, x, y + 1.0, z, 80, 1.5, 1.5, 1.5, 0.0);
        }
        founder.sendSystemMessage(Component.literal("§6§l✦ Koordinat uyandı! §fArtık Kurucu'nun bütün güçleri sende."));
        if (royal != null) royal.sendSystemMessage(Component.literal("§6✦ §fKanın " + name(founder) + " ile bağlandı, Koordinat uyandı."));
        for (ServerPlayer other : founder.server.getPlayerList().getPlayers()) {
            if (other != founder && other != royal) other.sendSystemMessage(Component.literal("§6✦ §fKoordinat uyandı..."));
        }
    }

    @SubscribeEvent
    public static void logout(PlayerEvent.PlayerLoggedOutEvent event) {
        UUID id = event.getEntity().getUUID();
        OFFERS.remove(id);
        OFFERS.values().removeIf(o -> o.founder().equals(id));
    }
}
