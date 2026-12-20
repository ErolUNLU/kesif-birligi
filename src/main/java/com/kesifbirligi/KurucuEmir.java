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
    public static final int STOP = 1, FREE = 2, COME = 3, ATTACK = 4, MENU = 5;
    private static final String[] WORDS = {"", "Dur", "Gel", "Saldır"};

    private static final class State {
        boolean hud;
        final Set<UUID> selected = new HashSet<>();
        /** Emir altındaki titanlar. */
        final Set<UUID> controlled = new HashSet<>();
        /** Saldır emrindeki titan kullanıcısı -> hedefi. */
        final Map<UUID, UUID> targets = new HashMap<>();
    }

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

    public static boolean isRoyal(ServerPlayer p) {
        return IdentityData.get(p.server).of(p.getUUID()).blood() == Bloodline.ROYAL;
    }

    /** Kraliyet kanlı Kurucu: insan halinde ya da Kurucu II / Ymir'in içindeyken (15 blokluk formda değil). */
    public static boolean canCommand(ServerPlayer p) {
        if (!p.isAlive() || !holdsFounding(p) || !isRoyal(p) || Titans.inTitanForm(p)) return false;
        if (p.getVehicle() instanceof ShifterTitan t && t.isShifter(p)) return t instanceof Founder;
        return true;
    }

    public static double range(ServerPlayer p) {
        if (p.getVehicle() instanceof ShifterTitan t && t.isShifter(p) && t instanceof Founder f) return f.commandRange();
        return p.getTags().contains(YMIR_TAG) ? 300.0 : 250.0;
    }

    public static boolean hudOpen(ServerPlayer p) {
        State s = STATES.get(p.getUUID());
        return s != null && s.hud;
    }

    // ---------- Emir ekranı ----------

    /** Titan halinde 9, insan halinde emir çarkı: emir ekranını açar/kapatır. */
    public static void toggleHud(ServerPlayer p) {
        if (!canCommand(p)) {
            p.displayClientMessage(Component.literal("§c✖ Kurucu emirleri için kraliyet kanlı Kurucu olmalısın."), true);
            return;
        }
        State s = state(p);
        s.hud = !s.hud;
        sync(p);
        p.displayClientMessage(Component.literal(s.hud ? "§6✦ Kurucu emirleri açık §7(1 Dur, 2 Serbest, 3 Gel, 4 Saldır, 5 Titanlar, 9 Kapat)"
                : "§7Kurucu emirleri kapandı."), true);
    }

    private static void sync(ServerPlayer p) {
        State s = STATES.get(p.getUUID());
        Net.CHANNEL.send(PacketDistributor.PLAYER.with(() -> p),
                new Net.KurucuHud(s != null && s.hud, s == null ? 0 : s.selected.size(), (int) range(p)));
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
        if (!s.selected.isEmpty()) {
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
        Titans.command(p, Titans.sound("command.continue"), 1.0F, "Serbestsiniz.");
        report(p, "Serbest", list.size());
    }

    private static void come(ServerPlayer p) {
        List<Entity> list = targets(p);
        if (list.isEmpty()) return;
        State s = state(p);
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

    private static void report(ServerPlayer p, String word, int count) {
        State s = state(p);
        String where = s.selected.isEmpty() ? (int) range(p) + " blok içindeki" : "seçili";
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

    private static void releaseAll(MinecraftServer server, UUID founder, State s) {
        for (UUID id : s.controlled) release(find(server, id), founder);
        s.controlled.clear();
        s.targets.clear();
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
        if (event.phase != TickEvent.Phase.END || STATES.isEmpty()) return;
        MinecraftServer server = event.getServer();
        boolean slow = server.getTickCount() % 10 == 0;
        for (Iterator<Map.Entry<UUID, State>> it = STATES.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<UUID, State> entry = it.next();
            State s = entry.getValue();
            ServerPlayer p = server.getPlayerList().getPlayer(entry.getKey());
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
        if (!(event.getEntity() instanceof ServerPlayer p)) return;
        State s = STATES.remove(p.getUUID());
        if (s != null) releaseAll(p.server, p.getUUID(), s);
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
        Net.CHANNEL.send(PacketDistributor.PLAYER.with(() -> p), new Net.KurucuList(entries, (int) range(p)));
    }

    /** Menüdeki butonlar: 0 seç/bırak; id -1: seçimi kaldır. */
    public static void action(@Nullable ServerPlayer p, int id, int action) {
        if (p == null || !canCommand(p)) return;
        State s = state(p);
        if (id < 0) {
            s.selected.clear();
            p.displayClientMessage(Component.literal("§6✦ §fSeçim kaldırıldı, emirler " + (int) range(p) + " blok içindekilere gidecek."), true);
        } else if (action == 0) {
            Entity e = findById(p.server, id);
            if (!(e instanceof PureTitan) && !(e instanceof ShifterTitan) || e == null || !e.isAlive() || own(p, e)) return;
            if (!s.selected.remove(e.getUUID())) s.selected.add(e.getUUID());
        }
        sync(p);
        sendList(p);
    }
}
