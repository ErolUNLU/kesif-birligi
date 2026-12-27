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
    public static final int STOP = 1, FREE = 2, COME = 3, ATTACK = 4, MENU = 5, SUMMON = 6, GUARDS = 7, PROTECT = 8;

    private static final class State {
        boolean hud;
        final Set<UUID> selected = new HashSet<>();
        /** Emir altındaki titanlar. */
        final Set<UUID> controlled = new HashSet<>();
        /** Titan kullanıcısı ve köylü titanlarının emri (temel emir + saldırı sırası). */
        final Map<UUID, Order> orders = new HashMap<>();
        /** Saf titanların saldırı sırası (şu anki hedeften sonra gidilecekler). */
        final Map<UUID, java.util.ArrayDeque<UUID>> pureQueue = new HashMap<>();
        /** Muhafızlar açık: emrindeki saf titanlar Kurucu'nun etrafında halka olur. */
        boolean guards;
        long summonReady;
        /** Titanlar menüsü modu: false sadece seçililere, true seçililer hariç menzildekilere. */
        boolean exclude;
    }

    /** Titan kullanıcısının temel emri: saldırı sırası bitince buna döner. */
    private static final int BASE_STAY = 1, BASE_COME = 2, BASE_GUARD = 4, BASE_SENTRY = 5, BASE_CARRY = 6;

    private static final class Order {
        int base = BASE_COME;
        @Nullable Vec3 pos;
        /** Saldır sırası (ilk eleman şu anki hedef). */
        final java.util.ArrayDeque<UUID> queue = new java.util.ArrayDeque<>();
        /** Muhafız/Nöbet: alana giren yabancı. */
        @Nullable UUID intruder;
        /** Taşıma: 1 el, 2 omuz; pending: Kurucu'yu almaya gidiyor. */
        int carry;
        boolean pending;
    }

    private static Order order(State s, ShifterTitan st) {
        return s.orders.computeIfAbsent(st.getUUID(), u -> new Order());
    }

    /** Titan kullanıcısına emri uygular (emri veren Kurucu kaydedilir). */
    private static void drive(ServerPlayer p, ShifterTitan st, int cmd, Vec3 pos) {
        st.setCommandedBy(p.getUUID());
        st.setFounderCommand(cmd, pos);
    }

    /** Bu titan şu an bu Kurucu'nun emrinde mi (emir kilidi sahipsiz kalmasın diye). */
    public static boolean commanding(@Nullable UUID founder, UUID titan) {
        if (founder == null) return false;
        State s = STATES.get(founder);
        return s != null && s.controlled.contains(titan);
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
        return p.getTags().contains(YMIR_TAG) ? KbConfig.d(KbConfig.CMD_RANGE_YMIR) : KbConfig.d(KbConfig.CMD_RANGE);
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
        if (!s.hud) releaseShifters(p, s);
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
            // Dokunulmaz: baktığı kişiye hiçbir titan dokunamaz (kristal kale artık yetenek listesinde)
            case PROTECT -> Dokunulmaz.give(p, true);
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
                Order o = order(s, st);
                endCarry(p, st, o);
                o.base = BASE_STAY;
                o.pos = st.position();
                o.queue.clear();
                o.intruder = null;
                st.setFounderTarget(null);
                drive(p, st, 1, o.pos);
                notifyShifter(st, "Dur!");
            }
            s.controlled.add(e.getUUID());
        }
        Titans.command(p, Titans.sound("command.stop"), 1.0F, "Durun.");
        report(p, "Dur", list.size());
    }

    private static void free(ServerPlayer p) {
        State s = state(p);
        boolean anyShifter = s.controlled.stream().anyMatch(id -> find(p.server, id) instanceof ShifterTitan);
        List<Entity> list = targets(p);
        if (list.isEmpty() && !anyShifter) return;
        for (Entity e : list) {
            release(e, p.getUUID());
            s.controlled.remove(e.getUUID());
            s.orders.remove(e.getUUID());
            s.pureQueue.remove(e.getUUID());
        }
        // Emrindeki bütün titan kullanıcıları ve köylü titanları (uzakta ya da seçimden çıkmış olsa da)
        releaseShifters(p, s);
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
                Order o = order(s, st);
                endCarry(p, st, o);
                o.base = BASE_COME;
                o.queue.clear();
                o.intruder = null;
                st.setFounderTarget(null);
                drive(p, st, 2, at);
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
        int queued = 0;
        for (Entity e : list) {
            if (e instanceof PureTitan t) {
                boolean fresh = !p.getUUID().equals(t.getFounder());
                t.applyFounder(p.getUUID());
                if (fresh) t.setMode(PureTitan.FOLLOW);
                Entity cur = t.getOrderTarget() != null && t.level() instanceof ServerLevel sl ? sl.getEntity(t.getOrderTarget()) : null;
                boolean busy = cur instanceof LivingEntity cl && cl.isAlive() && cur != look || t.getHeld() >= 0;
                if (busy) {
                    // Elindekini bırakmaz: yeni hedef sıraya girer
                    java.util.ArrayDeque<UUID> q = s.pureQueue.computeIfAbsent(t.getUUID(), u -> new java.util.ArrayDeque<>());
                    if (!q.contains(look.getUUID())) q.addLast(look.getUUID());
                    queued = Math.max(queued, q.size() + 1);
                } else {
                    t.setOrderTarget(look.getUUID());
                    t.orderAttack(look);
                }
            } else if (e instanceof ShifterTitan st) {
                Order o = order(s, st);
                if (o.base == BASE_GUARD && !s.guards) o.base = BASE_COME;
                if (!o.queue.contains(look.getUUID())) o.queue.addLast(look.getUUID());
                if (o.queue.size() > 1) {
                    queued = Math.max(queued, o.queue.size());
                } else {
                    st.setFounderTarget(look.getUUID());
                    drive(p, st, 3, look.position());
                    notifyShifter(st, "Saldır: " + look.getDisplayName().getString() + "!");
                }
            }
            s.controlled.add(e.getUUID());
        }
        Titans.command(p, null, 1.0F, "Öldürün: " + look.getDisplayName().getString() + ".");
        if (queued > 1) p.displayClientMessage(Component.literal("§6✦ Saldır §8» §fSıraya eklendi §7(" + queued + ". hedef)"), true);
        else report(p, "Saldır", list.size());
    }

    /** Başka bir emir verilince muhafızlar dağılır. */
    private static void endGuards(ServerPlayer p, State s) {
        if (!s.guards) return;
        s.guards = false;
        for (Order o : s.orders.values()) if (o.base == BASE_GUARD) o.base = BASE_COME;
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
        } else if (e instanceof ShifterTitan st && st.founderCommand() != 0) {
            if (st.carryHow() != 0) {
                for (Entity pas : new ArrayList<>(st.getPassengers())) if (st.isCarried(pas)) pas.stopRiding();
                st.setCarryHow(0);
            }
            st.setFounderCommand(0, null);
            notifyShifter(st, "§aserbestsin.");
        }
    }

    /** Emrindeki bütün titan kullanıcıları ve köylü titanları serbest (saf titanlar son emrinde kalır). */
    private static void releaseShifters(ServerPlayer p, State s) {
        for (Iterator<UUID> it = s.controlled.iterator(); it.hasNext(); ) {
            UUID id = it.next();
            Entity e = find(p.server, id);
            if (!(e instanceof ShifterTitan)) continue;
            release(e, p.getUUID());
            it.remove();
            s.orders.remove(id);
        }
    }

    /** Taşımayı bitirir (başka emir gelince Kurucu yere iner). */
    private static void endCarry(ServerPlayer p, ShifterTitan st, Order o) {
        if (o.base != BASE_CARRY) return;
        if (p.getVehicle() == st) p.stopRiding();
        st.setCarryHow(0);
        o.carry = 0;
        o.pending = false;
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
        s.orders.clear();
        s.pureQueue.clear();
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
                releaseShifters(p, s);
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
                    s.orders.remove(id);
                    s.pureQueue.remove(id);
                }
                continue;
            }
            if (e instanceof ShifterTitan st) {
                int cmd = st.founderCommand();
                if (cmd == 0 || !e.isAlive() || st.getShifter() == null || st.isDefeated()) {
                    if (cmd != 0) release(st, p.getUUID());
                    it.remove();
                    s.orders.remove(id);
                    continue;
                }
                tickShifter(p, s, st, order(s, st), at, slow);
            } else if (e instanceof PureTitan t) {
                if (!t.isAlive() || !p.getUUID().equals(t.getFounder())) {
                    it.remove();
                    s.pureQueue.remove(id);
                    continue;
                }
                if (!slow) continue;
                Entity target = t.getOrderTarget() != null && t.level() instanceof ServerLevel sl ? sl.getEntity(t.getOrderTarget()) : null;
                boolean done = !(target instanceof LivingEntity l) || !l.isAlive() || l.isDeadOrDying();
                if (t.getOrderTarget() != null && done) {
                    t.setOrderTarget(null);
                    t.setTarget(null);
                }
                if (t.getOrderTarget() == null && t.getHeld() < 0) {
                    // Sıradaki hedef (saldırı bitince eski emrine, Dur'daysa yerine döner)
                    LivingEntity next = nextTarget(p, s.pureQueue.get(id));
                    if (next != null) {
                        t.setOrderTarget(next.getUUID());
                        t.orderAttack(next);
                    }
                } else if (!done && t.getTarget() == null && t.getHeld() < 0) {
                    LivingEntity l = (LivingEntity) target;
                    // Hedef saf titanın kovalama menzilinden (160) uzaksa önce yürüyerek yaklaşır
                    if (t.distanceToSqr(l) < 150.0 * 150.0) t.orderAttack(l);
                    else t.getNavigation().moveTo(l, 1.0);
                }
            } else {
                it.remove();
            }
        }
    }

    /** Sıradaki canlı hedef (ölmüş ya da kaybolmuşlar atlanır). */
    @Nullable
    private static LivingEntity nextTarget(ServerPlayer p, @Nullable java.util.ArrayDeque<UUID> queue) {
        if (queue == null) return null;
        while (!queue.isEmpty()) {
            Entity e = find(p.server, queue.pollFirst());
            if (e instanceof LivingEntity l && l.isAlive() && !l.isDeadOrDying() && l.level() == p.level()) return l;
        }
        return null;
    }

    /**
     * Titan kullanıcısı / köylü titanı: önce saldırı sırası, sonra Muhafız/Nöbet'te alana giren yabancı, yoksa temel emir
     * (Dur yeri, Gel, muhafız halkası, nöbet yeri, taşıma). Saldırı bitince temel emre döner.
     */
    private static void tickShifter(ServerPlayer p, State s, ShifterTitan st, Order o, Vec3 at, boolean slow) {
        // Taşıma: Kurucu'yu almaya gidiyor ya da taşıyor
        if (o.base == BASE_CARRY) {
            if (o.pending) {
                double reach = 6.0 + st.getBbWidth();
                if (st.distanceToSqr(p) <= reach * reach && st.carry(p, o.carry)) {
                    o.pending = false;
                    notifyShifter(st, o.carry == 1 ? "Kurucu'yu eline aldın." : "Kurucu'yu omzuna aldın.");
                    Titans.tell(p, o.carry == 1 ? "§fSeni eline aldı." : "§fSeni omzuna aldı.");
                } else if (o.queue.isEmpty()) {
                    drive(p, st, 4, p.position());
                    return;
                }
            } else if (p.getVehicle() != st) {
                // Kurucu indi: titan peşinden gelir
                st.setCarryHow(0);
                o.base = BASE_COME;
                o.carry = 0;
            }
        }
        // Saldır sırası
        LivingEntity cur = null;
        while (!o.queue.isEmpty()) {
            Entity t = find(p.server, o.queue.peekFirst());
            if (t instanceof LivingEntity l && l.isAlive() && !l.isDeadOrDying() && l.level() == st.level()) {
                cur = l;
                break;
            }
            o.queue.pollFirst();
            if (t != null) p.displayClientMessage(Component.literal("§6✦ §aHedef öldürüldü."
                    + (o.queue.isEmpty() ? "" : " §7Sıradaki hedefe gidiyor.")), true);
        }
        // Muhafız ve Nöbet: alana giren yabancı
        if (cur == null && (o.base == BASE_GUARD || o.base == BASE_SENTRY) && o.pos != null) {
            double r = 12.0 + st.visualHeight();
            Entity in = o.intruder != null ? find(p.server, o.intruder) : null;
            if (!(in instanceof LivingEntity li) || !li.isAlive() || li.position().distanceToSqr(o.pos) > r * r * 2.25) {
                o.intruder = null;
                if (slow) {
                    LivingEntity found = intruder(p, s, st, o.pos, r);
                    if (found != null) o.intruder = found.getUUID();
                }
            } else {
                cur = li;
            }
        }
        if (cur != null) {
            st.setFounderTarget(cur.getUUID());
            drive(p, st, 3, cur.position());
            return;
        }
        st.setFounderTarget(null);
        switch (o.base) {
            case BASE_STAY -> drive(p, st, 1, o.pos != null ? o.pos : st.position());
            case BASE_GUARD, BASE_SENTRY -> drive(p, st, 4, o.pos != null ? o.pos : st.position());
            case BASE_CARRY -> drive(p, st, 5, st.position());
            default -> drive(p, st, 2, at);
        }
    }

    /** Muhafız/Nöbet alanına giren yabancı (saf titan nöbetçilerinin kurallarıyla). */
    @Nullable
    private static LivingEntity intruder(ServerPlayer p, State s, ShifterTitan st, Vec3 center, double r) {
        LivingEntity found = null;
        double best = r * r;
        for (LivingEntity e : st.level().getEntitiesOfClass(LivingEntity.class, new AABB(center, center).inflate(r))) {
            if (!e.isAlive() || e == st || e == p || own(p, e) || s.controlled.contains(e.getUUID()) || !st.validAiTarget(e)) continue;
            if (isFounder(e) || Titans.isVillagerLike(e)) continue;
            boolean hostile;
            if (e instanceof Player pl) {
                hostile = !pl.isCreative() && !pl.isSpectator() && !(pl.getVehicle() instanceof ShifterTitan) && !Titans.inTitanForm(pl);
            } else if (e instanceof ShifterTitan other) {
                hostile = !other.isDefeated() && !p.getUUID().equals(other.commandedBy());
            } else if (e instanceof PureTitan t) {
                // Kurucu'nun saf titanlarına dokunmaz; sadece Kurucu'ya ya da onun titanlarına saldıranlara
                LivingEntity victim = t.getTarget();
                hostile = !p.getUUID().equals(t.getFounder()) && victim != null
                        && (victim == p || own(p, victim) || s.controlled.contains(victim.getUUID()));
            } else {
                hostile = e instanceof net.minecraft.world.entity.monster.Enemy;
            }
            if (!hostile) continue;
            double d = e.position().distanceToSqr(center);
            if (d < best) {
                best = d;
                found = e;
            }
        }
        return found;
    }

    @SubscribeEvent
    public static void logout(PlayerEvent.PlayerLoggedOutEvent event) {
        LAST_FLAGS.remove(event.getEntity().getUUID());
        if (!(event.getEntity() instanceof ServerPlayer p)) return;
        State s = STATES.remove(p.getUUID());
        if (s != null) releaseAll(p.server, p.getUUID(), s);
    }

    /** Titanlar menüsünde titan kullanıcısı / köylü titanı: 2 Koru (elinde), 3 Omuz, 4 Nöbet. */
    private static void shifterMenu(ServerPlayer p, State s, ShifterTitan st, int action) {
        if (action == 1) {
            p.displayClientMessage(Component.literal("§c✖ Titan kullanıcılarına isim verilemez."), true);
            return;
        }
        Order o = order(s, st);
        s.controlled.add(st.getUUID());
        if (action == 4) {
            endCarry(p, st, o);
            o.queue.clear();
            o.intruder = null;
            if (o.base == BASE_SENTRY) {
                o.base = BASE_STAY;
                o.pos = st.position();
                drive(p, st, 1, o.pos);
                notifyShifter(st, "Nöbet bitti, bekle.");
                Titans.tell(p, "§fNöbeti bıraktı, bekliyor.");
            } else {
                o.base = BASE_SENTRY;
                o.pos = st.position();
                drive(p, st, 4, o.pos);
                notifyShifter(st, "Kurucu sana nöbet verdi: burayı koru.");
                Titans.command(p, Titans.sound("command.stop"), 0.9F, "Burayı koru.");
            }
            return;
        }
        int how = action == 2 ? 1 : 2;
        if (o.base == BASE_CARRY && o.carry == how) {
            // Aynı emir tekrar: yere bırakır
            endCarry(p, st, o);
            o.base = BASE_COME;
            drive(p, st, 2, founderPos(p));
            Titans.tell(p, "§fSeni yavaşça yere bıraktı.");
            return;
        }
        if (p.getVehicle() instanceof ShifterTitan mine && mine.isShifter(p)) {
            p.displayClientMessage(Component.literal("§c✖ Titan halindeyken taşınamazsın."), true);
            return;
        }
        if (st.distanceToSqr(p) > 128 * 128) {
            p.displayClientMessage(Component.literal("§c✖ Bu titan çok uzakta."), true);
            return;
        }
        endCarry(p, st, o);
        o.base = BASE_CARRY;
        o.carry = how;
        o.pending = true;
        o.queue.clear();
        o.intruder = null;
        drive(p, st, 4, p.position());
        notifyShifter(st, how == 1 ? "Kurucu'yu koru: onu eline al." : "Kurucu'yu omzuna al.");
        Titans.command(p, SoundEvents.RAVAGER_STUNNED, 1.1F, how == 1 ? "Gel, beni koru." : "Gel, beni omzuna al.");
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
        // Emrindeki titan kullanıcıları ve köylü titanları da saldırana döner (sıranın başına)
        State fs = founder != null ? STATES.get(founder.getUUID()) : null;
        if (fs != null) {
            for (UUID id : fs.controlled) {
                if (!(sl.getEntity(id) instanceof ShifterTitan st) || st == target || st.protectsCommander(target)) continue;
                Order o = order(fs, st);
                if (o.queue.contains(target.getUUID())) continue;
                o.queue.addFirst(target.getUUID());
                count++;
            }
        }
        if (count > 0 && founder != null && founder.server.getTickCount() % 20 == 0) {
            founder.displayClientMessage(Component.literal("§6✦ §f" + count + " titan sana saldırana yöneldi: §c" + target.getDisplayName().getString()), true);
        }
    }

    // ---------- Çağır, Muhafızlar, Yok et ----------

    /** 6 Çağır: baktığın yere (emir menzili içinde) rastgele bir saf titan çıkar, hemen emrine girer. Bekleme yok, Sürüngen çıkmaz. */
    private static void summon(ServerPlayer p) {
        State s = state(p);
        ServerLevel sl = p.serverLevel();
        double r = range(p);
        Vec3 eye = p.getEyePosition();
        Vec3 end = eye.add(p.getLookAngle().scale(r));
        net.minecraft.world.phys.BlockHitResult hit = sl.clip(new net.minecraft.world.level.ClipContext(eye, end,
                net.minecraft.world.level.ClipContext.Block.COLLIDER, net.minecraft.world.level.ClipContext.Fluid.NONE, p));
        int x, y, z;
        if (hit.getType() == net.minecraft.world.phys.HitResult.Type.BLOCK) {
            net.minecraft.core.BlockPos at = hit.getBlockPos().relative(hit.getDirection());
            x = at.getX();
            z = at.getZ();
            y = hit.getDirection() == net.minecraft.core.Direction.UP ? at.getY()
                    : sl.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
        } else {
            // Gökyüzüne ya da menzilin ötesine bakıyor: baktığı yönde menzilin sonundaki yer
            x = (int) Math.floor(end.x);
            z = (int) Math.floor(end.z);
            y = sl.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
        }
        PureTitan t = KesifBirligi.PURE_TITAN.get().create(sl);
        if (t == null) return;
        t.moveTo(x + 0.5, y, z + 0.5, p.getYRot() + 180.0F, 0.0F);
        t.finalizeSpawn(sl, sl.getCurrentDifficultyAt(t.blockPosition()), MobSpawnType.MOB_SUMMONED, null, null);
        TitanKind kind = randomSummonKind(sl.random);
        t.setKind(kind);
        t.setVariant(sl.random.nextInt(kind.textures.length));
        sl.addFreshEntity(t);
        t.applyFounder(p.getUUID());
        t.setMode(PureTitan.FOLLOW);
        s.controlled.add(t.getUUID());
        ShiftBoltClient.strike(sl, x + 0.5, y, z + 0.5);
        sl.sendParticles(ParticleTypes.CLOUD, x + 0.5, y + 3.0, z + 0.5, 80, 2.0, 4.0, 2.0, 0.05);
        sl.playSound(null, x + 0.5, y, z + 0.5, Titans.sound("titan.shift"), SoundSource.HOSTILE, 6.0F, 0.8F);
        sync(p);
        Titans.command(p, Titans.sound("command.stop"), 0.7F, "Gel, çocuğum.");
    }

    /** Çağırda Sürüngen hariç bütün türler. */
    private static TitanKind randomSummonKind(net.minecraft.util.RandomSource random) {
        TitanKind k;
        do {
            k = Titans.randomKind(random);
        } while (k == TitanKind.CRAWLER);
        return k;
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
            for (Order o : s.orders.values()) if (o.base == BASE_GUARD) o.base = BASE_COME;
            Titans.tell(p, "§fMuhafızlar dağıldı, peşinden geliyorlar.");
            return;
        }
        // Muhafızlar da diğer emirler gibi: seçililer (ya da seçililer hariç) veya menzildeki saf titanlar
        List<Entity> list = targets(p);
        if (list.isEmpty()) return;
        int count = 0;
        for (Entity e : list) {
            if (e instanceof ShifterTitan st) {
                // Titan kullanıcısı ve köylü titanı da halkaya girer
                Order o = order(s, st);
                endCarry(p, st, o);
                o.base = BASE_GUARD;
                o.pos = st.position();
                o.queue.clear();
                o.intruder = null;
                drive(p, st, 4, o.pos);
                notifyShifter(st, "Kurucu seni muhafız yaptı.");
                s.controlled.add(st.getUUID());
                count++;
                continue;
            }
            if (!(e instanceof PureTitan t)) continue;
            t.applyFounder(p.getUUID());
            t.setOrderTarget(null);
            t.setTarget(null);
            s.controlled.add(t.getUUID());
            count++;
        }
        if (count == 0) {
            p.displayClientMessage(Component.literal("§c✖ Muhafız olabilecek titan yok."), true);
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
        List<ShifterTitan> shifters = new ArrayList<>();
        for (UUID id : s.controlled) {
            Entity e = sl.getEntity(id);
            if (e instanceof PureTitan t && t.isAlive() && p.getUUID().equals(t.getFounder())) guards.add(t);
            else if (e instanceof ShifterTitan st && st.isAlive() && s.orders.containsKey(id) && s.orders.get(id).base == BASE_GUARD) shifters.add(st);
        }
        if (guards.isEmpty() && !shifters.isEmpty()) {
            // Sadece titan kullanıcıları muhafız
            Entity body0 = p.getVehicle();
            double ring0 = 10.0 + (body0 != null ? body0.getBbWidth() : 0.0);
            for (int i = 0; i < shifters.size(); i++) {
                ShifterTitan st = shifters.get(i);
                double a = Math.PI * 2.0 * i / shifters.size();
                double r = ring0 + st.getBbWidth();
                s.orders.get(st.getUUID()).pos = new Vec3(at.x + Math.cos(a) * r, at.y, at.z + Math.sin(a) * r);
            }
            return;
        }
        if (guards.isEmpty()) {
            s.guards = false;
            sync(p);
            return;
        }
        Entity body = p.getVehicle();
        double ring = 10.0 + (body != null ? body.getBbWidth() : 0.0);
        int total = guards.size() + shifters.size();
        for (int i = 0; i < shifters.size(); i++) {
            ShifterTitan st = shifters.get(i);
            double a = Math.PI * 2.0 * (guards.size() + i) / total;
            double r = ring + st.getBbWidth();
            s.orders.get(st.getUUID()).pos = new Vec3(at.x + Math.cos(a) * r, at.y, at.z + Math.sin(a) * r);
        }
        for (int i = 0; i < guards.size(); i++) {
            PureTitan t = guards.get(i);
            double a = Math.PI * 2.0 * i / total;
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
            Titans.originDied(t); // buharlaşan titanın içindeki köylü de ölür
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
                name = sh.isVillagerTitan() ? sh.villagerName() : sh.getShifter() != null ? Titans.rpName(p.server, sh.getShifter()) : "";
                kind = sh.titanName();
                int cmd = sh.founderCommand();
                Order o = s.orders.get(sh.getUUID());
                if (o != null && o.base == BASE_CARRY && !o.pending && p.getVehicle() == sh) flags |= o.carry == 1 ? 2 : 4;
                if (o != null && o.base == BASE_SENTRY) flags |= 8;
                String base = o == null ? "" : switch (o.base) {
                    case BASE_STAY -> "Dur";
                    case BASE_GUARD -> "Muhafız";
                    case BASE_SENTRY -> "Nöbet";
                    case BASE_CARRY -> o.carry == 1 ? "Koru" : "Omuz";
                    default -> "Gel";
                };
                st = sh.getShifter() == null ? "§8Boş beden" : cmd == 3 ? "§6Kurucu: Saldır" : cmd != 0 && o != null ? "§6Kurucu: " + base
                        : sh.isVillagerTitan() ? "§eKöylü titanı" : "§aTitan kullanıcısı";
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
            // Titanlarım'daki gibi: 1 isim, 2 koru, 3 omuz, 4 nöbet (önce Kurucu'nun emrine alınır)
            Entity e = findById(p.server, id);
            if (e instanceof ShifterTitan st && st.isAlive() && st.level() == p.level() && commandable(st) && !own(p, st)) {
                shifterMenu(p, s, st, action);
                sync(p);
                sendList(p);
                return;
            }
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
