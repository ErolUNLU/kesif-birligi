package com.kesifbirligi;

import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.entity.PartEntity;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundSource;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.network.PacketDistributor;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Kurucu emirleri: kraliyet kanlı Kurucu, titan halinde (Kurucu II, Ymir: 9 emir modu) ya da insan halinde (emir çarkı)
 * bütün titanlara emir verir, saf ya da titan kullanıcısı fark etmez. 1 Dur, 2 Serbest, 3 Gel, 4 Saldır, 5 Titanlar menüsü.
 * Menüden seçilen titanlara menzil olmadan, seçim yoksa Kurucu II'de 250, Ymir'de 300 blok içindekilere gider.
 */
@Mod.EventBusSubscriber(modid = KesifBirligi.MODID)
public final class KurucuEmir {
    /** Emir veren titan bedeni (Kurucu II, Ymir). */
    public interface Founder {
        double commandRange();
    }

    /** Kraliyet kanlı Kurucu'nun seçtiği form: varsa Ymir, yoksa Eren (Kurucu II). */
    public static final String YMIR_TAG = "kb_kurucu_ymir";
    public static final int STOP = 1, FREE = 2, COME = 3, ATTACK = 4, MENU = 5, SUMMON = 6, GUARDS = 7, FORTRESS = 8;
    private static final int SUMMON_COOLDOWN = 1200;
    private static final String[] WORDS = {"", "Dur", "Gel", "Saldır"};

    private static final class State {
        boolean hud;
        final Set<UUID> selected = new HashSet<>();
        /** Emir altındaki titanlar. */
        final Set<UUID> controlled = new HashSet<>();
        /** Saldır emrindeki titan kullanıcısı -> hedefi. */
        final Map<UUID, UUID> targets = new HashMap<>();
        /** Muhafızlar açık: emrindeki saf titanlar Kurucu'nun etrafında halka olur. */
        boolean guards;
        long summonReady;
        /** Titanlar menüsü modu: false sadece seçililere, true seçililer hariç menzildekilere. */
        boolean exclude;
    }

    /** Ekrana gönderilen son durum (sadece değişince gönderilir). */
    private static final Map<UUID, Integer> LAST_FLAGS = new HashMap<>();

    private static final Map<UUID, State> STATES = new HashMap<>();

    private KurucuEmir() {
    }

    private static State state(ServerPlayer p) {
        return STATES.computeIfAbsent(p.getUUID(), u -> new State());
    }

    // ---------- Kimler kullanabilir ----------

    public static boolean holdsFounding(ServerPlayer p) {
        return Titans.powersOf(p.server, p.getUUID()).contains(TitanPowers.Power.KURUCU);
    }

    /** Kraliyet kanlı ya da kan yeminiyle Koordinat'ı uyanmış Kurucu (Kurucu'nun bütün güçleri açık). */
    public static boolean isRoyal(ServerPlayer p) {
        return awakened(p.server, p.getUUID());
    }

    public static boolean awakened(MinecraftServer server, UUID id) {
        return IdentityData.get(server).of(id).blood() == Bloodline.ROYAL || TitanPowers.get(server).awakened(id);
    }

    /** Kraliyet kanlı Kurucu: insan halinde ya da Kurucu II / Ymir'in içindeyken (15 blokluk formda değil). */
    public static boolean canCommand(ServerPlayer p) {
        if (!p.isAlive() || !holdsFounding(p) || !isRoyal(p) || Titans.inTitanForm(p)) return false;
        // Kraliyet kanlı Kurucu her bedende (yetenek ekranından emirleri başka bir titana koyduysa) emir verebilir
        return true;
    }

    public static double range(ServerPlayer p) {
        if (p.getVehicle() instanceof ShifterTitan t && t.isShifter(p) && t instanceof Founder f) return f.commandRange();
        return p.getTags().contains(YMIR_TAG) ? 300.0 : 250.0;
    }

    /** Başka bir Kurucu emir ekranını açtıysa diğerlerinin titan emirleri susar. */
    public static boolean otherCommanding(ServerPlayer p) {
        for (Map.Entry<UUID, State> e : STATES.entrySet()) {
            if (e.getValue().hud && !e.getKey().equals(p.getUUID())) return true;
        }
        return false;
    }

    /** Kraliyet kısayolları (Titan: Dur/Takip/Saldır/Serbest/Titanlarım) Kurucu'da doğrudan Kurucu emri olur, ekran kapalıyken bile. */
    public static void shortcut(ServerPlayer p, int orderId) {
        if (!canCommand(p)) return;
        switch (orderId) {
            case 8 -> stop(p);
            case 9 -> come(p);
            case 10 -> attack(p);
            case 11 -> free(p);
            case 12 -> sendList(p);
            default -> {
            }
        }
    }

    public static boolean hudOpen(ServerPlayer p) {
        State s = STATES.get(p.getUUID());
        return s != null && s.hud;
    }

    // ---------- Emir ekranı ----------

    /** Titan halinde 9, insan halinde emir çarkı: emir ekranını açar/kapatır. */
    public static void toggleHud(ServerPlayer p) {
        if (!canCommand(p)) {
            p.displayClientMessage(Component.literal(holdsFounding(p) && !isRoyal(p)
                    ? "§c✖ Koordinat uyanmadı: kraliyet kanlı birinden kan yemini almalısın."
                    : "§c✖ Kurucu emirleri için kraliyet kanlı Kurucu olmalısın."), true);
            return;
        }
        State s = state(p);
        s.hud = !s.hud;
        sync(p);
        p.displayClientMessage(Component.literal(s.hud ? "§6✦ Kurucu emirleri açık §7(1 Dur, 2 Serbest, 3 Gel, 4 Saldır, 5 Titanlar, 6 Çağır, 7 Muhafızlar, 9 Kapat)"
                : "§7Kurucu emirleri kapandı."), true);
    }

    /** Ekran bayrakları: 1 Kurucu, 2 kraliyet kanı, 4 muhafızlar açık. */
    private static int flags(ServerPlayer p) {
        State s = STATES.get(p.getUUID());
        int f = 0;
        if (holdsFounding(p)) f |= 1;
        if (isRoyal(p)) f |= 2;
        if (s != null && s.guards) f |= 4;
        return f;
    }

    private static void sync(ServerPlayer p) {
        State s = STATES.get(p.getUUID());
        int f = flags(p);
        LAST_FLAGS.put(p.getUUID(), f);
        int summon = s == null ? 0 : (int) Math.max(0, s.summonReady - p.server.getTickCount());
        Net.CHANNEL.send(PacketDistributor.PLAYER.with(() -> p),
                new Net.KurucuHud(s != null && s.hud, s == null ? 0 : s.selected.size(), (int) range(p), f, summon));
    }

    /** Emir tuşu (1-5); 9 ekranı kapatır. */
    public static void command(@Nullable ServerPlayer p, int slot) {
        if (p == null) return;
        if (slot == 9) {
            if (hudOpen(p)) toggleHud(p);
            return;
        }
        if (!hudOpen(p)) return;
        if (!canCommand(p)) {
            state(p).hud = false;
            sync(p);
            return;
        }
        switch (slot) {
            case STOP -> stop(p);
            case FREE -> free(p);
            case COME -> come(p);
            case ATTACK -> attack(p);
            case MENU -> sendList(p);
            case SUMMON -> summon(p);
            case GUARDS -> toggleGuards(p);
            case FORTRESS -> {
                if (p.getVehicle() instanceof KurucuDevTitan dev && dev.isShifter(p)) dev.startCrystalFortress(p);
                else p.displayClientMessage(Component.literal("§c✖ Kristal kale sadece Kurucu Titan'ın dev bedeninde kurulabilir."), true);
            }
            default -> {
            }
        }
    }

    // ---------- Emirler ----------

    /** Kurucu'nun kendi bedeni ya da kendi saf titan hali emir almaz. */
    private static boolean own(ServerPlayer p, Entity e) {
        if (e == p.getVehicle()) return true;
        if (e instanceof ShifterTitan st && st.isShifter(p)) return true;
        return e instanceof PureTitan pt && p.getUUID().equals(pt.getHuman());
    }

    private static boolean commandable(Entity e) {
        if (!e.isAlive()) return false;
        if (e instanceof PureTitan) return true;
        return e instanceof ShifterTitan st && st.getShifter() != null && !st.isDefeated();
    }

    /** Emrin gideceği titanlar: seçililer (menzilsiz) ya da menzildeki bütün titanlar. */
    private static List<Entity> targets(ServerPlayer p) {
        State s = state(p);
        List<Entity> out = new ArrayList<>();
        if (!s.selected.isEmpty() && !s.exclude) {
            for (Iterator<UUID> it = s.selected.iterator(); it.hasNext(); ) {
                Entity e = find(p.server, it.next());
                if (e == null || !e.isAlive()) {
                    it.remove();
                    continue;
                }
                if (!own(p, e) && commandable(e)) out.add(e);
            }
            if (out.isEmpty()) {
                p.displayClientMessage(Component.literal("§c✖ Seçtiğin titanlar artık yok. Titanlar menüsünden yeniden seç."), true);
                sync(p);
            }
            return out;
        }
        double r = range(p);
        AABB box = p.getBoundingBox().inflate(r);
        for (Entity e : p.serverLevel().getEntities((Entity) null, box, e -> e instanceof PureTitan || e instanceof ShifterTitan)) {
            if (own(p, e) || !commandable(e) || e.distanceToSqr(p) > r * r) continue;
            if (s.exclude && s.selected.contains(e.getUUID())) continue;
            out.add(e);
        }
        if (out.isEmpty()) p.displayClientMessage(Component.literal("§c✖ " + (int) r + " blok içinde emir verebileceğin bir titan yok."), true);
        return out;
    }

    /** Kurucu'nun yeri (titanın içindeyse titanın ayakları). */
    private static Vec3 founderPos(ServerPlayer p) {
        Entity v = p.getVehicle();
        return v instanceof ShifterTitan ? v.position() : p.position();
    }

    private static void notifyShifter(ShifterTitan st, String text) {
        if (st.getControllingPassenger() instanceof ServerPlayer sp) {
            sp.displayClientMessage(Component.literal("§6✦ Kurucu Titan sana emretti: §f" + text), true);
        }
    }

    private static void stop(ServerPlayer p) {
        List<Entity> list = targets(p);
        if (list.isEmpty()) return;
        State s = state(p);
        endGuards(p, s);
        for (Entity e : list) {
            if (e instanceof PureTitan t) {
                t.applyFounder(p.getUUID());
                t.setOrderTarget(null);
                t.setTarget(null);
                t.setMode(PureTitan.STAY);
                t.getNavigation().stop();
            } else if (e instanceof ShifterTitan st) {
                st.setFounderCommand(1, st.position());
                s.targets.remove(st.getUUID());
                notifyShifter(st, "Dur!");
            }
            s.controlled.add(e.getUUID());
        }
        Titans.command(p, Titans.sound("command.stop"), 1.0F, "Durun.");
        report(p, "Dur", list.size());
    }

    private static void free(ServerPlayer p) {
        List<Entity> list = targets(p);
        if (list.isEmpty()) return;
        State s = state(p);
        for (Entity e : list) {
            release(e, p.getUUID());
            s.controlled.remove(e.getUUID());
            s.targets.remove(e.getUUID());
        }
        if (s.guards && s.selected.isEmpty()) {
            s.guards = false;
            sync(p);
        }
        Titans.command(p, Titans.sound("command.continue"), 1.0F, "Serbestsiniz.");
        report(p, "Serbest", list.size());
    }

    private static void come(ServerPlayer p) {
        List<Entity> list = targets(p);
        if (list.isEmpty()) return;
        State s = state(p);
        endGuards(p, s);
        Vec3 at = founderPos(p);
        for (Entity e : list) {
            if (e instanceof PureTitan t) {
                t.applyFounder(p.getUUID());
                t.setOrderTarget(null);
                t.setTarget(null);
                t.setMode(PureTitan.FOLLOW);
            } else if (e instanceof ShifterTitan st) {
                st.setFounderCommand(2, at);
                s.targets.remove(st.getUUID());
                notifyShifter(st, "Yanıma gel!");
            }
            s.controlled.add(e.getUUID());
        }
        Titans.command(p, SoundEvents.RAVAGER_STUNNED, 0.9F, "Gelin.");
        report(p, "Gel", list.size());
    }

    private static void attack(ServerPlayer p) {
        LivingEntity look = look(p, range(p));
        if (look == null) {
            p.displayClientMessage(Component.literal("§c✖ Saldırılacak bir hedefe bakmıyorsun."), true);
            return;
        }
        List<Entity> list = targets(p);
        list.remove(look);
        if (list.isEmpty()) return;
        State s = state(p);
        endGuards(p, s);
        for (Entity e : list) {
            if (e instanceof PureTitan t) {
                t.applyFounder(p.getUUID());
                t.setMode(PureTitan.FOLLOW);
                t.setOrderTarget(look.getUUID());
                if (t.getHeld() < 0) t.orderAttack(look);
            } else if (e instanceof ShifterTitan st) {
                st.setFounderCommand(3, look.position());
                s.targets.put(st.getUUID(), look.getUUID());
                notifyShifter(st, "Saldır: " + look.getDisplayName().getString() + "!");
            }
            s.controlled.add(e.getUUID());
        }
        Titans.command(p, null, 1.0F, "Öldürün: " + look.getDisplayName().getString() + ".");
        report(p, "Saldır", list.size());
    }

    /** Başka bir emir verilince muhafızlar dağılır. */
    private static void endGuards(ServerPlayer p, State s) {
        if (!s.guards) return;
        s.guards = false;
        sync(p);
    }

    private static void report(ServerPlayer p, String word, int count) {
        State s = state(p);
        String where = s.selected.isEmpty() ? (int) range(p) + " blok içindeki"
                : s.exclude ? (int) range(p) + " blok içindeki seçili olmayan" : "seçili";
        p.displayClientMessage(Component.literal("§6✦ " + word + " §8» §f" + where + " " + count + " titan"), true);
    }

    /** Bakılan hedef: Kurucu'nun kendi bedeni ve parçaları atlanır; titan içindeki oyuncu yerine titanın kendisi. */
    @Nullable
    private static LivingEntity look(ServerPlayer p, double range) {
        Vec3 eye = p.getEyePosition();
        Vec3 dir = p.getLookAngle();
        Vec3 end = eye.add(dir.scale(range));
        AABB box = p.getBoundingBox().expandTowards(dir.scale(range)).inflate(2.0);
        EntityHitResult hit = ProjectileUtil.getEntityHitResult(p, eye, end, box, e -> {
            if (e == p || e.isSpectator() || !e.isPickable()) return false;
            Entity root = e instanceof PartEntity<?> part ? part.getParent() : e;
            if (root instanceof Player pl && pl.getVehicle() instanceof ShifterTitan st && st.isShifter(pl)) root = st;
            return root != p.getVehicle() && !own(p, root);
        }, range * range);
        if (hit == null) return null;
        Entity e = hit.getEntity();
        if (e instanceof PartEntity<?> part) e = part.getParent();
        if (e instanceof Player pl && pl.getVehicle() instanceof ShifterTitan st && st.isShifter(pl)) e = st;
        return e instanceof LivingEntity l ? l : null;
    }

    /** Emri kaldırır: saf titan eski haline, titan kullanıcısı serbest kalır. */
    private static void release(@Nullable Entity e, UUID founder) {
        if (e instanceof PureTitan t) {
            if (founder.equals(t.getFounder())) t.releaseFounder();
        } else if (e instanceof ShifterTitan st && st.founderLocked()) {
            st.setFounderCommand(0, null);
            notifyShifter(st, "§aserbestsin.");
        }
    }

    /**
     * Kaydedilmiş Kurucu emriyle yüklenen saf titan: Kurucu çevrimiçi ve emredebiliyorsa emir listesine geri eklenir.
     * false dönerse titan emirden çıkmalıdır.
     */
    public static boolean reclaim(PureTitan t, UUID founder) {
        MinecraftServer server = t.getServer();
        if (server == null) return false;
        ServerPlayer p = server.getPlayerList().getPlayer(founder);
        if (p == null || !p.isAlive() || !holdsFounding(p) || !isRoyal(p)) return false;
        state(p).controlled.add(t.getUUID());
        return true;
    }

    private static void releaseAll(MinecraftServer server, UUID founder, State s) {
        for (UUID id : s.controlled) release(find(server, id), founder);
        s.controlled.clear();
        s.targets.clear();
        s.guards = false;
    }

    @Nullable
    private static Entity find(MinecraftServer server, UUID id) {
        for (ServerLevel level : server.getAllLevels()) {
            Entity e = level.getEntity(id);
            if (e != null) return e;
        }
        return null;
    }

    @Nullable
    private static Entity findById(MinecraftServer server, int id) {
        for (ServerLevel level : server.getAllLevels()) {
            Entity e = level.getEntity(id);
            if (e != null) return e;
        }
        return null;
    }

    // ---------- Tik ----------

    @SubscribeEvent
    public static void tick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        MinecraftServer server = event.getServer();
        if (server.getTickCount() % 20 == 0) {
            // Kurucu olduğunu ve kanını istemci bilsin (Yollar görüşü, emir ekranı)
            for (ServerPlayer p : server.getPlayerList().getPlayers()) {
                Integer last = LAST_FLAGS.get(p.getUUID());
                if (last == null || last != flags(p)) {
                    // Kan ya da uyanış değişince yetenek ekranı da güncellenir (Eldian/kraliyet yetenekleri)
                    if (last != null && (last & 2) != (flags(p) & 2)) AbilityLoadout.sync(p);
                    sync(p);
                }
            }
        }
        if (STATES.isEmpty()) return;
        boolean slow = server.getTickCount() % 10 == 0;
        for (Iterator<Map.Entry<UUID, State>> it = STATES.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<UUID, State> entry = it.next();
            State s = entry.getValue();
            ServerPlayer p = server.getPlayerList().getPlayer(entry.getKey());
            if (p != null && s.guards && slow) tickGuards(p, s);
            if (p == null) {
                releaseAll(server, entry.getKey(), s);
                it.remove();
                continue;
            }
            boolean able = p.isAlive() && holdsFounding(p) && isRoyal(p);
            if (!able) {
                // Güç ya da kan gitti, ya da öldü: bütün emirler kalkar
                if (!s.controlled.isEmpty()) releaseAll(server, p.getUUID(), s);
                if (s.hud) {
                    s.hud = false;
                    sync(p);
                }
                continue;
            }
            if (s.hud && slow && !canCommand(p)) {
                s.hud = false;
                sync(p);
            }
            tickControlled(p, s, slow);
        }
    }

    private static void tickControlled(ServerPlayer p, State s, boolean slow) {
        if (s.controlled.isEmpty()) return;
        Vec3 at = founderPos(p);
        for (Iterator<UUID> it = s.controlled.iterator(); it.hasNext(); ) {
            UUID id = it.next();
            Entity e = p.serverLevel().getEntity(id);
            if (e == null && slow) e = find(p.server, id);
            if (e == null) {
                if (slow) {
                    it.remove();
                    s.targets.remove(id);
                }
                continue;
            }
            if (e instanceof ShifterTitan st) {
                int cmd = st.founderCommand();
                if (cmd == 0 || !e.isAlive() || st.getShifter() == null || st.isDefeated()) {
                    if (cmd != 0) st.setFounderCommand(0, null);
                    it.remove();
                    s.targets.remove(id);
                    continue;
                }
                if (cmd == 2) {
                    st.setFounderCommand(2, at);
                } else if (cmd == 3) {
                    UUID targetId = s.targets.get(id);
                    Entity target = targetId == null ? null : st.level() instanceof ServerLevel sl ? sl.getEntity(targetId) : null;
                    if (!(target instanceof LivingEntity l) || !l.isAlive() || l.isDeadOrDying()) {
                        // Hedef öldü: titan olduğu yerde bekler
                        st.setFounderCommand(1, st.position());
                        s.targets.remove(id);
                        if (target != null) p.displayClientMessage(Component.literal("§6✦ §aHedef öldürüldü."), true);
                    } else {
                        st.setFounderCommand(3, target.position());
                    }
                }
            } else if (e instanceof PureTitan t) {
                if (!t.isAlive() || !p.getUUID().equals(t.getFounder())) {
                    it.remove();
                    continue;
                }
                if (!slow || t.getOrderTarget() == null) continue;
                Entity target = t.level() instanceof ServerLevel sl ? sl.getEntity(t.getOrderTarget()) : null;
                if (!(target instanceof LivingEntity l) || !l.isAlive() || l.isDeadOrDying()) {
                    t.setOrderTarget(null);
                    t.setTarget(null);
                } else if (t.getTarget() == null && t.getHeld() < 0) {
                    // Hedef saf titanın kovalama menzilinden (160) uzaksa önce yürüyerek yaklaşır
                    if (t.distanceToSqr(l) < 150.0 * 150.0) t.orderAttack(l);
                    else t.getNavigation().moveTo(l, 1.0);
                }
            } else {
                it.remove();
            }
        }
    }

    @SubscribeEvent
    public static void logout(PlayerEvent.PlayerLoggedOutEvent event) {
        LAST_FLAGS.remove(event.getEntity().getUUID());
        if (!(event.getEntity() instanceof ServerPlayer p)) return;
        State s = STATES.remove(p.getUUID());
        if (s != null) releaseAll(p.server, p.getUUID(), s);
    }

    // ---------- Kurucu'nun korunması ----------

    /** Kurucu Titan gücünü taşıyan oyuncu ya da onun titan bedeni (üç form). */
    public static boolean isFounder(@Nullable Entity e) {
        if (e == null || e.level().isClientSide() || e.getServer() == null) return false;
        UUID id = e instanceof ShifterTitan st ? st.getShifter() : e instanceof Player ? e.getUUID() : null;
        // Sadece kraliyet kanlı Kurucu korunur (Eldian Kurucu'ya saf titanlar dokunabilir)
        return id != null && Titans.powersOf(e.getServer(), id).contains(TitanPowers.Power.KURUCU)
                && awakened(e.getServer(), id);
    }

    /** Kurucu'nun kendisi (oyuncu) ya da bedeninin içindeki oyuncu. */
    @Nullable
    private static ServerPlayer founderPlayer(Entity e) {
        if (e instanceof ServerPlayer sp) return sp;
        if (e instanceof ShifterTitan st && st.getControllingPassenger() instanceof ServerPlayer sp) return sp;
        if (e instanceof ShifterTitan st && st.getShifter() != null && e.getServer() != null) {
            return e.getServer().getPlayerList().getPlayer(st.getShifter());
        }
        return null;
    }

    /** Saf titanlar Kurucu'ya hiçbir şekilde hasar veremez; Kurucu'ya hasar vereni menzildeki saf titanlar öldürür. */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void founderAttacked(LivingAttackEvent event) {
        LivingEntity victim = event.getEntity();
        if (victim.level().isClientSide() || !isFounder(victim)) return;
        Entity attacker = event.getSource().getEntity();
        if (attacker instanceof PureTitan) {
            event.setCanceled(true);
            return;
        }
        punish(victim, attacker);
    }

    /** Ense ya da göz parçasına vuruş (ShifterPart): bedenin kendisine LivingAttackEvent gelmez. */
    public static void founderPartHit(ShifterTitan titan, net.minecraft.world.damagesource.DamageSource source) {
        if (!isFounder(titan)) return;
        punish(titan, source.getEntity());
    }

    /** Başka bir titanın vuruşu (ShifterTitan.hurt olayı tetiklemez). */
    public static void founderBodyHit(ShifterTitan titan, Entity attacker) {
        if (isFounder(titan)) punish(titan, attacker);
    }

    private static void punish(Entity victim, @Nullable Entity attacker) {
        if (!(attacker instanceof LivingEntity living) || !attacker.isAlive() || !(victim.level() instanceof ServerLevel sl)) return;
        if (isFounder(attacker) || attacker == victim || attacker.getVehicle() == victim) return;
        // Titanın içindeki oyuncu yerine titanın kendisi kovalanır
        LivingEntity target = living;
        if (attacker instanceof Player pl && pl.getVehicle() instanceof ShifterTitan st && st.isShifter(pl)) target = st;
        else if (attacker instanceof Player pl && pl.getVehicle() instanceof PureTitan pt && pt.isHuman(pl)) target = pt;
        ServerPlayer founder = founderPlayer(victim);
        double r = founder != null ? range(founder) : 250.0;
        Vec3 at = victim.position();
        int count = 0;
        for (PureTitan t : sl.getEntitiesOfClass(PureTitan.class, new AABB(at, at).inflate(r))) {
            if (t == target || !t.isAlive() || t.distanceToSqr(at) > r * r) continue;
            t.punish(target);
            count++;
        }
        if (count > 0 && founder != null && founder.server.getTickCount() % 20 == 0) {
            founder.displayClientMessage(Component.literal("§6✦ §f" + count + " saf titan sana saldırana yöneldi: §c" + target.getDisplayName().getString()), true);
        }
    }

    // ---------- Çağır, Muhafızlar, Yok et ----------

    /** 6 Çağır: Kurucu'nun etrafında 3 saf titan çıkar, hemen emrine girer (60 sn bekleme). */
    private static void summon(ServerPlayer p) {
        State s = state(p);
        long now = p.server.getTickCount();
        if (now < s.summonReady) {
            p.displayClientMessage(Component.literal("§c✖ Çağır için " + (s.summonReady - now + 19) / 20 + " saniye beklemelisin."), true);
            return;
        }
        ServerLevel sl = p.serverLevel();
        Vec3 at = founderPos(p);
        Entity body = p.getVehicle();
        double dist = 12.0 + (body != null ? body.getBbWidth() * 2.0 : 0.0);
        int made = 0;
        for (int i = 0; i < 3; i++) {
            double a = Math.PI * 2.0 * i / 3.0 + sl.random.nextDouble() * 0.6;
            int x = (int) Math.floor(at.x + Math.cos(a) * dist), z = (int) Math.floor(at.z + Math.sin(a) * dist);
            int y = sl.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
            PureTitan t = KesifBirligi.PURE_TITAN.get().create(sl);
            if (t == null) continue;
            t.moveTo(x + 0.5, y, z + 0.5, sl.random.nextFloat() * 360.0F, 0.0F);
            t.finalizeSpawn(sl, sl.getCurrentDifficultyAt(t.blockPosition()), MobSpawnType.MOB_SUMMONED, null, null);
            sl.addFreshEntity(t);
            t.applyFounder(p.getUUID());
            t.setMode(PureTitan.FOLLOW);
            s.controlled.add(t.getUUID());
            ShiftBoltClient.strike(sl, x + 0.5, y, z + 0.5);
            sl.sendParticles(ParticleTypes.CLOUD, x + 0.5, y + 3.0, z + 0.5, 80, 2.0, 4.0, 2.0, 0.05);
            sl.playSound(null, x + 0.5, y, z + 0.5, Titans.sound("titan.shift"), SoundSource.HOSTILE, 6.0F, 0.8F);
            made++;
        }
        if (made == 0) return;
        s.summonReady = now + SUMMON_COOLDOWN;
        sync(p);
        Titans.command(p, Titans.sound("command.stop"), 0.7F, "Gelin, çocuklarım.");
    }

    /** 7 Muhafızlar: emrindeki saf titanlar Kurucu'nun etrafında halka olur, yaklaşan herkese saldırır (tekrar basınca biter). */
    private static void toggleGuards(ServerPlayer p) {
        State s = state(p);
        if (s.guards) {
            s.guards = false;
            sync(p);
            for (UUID id : s.controlled) {
                if (p.serverLevel().getEntity(id) instanceof PureTitan t && t.getMode() == PureTitan.GUARD) {
                    t.setGuard(null);
                    t.setMode(PureTitan.FOLLOW);
                }
            }
            Titans.tell(p, "§fMuhafızlar dağıldı, peşinden geliyorlar.");
            return;
        }
        // Muhafızlar da diğer emirler gibi: seçililer (ya da seçililer hariç) veya menzildeki saf titanlar
        List<Entity> list = targets(p);
        if (list.isEmpty()) return;
        int count = 0;
        for (Entity e : list) {
            if (!(e instanceof PureTitan t)) continue;
            t.applyFounder(p.getUUID());
            t.setOrderTarget(null);
            t.setTarget(null);
            s.controlled.add(t.getUUID());
            count++;
        }
        if (count == 0) {
            p.displayClientMessage(Component.literal("§c✖ Muhafız olabilecek saf titan yok (titan kullanıcıları muhafız olmaz)."), true);
            return;
        }
        s.guards = true;
        sync(p);
        Titans.command(p, Titans.sound("command.stop"), 0.8F, "Beni koruyun.");
    }

    /** Muhafızlar: her titan Kurucu'nun etrafındaki halkada nöbet tutar (yer Kurucu'yla birlikte kayar), yaklaşanlara saldırır. */
    private static void tickGuards(ServerPlayer p, State s) {
        ServerLevel sl = p.serverLevel();
        Vec3 at = founderPos(p);
        List<PureTitan> guards = new ArrayList<>();
        for (UUID id : s.controlled) {
            if (sl.getEntity(id) instanceof PureTitan t && t.isAlive() && p.getUUID().equals(t.getFounder())) guards.add(t);
        }
        if (guards.isEmpty()) {
            s.guards = false;
            sync(p);
            return;
        }
        Entity body = p.getVehicle();
        double ring = 10.0 + (body != null ? body.getBbWidth() : 0.0);
        for (int i = 0; i < guards.size(); i++) {
            PureTitan t = guards.get(i);
            double a = Math.PI * 2.0 * i / guards.size();
            double r = ring + t.getBbWidth();
            net.minecraft.core.BlockPos spot = net.minecraft.core.BlockPos.containing(at.x + Math.cos(a) * r, at.y, at.z + Math.sin(a) * r);
            t.setGuard(spot);
            if (t.getMode() != PureTitan.GUARD) {
                t.setOrderTarget(null);
                t.setMode(PureTitan.GUARD);
            }
        }
    }

    /** Titanlar menüsündeki Yok et: emrindeki saf titanlar buhar olup kaybolur. */
    private static void despawn(ServerPlayer p, State s) {
        int count = 0;
        for (UUID id : new ArrayList<>(s.controlled)) {
            Entity e = find(p.server, id);
            if (!(e instanceof PureTitan t) || !p.getUUID().equals(t.getFounder())) continue;
            if (t.level() instanceof ServerLevel sl) {
                sl.sendParticles(ParticleTypes.CLOUD, t.getX(), t.getY() + t.getBbHeight() * 0.5, t.getZ(), 120,
                        t.getBbWidth(), t.getBbHeight() * 0.4, t.getBbWidth(), 0.05);
                sl.playSound(null, t.getX(), t.getY(), t.getZ(), SoundEvents.FIRE_EXTINGUISH, SoundSource.HOSTILE, 4.0F, 0.5F);
            }
            t.releaseHeld();
            t.discard();
            s.controlled.remove(id);
            count++;
        }
        s.guards = false;
        p.displayClientMessage(Component.literal(count > 0 ? "§6✦ §f" + count + " titan buhar olup kayboldu." : "§c✖ Emrinde saf titan yok."), true);
    }

    // ---------- Ymir'in çığlığı ----------

    /** Çığlığın 4. saniyesi: 300 blok içindeki Eldian kanlılar saf titana dönüşür ve Kurucu'nun olur. */
    public static void ymirScream(YmirTitan titan, ServerPlayer founder) {
        if (!(titan.level() instanceof ServerLevel sl)) return;
        double r = 300.0;
        List<LivingEntity> victims = new ArrayList<>();
        for (LivingEntity e : sl.getEntitiesOfClass(LivingEntity.class, titan.getBoundingBox().inflate(r))) {
            if (e == founder || !e.isAlive() || e.distanceToSqr(titan) > r * r || Titans.isTransforming(e) || Titans.inTitanForm(e)) continue;
            if (!Titans.powersOf(sl.getServer(), e.getUUID()).isEmpty()) continue;
            if (e instanceof ServerPlayer sp) {
                if (sp.isCreative() || sp.isSpectator() || sp.getVehicle() instanceof ShifterTitan) continue;
                if (IdentityData.get(sl.getServer()).of(sp.getUUID()).blood() != Bloodline.ELDIAN) continue;
                victims.add(sp);
            } else if (Titans.isVillagerLike(e)) {
                victims.add(e);
            }
        }
        for (LivingEntity e : victims) Titans.transform(e, founder.getUUID());
        if (!victims.isEmpty()) {
            founder.displayClientMessage(Component.literal("§6✦ §fÇığlığın " + victims.size() + " Eldian'ı saf titana çevirdi."), true);
        }
    }

    // ---------- Titanlar menüsü ----------

    public static void sendList(@Nullable ServerPlayer p) {
        if (p == null || !canCommand(p)) return;
        State s = state(p);
        List<Entity> all = new ArrayList<>();
        for (ServerLevel level : p.server.getAllLevels()) {
            for (Entity e : level.getAllEntities()) {
                if ((e instanceof PureTitan || e instanceof ShifterTitan) && e.isAlive() && !own(p, e)) all.add(e);
            }
        }
        all.sort(Comparator.comparingDouble(e -> e.level() == p.level() ? e.distanceToSqr(p) : Double.MAX_VALUE));
        List<Net.TitanEntry> entries = new ArrayList<>();
        for (Entity e : all) {
            if (entries.size() >= 200) break;
            String name, kind, st;
            int flags = 0;
            if (e instanceof PureTitan t) {
                name = t.hasCustomName() ? t.getCustomName().getString() : "";
                kind = t.kind().display;
                if (t.isCarrying(p)) flags |= t.carryMode() == 1 ? 2 : 4;
                if (t.getMode() == PureTitan.GUARD) flags |= 8;
                st = t.isFounderControlled() && p.getUUID().equals(t.getFounder())
                        ? (t.isOrdered() ? "§6Kurucu: Saldır" : t.getMode() == PureTitan.STAY ? "§6Kurucu: Dur" : "§6Kurucu: Gel")
                        : t.getTarget() != null ? "§cSaldırıyor" : t.isSleeping() ? "§8Uyuyor" : "§bSerbest";
            } else {
                ShifterTitan sh = (ShifterTitan) e;
                flags |= 1;
                name = sh.getShifter() != null ? Titans.rpName(p.server, sh.getShifter()) : "";
                kind = sh.titanName();
                int cmd = sh.founderCommand();
                st = sh.getShifter() == null ? "§8Boş beden" : cmd != 0 && cmd < WORDS.length ? "§6Kurucu: " + WORDS[cmd] : "§aTitan kullanıcısı";
            }
            boolean here = e.level() == p.level();
            entries.add(new Net.TitanEntry(e.getId(), name, kind, st, e.getBlockX(), e.getBlockY(), e.getBlockZ(),
                    e.level().dimension().location().getPath(), s.selected.contains(e.getUUID()), here, flags));
        }
        Net.CHANNEL.send(PacketDistributor.PLAYER.with(() -> p), new Net.KurucuList(entries, (int) range(p), s.exclude));
    }

    /** Menüdeki butonlar: 0 seç/bırak; id -1: seçimi kaldır. */
    public static void action(@Nullable ServerPlayer p, int id, int action) {
        if (p == null || !canCommand(p)) return;
        State s = state(p);
        if (id == -2) {
            despawn(p, s);
        } else if (id == -3) {
            s.exclude = !s.exclude;
            p.displayClientMessage(Component.literal(s.exclude ? "§6✦ §fSeçililer hariç: emirler " + (int) range(p) + " blok içindeki seçilmeyenlere gider."
                    : "§6✦ §fSadece seçililer: emirler seçtiğin titanlara gider."), true);
        } else if (id < 0) {
            s.selected.clear();
            p.displayClientMessage(Component.literal("§6✦ §fSeçim kaldırıldı, emirler " + (int) range(p) + " blok içindekilere gidecek."), true);
        } else if (action == 0) {
            Entity e = findById(p.server, id);
            if (!(e instanceof PureTitan) && !(e instanceof ShifterTitan) || e == null || !e.isAlive() || own(p, e)) return;
            if (!s.selected.remove(e.getUUID())) s.selected.add(e.getUUID());
        } else if (action >= 1 && action <= 4) {
            // Titanlarım'daki gibi: 1 isim, 2 koru, 3 omuz, 4 nöbet (sadece saf titanlar; önce Kurucu'nun emrine alınır)
            Entity e = findById(p.server, id);
            if (!(e instanceof PureTitan t) || !t.isAlive() || t.level() != p.level()) return;
            if (t.getHuman() != null) {
                p.displayClientMessage(Component.literal("§c✖ Bu titanın içinde bir insan var, bunu yapamazsın."), true);
                return;
            }
            boolean carryingMe = t.isCarrying(p) && (action == 2 && t.carryMode() == 1 || action == 3 && t.carryMode() == 2);
            if (!carryingMe) {
                t.applyFounder(p.getUUID());
                t.setOrderTarget(null);
                t.setTarget(null);
                s.controlled.add(t.getUUID());
            }
            switch (action) {
                case 1 -> {
                    sync(p);
                    Net.CHANNEL.send(PacketDistributor.PLAYER.with(() -> p),
                            new Net.NameOpen(t.getId(), t.hasCustomName() ? t.getCustomName().getString() : ""));
                    return;
                }
                case 2 -> TitanControl.carryFor(p, t, 1);
                case 3 -> TitanControl.carryFor(p, t, 2);
                default -> TitanControl.guardFor(p, t);
            }
        }
        sync(p);
        sendList(p);
    }
}
