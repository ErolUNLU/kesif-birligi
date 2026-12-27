package com.kesifbirligi;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Başka bir gücün yetenekleri, bu gücün bedeni olmayan bir titanda (yetenek ekranının 2. sayfası vb.):
 * Savaş Çekici'nin dikenleri, diken tarlası, dev dikeni; Zırhlı'nın hücumu ve bilinç aktarımı; Kurucu'nun buharı,
 * dev tekmesi, patlaması, cehennem sıcağı ve emirleri (kraliyet kanıyla); Saldırı'nın kristal kalesi.
 */
@Mod.EventBusSubscriber(modid = KesifBirligi.MODID)
public final class CrossAbilities {
    /** Oyuncuya bağlı: bekleme süreleri dönüşümle sıfırlanmaz. */
    private static final class State {
        final FoundingAbilities founding = new FoundingAbilities();
        int thornsCd, fieldCd, impaleCd, napeCd, blockCd, napeTicks, chargeTick;
        boolean ctUsed;
        UUID titan;
        List<KristalKale.Cell> fortress = new ArrayList<>();
        int fortressTick, fortressPlaced, fortressTicks;
        double fortressOuter;
        int[] lastSync = new int[0];
    }

    public static final int NAPE_TICKS = 200;
    private static final Map<UUID, State> STATES = new HashMap<>();

    private CrossAbilities() {
    }

    private static State state(ServerPlayer p) {
        return STATES.computeIfAbsent(p.getUUID(), u -> new State());
    }

    private static void drain(ServerPlayer p, float amount) {
        ShifterStamina.set(p, ShifterStamina.get(p) - amount);
    }

    /** Kristal yetenekleri: ikinci güç Savaş Çekici olduğu için %25 daha az dayanıklılık. */
    private static void crystalDrain(ServerPlayer p, float amount) {
        drain(p, amount * 0.75F);
    }

    /** Kurucu gücü olanda kristal yeteneklerinin (Sert Blok ve dikenler) bekleme süresi yok. */
    static boolean noCooldown(@javax.annotation.Nullable ServerPlayer p) {
        if (p == null) return false; // köylü titanı
        return Titans.powersOf(p.server, p.getUUID()).contains(TitanPowers.Power.KURUCU);
    }

    /** Kurucu bedenlerinde (Kurucu Titan, dev beden, Ymir) Savaş Çekici dikenleri 1,5 kat büyük. */
    private static double spikeScale(ShifterTitan t) {
        return t instanceof KurucuTitan || t instanceof YmirTitan ? 1.5 : 1.0;
    }

    private static boolean waiting(ServerPlayer p, String name, int ticks) {
        if (ticks <= 0 || noCooldown(p)) return false;
        p.displayClientMessage(Component.literal("§c⏳ " + name + ": " + (ticks + 19) / 20 + " sn"), true);
        return true;
    }

    public static void use(ServerPlayer p, ShifterTitan t, TitanPowers.Power power, int slot) {
        if (t.isDefeated() || t.isTransforming() || t.isDismounting() || t.isKnocked() || t.isImpaled()) return;
        AbilityCatalog.Info info = AbilityCatalog.get(power, slot, AbilityLoadout.kurucuForm(p));
        if (info == null || !info.cross()) {
            p.displayClientMessage(Component.literal("§c✖ Bu yetenek bu bedende çalışmaz."), true);
            return;
        }
        if (info.royal() && !KurucuEmir.isRoyal(p)) {
            p.displayClientMessage(Component.literal("§c✖ Bu yetenek için kraliyet kanı ya da uyanmış Koordinat gerekir."), true);
            return;
        }
        State s = state(p);
        bind(s, t);
        boolean shielded = t.crossFlag(ShifterTitan.CROSS_SHIELD);
        if (shielded && !(power == TitanPowers.Power.ZIRHLI && slot == 9)) return;
        switch (power) {
            case KURUCU -> {
                if (slot == 9) {
                    KurucuEmir.toggleHud(p);
                    return;
                }
                if (slot == 4 && waiting(p, info.name(), s.founding.steamCooldown())) return;
                if (slot == 5 && waiting(p, info.name(), s.founding.kickCooldown())) return;
                if (slot == 6 && waiting(p, info.name(), s.founding.blastCooldown())) return;
                s.founding.trigger(t, slot);
                if (s.founding.kicking()) t.playCrossAnim(ShifterTitan.CROSS_KICK, FoundingAbilities.KICK_TICKS);
                else if (s.founding.roaring()) t.playCrossAnim(ShifterTitan.CROSS_ROAR, FoundingAbilities.ROAR_ANIM_TICKS);
                else if (slot == 6) t.playCrossAnim(ShifterTitan.CROSS_ROAR, 30);
            }
            case SAVAS_CEKICI -> {
                if (slot == 4) {
                    if (waiting(p, info.name(), s.thornsCd)) return;
                    s.thornsCd = noCooldown(p) ? 0 : SavasCekiciTitan.cdThorns();
                    t.playCrossAnim(ShifterTitan.CROSS_SLAM, 25);
                    thorns(t);
                    crystalDrain(p, 350.0F);
                } else if (slot == 5) {
                    if (waiting(p, info.name(), s.fieldCd)) return;
                    s.fieldCd = noCooldown(p) ? 0 : SavasCekiciTitan.cdField();
                    t.playCrossAnim(ShifterTitan.CROSS_SLAM, 25);
                    field(t);
                    crystalDrain(p, 300.0F);
                } else if (slot == 6) {
                    if (waiting(p, info.name(), s.blockCd)) return;
                    if (!t.onGround()) return;
                    s.blockCd = noCooldown(p) ? 0 : cdBlock();
                    t.playCrossAnim(ShifterTitan.CROSS_SLAM, 25);
                    hardenedWall(t);
                    crystalDrain(p, 100.0F);
                } else if (slot == 8) {
                    if (waiting(p, info.name(), s.impaleCd)) return;
                    s.impaleCd = noCooldown(p) ? 0 : SavasCekiciTitan.cdImpale();
                    t.playCrossAnim(ShifterTitan.CROSS_SLAM, 25);
                    impale(t);
                    crystalDrain(p, 15.0F);
                }
            }
            case ZIRHLI -> {
                if (slot == 4) {
                    boolean on = !t.crossFlag(ShifterTitan.CROSS_BREACH);
                    t.setCrossFlag(ShifterTitan.CROSS_BREACH, on);
                    if (on) t.setCrossFlag(ShifterTitan.CROSS_CLIMB, false);
                    t.level().playSound(null, t.getX(), t.getY() + 5.0, t.getZ(), SoundEvents.TURTLE_EGG_BREAK, SoundSource.HOSTILE, 4.0F, 0.5F);
                } else if (slot == 8) {
                    if (!(t instanceof SaldiriTitan)) {
                        p.displayClientMessage(Component.literal("§c✖ Bu bedenin tırmanma hareketi yok."), true);
                        return;
                    }
                    boolean on = !t.crossFlag(ShifterTitan.CROSS_CLIMB);
                    t.setCrossFlag(ShifterTitan.CROSS_CLIMB, on);
                    if (on) t.setCrossFlag(ShifterTitan.CROSS_BREACH, false);
                    t.level().playSound(null, t.getX(), t.getY() + 5.0, t.getZ(), SoundEvents.TURTLE_EGG_BREAK, SoundSource.HOSTILE, 4.0F, 0.5F);
                } else if (slot == 9) {
                    if (shielded) {
                        t.setCrossFlag(ShifterTitan.CROSS_SHIELD, false);
                    } else if (!s.ctUsed) {
                        s.ctUsed = true;
                        t.setCrossFlag(ShifterTitan.CROSS_BREACH, false);
                        t.setCrossFlag(ShifterTitan.CROSS_SHIELD, true);
                    } else {
                        p.displayClientMessage(Component.literal("§cBilinç aktarımını bu dönüşümde zaten kullandın."), true);
                    }
                }
            }
            case CENE -> {
                if (slot == 4) {
                    if (s.napeTicks > 0) {
                        s.napeTicks = 0;
                        t.setCrossFlag(ShifterTitan.CROSS_NAPE, false);
                        return;
                    }
                    if (waiting(p, info.name(), s.napeCd)) return;
                    if (!Titans.hasHardening(p)) {
                        p.sendSystemMessage(Component.literal("§cBu yetenek için önce Zırh İksiri içmelisin."));
                        return;
                    }
                    s.napeTicks = NAPE_TICKS;
                    s.napeCd = cdNape();
                    t.setCrossFlag(ShifterTitan.CROSS_NAPE, true);
                    t.level().playSound(null, t.getX(), t.getY() + 3.0, t.getZ(), SoundEvents.TURTLE_EGG_BREAK, SoundSource.HOSTILE, 4.0F, 0.5F);
                    drain(p, 5.0F);
                }
            }
            case SALDIRI -> {
                if (slot == 8 && s.fortress.isEmpty() && t.onGround()) {
                    t.playCrossAnim(ShifterTitan.CROSS_SLAM, 25);
                    startFortress(p, t, s);
                }
            }
            default -> {
            }
        }
    }

    /** Oyuncu başka bir titan bedenine geçti: o bedene ait şeyler (bilinç aktarımı hakkı, süren kale) sıfırlanır. */
    private static void bind(State s, ShifterTitan t) {
        if (t.getUUID().equals(s.titan)) return;
        s.titan = t.getUUID();
        s.ctUsed = false;
        s.napeTicks = 0;
        s.fortress = new ArrayList<>();
        s.founding.resetBody();
    }

    /** Savaş Çekici'nin sert bloğu (başka bedende): önünde sertleşmiş kristal duvar. */
    private static void hardenedWall(ShifterTitan t) {
        if (!(t.level() instanceof ServerLevel sl)) return;
        double yaw = Math.toRadians(t.getYRot());
        double fx = -Math.sin(yaw), fz = Math.cos(yaw), rx = fz, rz = -fx;
        double dist = t.getBbWidth() / 2.0 + 4.0;
        int half = Mth.clamp(Math.round(t.getBbWidth()), 3, 8);
        int height = Mth.clamp(Math.round(t.visualHeight() * 0.6F), 4, 20);
        List<KristalKale.Cell> cells = new ArrayList<>();
        int groundY = Mth.floor(t.getY());
        for (int w = -half; w <= half; w++) {
            double x = t.getX() + fx * dist + rx * w, z = t.getZ() + fz * dist + rz * w;
            int y = surfaceY(t, x, z, groundY);
            if (y == Integer.MIN_VALUE) y = groundY;
            for (int h = 0; h < height; h++) {
                for (int d = 0; d < 2; d++) {
                    cells.add(new KristalKale.Cell(BlockPos.containing(x + fx * d, y + h, z + fz * d), d == 1));
                }
            }
        }
        AABB body = t.getBoundingBox();
        cells.removeIf(c -> new AABB(c.pos()).intersects(body));
        KristalKale.place(sl, cells, 0, cells.size(), t.getRandom());
        sl.playSound(null, t.getX(), t.getY(), t.getZ(), SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.HOSTILE, 6.0F, 0.6F);
    }

    // ---------- Savaş Çekici (DAoT performPiercingThorns / SpikeField / Impale) ----------

    private static boolean skip(ShifterTitan t, LivingEntity target) {
        if (target == t || target.getVehicle() == t || t.isShifter(target)) return true;
        return target instanceof Player pl && pl.getVehicle() instanceof ShifterTitan;
    }

    private static int surfaceY(ShifterTitan t, double x, double z, int groundY) {
        for (int dy = 10; dy >= -10; dy--) {
            BlockPos check = BlockPos.containing(x, groundY + dy, z);
            if (t.level().getBlockState(check).isSolid() && !t.level().getBlockState(check.above()).isSolid()) return groundY + dy + 1;
        }
        return Integer.MIN_VALUE;
    }

    private static void thorns(ShifterTitan t) {
        if (!(t.level() instanceof ServerLevel sl)) return;
        int groundY = Mth.floor(t.getY());
        double k = spikeScale(t);
        for (int i = 0; i < 10; i++) {
            double angle = Math.PI * 2.0 * i / 10.0 + (t.getRandom().nextDouble() - 0.5) * 0.6;
            double radius = (5.0 + t.getRandom().nextDouble() * 20.0) * k;
            double x = t.getX() + Math.cos(angle) * radius, z = t.getZ() + Math.sin(angle) * radius;
            int y = surfaceY(t, x, z, groundY);
            if (y == Integer.MIN_VALUE) continue;
            SavasDiken spike = KesifBirligi.WARHAMMER_SPIKE.get().create(sl);
            if (spike == null) continue;
            spike.moveTo(x, y, z, 0.0F, 0.0F);
            spike.setProperties((t.getRandom().nextFloat() - 0.5F) * 30.0F, (t.getRandom().nextFloat() - 0.5F) * 30.0F,
                    (9.0F + t.getRandom().nextFloat() * 12.0F) * (float) k, (1.8F + t.getRandom().nextFloat() * 2.4F) * (float) k);
            spike.setDelay((int) ((radius / k - 5.0) / 20.0 * 15.0) + t.getRandom().nextInt(4));
            spike.setOwner(t.getShifter());
            sl.addFreshEntity(spike);
        }
        AABB box = t.getBoundingBox().inflate(25.0 * k, 6.0 * k, 25.0 * k);
        for (LivingEntity target : sl.getEntitiesOfClass(LivingEntity.class, box)) {
            if (skip(t, target) || target.distanceTo(t) > 25.0F * k) continue;
            if (target instanceof PureTitan pure) {
                if (pure.napeWithin(box)) pure.hitByShifter(t, true);
                continue;
            }
            float dmg = 15.0F; // titanlara da 15
            target.hurt(t.damageSources().mobAttack(t), dmg);
            sl.playSound(null, target.getX(), target.getY(), target.getZ(), Titans.sound("shifter.flesh_hit"), SoundSource.HOSTILE, 8.0F, 0.85F);
            Vec3 dir = new Vec3(target.getX() - t.getX(), 0.0, target.getZ() - t.getZ()).normalize();
            if (target instanceof ShifterTitan other) {
                other.setPendingKnockback(dir.scale(1.5).add(0.0, 2.0, 0.0));
            } else {
                target.setDeltaMovement(target.getDeltaMovement().add(dir.add(0.0, 0.8, 0.0)));
                target.hurtMarked = true;
            }
        }
    }

    private static void field(ShifterTitan t) {
        if (!(t.level() instanceof ServerLevel sl)) return;
        int groundY = Mth.floor(t.getY());
        double k = spikeScale(t);
        for (int i = 0; i < 90; i++) {
            double angle = Math.PI * 2.0 * i / 90.0;
            double radius = (4.0 + (i % 5 + 1) / 5.0 * 26.0) * k;
            double x = t.getX() + Math.cos(angle) * radius, z = t.getZ() + Math.sin(angle) * radius;
            int y = surfaceY(t, x, z, groundY);
            if (y == Integer.MIN_VALUE) continue;
            SavasDiken spike = KesifBirligi.WARHAMMER_SPIKE.get().create(sl);
            if (spike == null) continue;
            spike.moveTo(x, y + 1, z, 0.0F, 0.0F);
            spike.setProperties(0.0F, 0.0F, 1.0F * (float) k, 0.32F * (float) k);
            spike.setDelay((int) ((radius / k - 4.0) / 26.0 * 15.0) + t.getRandom().nextInt(3));
            spike.setOwner(t.getShifter());
            spike.setKind(SavasDiken.FIELD);
            spike.setLifetime(960);
            sl.addFreshEntity(spike);
        }
    }

    private static void impale(ShifterTitan t) {
        if (!(t.level() instanceof ServerLevel sl)) return;
        double k = spikeScale(t);
        double yaw = Math.toRadians(t.getYRot());
        double x = t.getX() - Math.sin(yaw) * 10.0 * k, z = t.getZ() + Math.cos(yaw) * 10.0 * k;
        int y = Mth.floor(t.getY()) - 1;
        AABB box = new AABB(x - 6.0 * k, y, z - 6.0 * k, x + 6.0 * k, y + 53 * k, z + 6.0 * k);
        LivingEntity victim = null;
        double best = Double.MAX_VALUE;
        for (LivingEntity target : sl.getEntitiesOfClass(LivingEntity.class, box)) {
            if (skip(t, target)) continue;
            if (target instanceof ZirhliTitan armored && armored.isConsciousnessTransferActive()) continue;
            if (target instanceof ShifterTitan st && st.crossFlag(ShifterTitan.CROSS_SHIELD)) continue;
            double d = target.distanceToSqr(x, y, z);
            if (d < best) {
                best = d;
                victim = target;
            }
        }
        SavasDiken spike = KesifBirligi.WARHAMMER_SPIKE.get().create(sl);
        if (spike != null) {
            spike.moveTo(x, y, z, 0.0F, 0.0F);
            spike.setProperties(0.0F, 0.0F, 53.0F * (float) k, 12.0F * (float) k);
            spike.setOwner(t.getShifter());
            spike.setKind(SavasDiken.IMPALE);
            if (victim != null) {
                spike.setImpaleTarget(victim.getId());
                if (victim instanceof ShifterTitan st) st.setImpaled(true);
                victim.setDeltaMovement(Vec3.ZERO);
                victim.hurtMarked = true;
            }
            sl.addFreshEntity(spike);
        }
        sl.playSound(null, x, y, z, SoundEvents.GENERIC_EXPLODE, SoundSource.HOSTILE, 8.0F, 0.4F);
        sl.playSound(null, x, y, z, SoundEvents.STONE_BREAK, SoundSource.HOSTILE, 10.0F, 0.5F);
        sl.playSound(null, x, y, z, SoundEvents.POINTED_DRIPSTONE_LAND, SoundSource.HOSTILE, 10.0F, 0.3F);
    }

    // ---------- Zırhlı hücumu: koşarken hızlanır, önündekilere 5 tikte bir çarpar ----------

    private static void tickBreach(ShifterTitan t, State s) {
        if (!t.crossFlag(ShifterTitan.CROSS_BREACH)) return;
        if (t.getShifter() == null || t.isDefeated() || t.isImpaled()) {
            t.setCrossFlag(ShifterTitan.CROSS_BREACH, false);
            return;
        }
        boolean charging = t.isRunning() && t.isMoving();
        t.setCrossCharge(charging ? Math.min(200, t.crossCharge() + 1) : 0);
        if (charging && t.level() instanceof ServerLevel sl) t.crossChargeBreak(sl);
        if (!charging || ++s.chargeTick < 5) return;
        s.chargeTick = 0;
        double yaw = Math.toRadians(t.getYRot());
        Vec3 fwd = new Vec3(-Math.sin(yaw), 0.0, Math.cos(yaw));
        double speed = 1.0 + 0.5 * Math.min(1.0, t.crossCharge() / 200.0);
        AABB box = t.getBoundingBox().inflate(3.0, 2.0, 3.0).move(fwd.scale(3.0));
        for (LivingEntity target : t.level().getEntitiesOfClass(LivingEntity.class, box)) {
            if (skip(t, target)) continue;
            Vec3 to = target.position().subtract(t.position());
            if (to.lengthSqr() > 1.0E-4 && to.normalize().dot(fwd) < 0.3) continue;
            if (target instanceof PureTitan pure) {
                pure.hitByShifter(t, false);
                continue;
            }
            target.hurt(t.damageSources().mobAttack(t), (float) (10.0 * speed));
            if (target instanceof ShifterTitan other) other.setPendingKnockback(fwd.scale(4.0 * speed).add(0.0, 1.0, 0.0));
            else {
                target.setDeltaMovement(target.getDeltaMovement().add(fwd.scale(2.0 * speed).add(0.0, 0.6, 0.0)));
                target.hurtMarked = true;
            }
            t.level().playSound(null, target.getX(), target.getY(), target.getZ(), Titans.sound("shifter.flesh_hit"), SoundSource.HOSTILE, 8.0F, 0.7F);
        }
    }

    // ---------- Kristal kale ----------

    private static void startFortress(ServerPlayer p, ShifterTitan t, State s) {
        int inner = (int) Math.ceil(Math.max(t.getBbWidth(), t.visualHeight() / 5.0) / 2.0) + 3;
        int height = Mth.clamp(Math.round(t.visualHeight() * 0.8F), 8, 40);
        int thick = height >= 30 ? 3 : 2;
        List<KristalKale.Cell> cells = KristalKale.plan(t.level(), t.position(), inner, height, thick, t.getYRot(), t.getRandom());
        AABB body = t.getBoundingBox();
        cells.removeIf(c -> new AABB(c.pos()).intersects(body));
        if (cells.isEmpty()) {
            p.displayClientMessage(Component.literal("§cBurada kale örecek yer yok."), true);
            return;
        }
        s.fortress = cells;
        s.fortressTick = 0;
        s.fortressPlaced = 0;
        s.fortressTicks = height >= 30 ? 100 : 50;
        s.fortressOuter = KristalKale.outerReach(inner, height, thick);
        t.level().playSound(null, t.getX(), t.getY(), t.getZ(), SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.HOSTILE, 6.0F, 0.5F);
    }

    private static void tickFortress(ShifterTitan t, State s) {
        if (s.fortress.isEmpty() || !(t.level() instanceof ServerLevel sl)) return;
        if (t.isDefeated() || t.getShifter() == null) {
            s.fortress = new ArrayList<>();
            return;
        }
        s.fortressTick++;
        int target = Math.min(s.fortress.size(), (int) Math.ceil(s.fortress.size() * (s.fortressTick / (double) s.fortressTicks)));
        BlockPos last = KristalKale.place(sl, s.fortress, s.fortressPlaced, target, t.getRandom());
        s.fortressPlaced = target;
        if (last != null && s.fortressTick % 3 == 0) {
            sl.playSound(null, last, SoundEvents.AMETHYST_CLUSTER_PLACE, SoundSource.BLOCKS, 4.0F, 0.5F + t.getRandom().nextFloat() * 0.3F);
        }
        if (s.fortressTick >= s.fortressTicks) {
            s.fortress = new ArrayList<>();
            KristalKale.moveOutside(t, s.fortressOuter);
        }
    }

    // ---------- Tik ----------

    @SubscribeEvent
    public static void tick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || STATES.isEmpty()) return;
        MinecraftServer server = event.getServer();
        boolean sync = server.getTickCount() % 5 == 0;
        for (Iterator<Map.Entry<UUID, State>> it = STATES.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<UUID, State> e = it.next();
            State s = e.getValue();
            if (s.thornsCd > 0) s.thornsCd--;
            if (s.fieldCd > 0) s.fieldCd--;
            if (s.impaleCd > 0) s.impaleCd--;
            if (s.napeCd > 0) s.napeCd--;
            if (s.blockCd > 0) s.blockCd--;
            ServerPlayer p = server.getPlayerList().getPlayer(e.getKey());
            ShifterTitan t = p != null && p.getVehicle() instanceof ShifterTitan st && st.isShifter(p) && st.isAlive() ? st : null;
            if (t == null) {
                s.founding.tickCooldowns();
            } else {
                bind(s, t);
                s.founding.tick(t);
                tickBreach(t, s);
                tickFortress(t, s);
                if (s.napeTicks > 0 && (--s.napeTicks == 0 || t.isDefeated())) {
                    s.napeTicks = 0;
                    t.setCrossFlag(ShifterTitan.CROSS_NAPE, false);
                }
                if (t.crossFlag(ShifterTitan.CROSS_SHIELD) && t.isDefeated()) t.setCrossFlag(ShifterTitan.CROSS_SHIELD, false);
            }
            if (p != null && sync) syncHud(p, t, s);
            boolean idle = s.thornsCd <= 0 && s.fieldCd <= 0 && s.impaleCd <= 0 && s.napeCd <= 0 && s.blockCd <= 0
                    && s.founding.steamCooldown() <= 0 && s.founding.kickCooldown() <= 0 && s.founding.blastCooldown() <= 0;
            if (t == null && idle && s.lastSync.length == 0) it.remove();
        }
    }

    /** Ekran: başka gücün yeteneklerinin bekleme süreleri ve açık olanlar. Dörtlü: ref, kalan, toplam, açık. */
    private static void syncHud(ServerPlayer p, ShifterTitan t, State s) {
        List<Integer> out = new ArrayList<>();
        add(out, TitanPowers.Power.SAVAS_CEKICI, 4, s.thornsCd, SavasCekiciTitan.cdThorns(), false);
        add(out, TitanPowers.Power.SAVAS_CEKICI, 5, s.fieldCd, SavasCekiciTitan.cdField(), false);
        add(out, TitanPowers.Power.SAVAS_CEKICI, 6, s.blockCd, cdBlock(), false);
        add(out, TitanPowers.Power.SAVAS_CEKICI, 8, s.impaleCd, SavasCekiciTitan.cdImpale(), false);
        add(out, TitanPowers.Power.CENE, 4, s.napeCd, cdNape(), s.napeTicks > 0);
        add(out, TitanPowers.Power.KURUCU, 4, s.founding.steamCooldown(), FoundingAbilities.cdSteam(), s.founding.steaming());
        add(out, TitanPowers.Power.KURUCU, 5, s.founding.kickCooldown(), FoundingAbilities.cdKick(), s.founding.kicking());
        add(out, TitanPowers.Power.KURUCU, 6, s.founding.blastCooldown(), FoundingAbilities.cdBlast(), false);
        add(out, TitanPowers.Power.KURUCU, 8, 0, 0, s.founding.heatActive());
        if (t != null) {
            add(out, TitanPowers.Power.ZIRHLI, 4, 0, 0, t.crossFlag(ShifterTitan.CROSS_BREACH));
            add(out, TitanPowers.Power.ZIRHLI, 8, 0, 0, t.crossFlag(ShifterTitan.CROSS_CLIMB));
            add(out, TitanPowers.Power.ZIRHLI, 9, 0, 0, t.crossFlag(ShifterTitan.CROSS_SHIELD));
        }
        int[] data = out.stream().mapToInt(Integer::intValue).toArray();
        if (java.util.Arrays.equals(data, s.lastSync)) return;
        s.lastSync = data;
        Net.CHANNEL.send(net.minecraftforge.network.PacketDistributor.PLAYER.with(() -> p), new Net.CrossHud(data));
    }

    private static void add(List<Integer> out, TitanPowers.Power power, int slot, int remaining, int total, boolean active) {
        if (remaining <= 0 && !active) return;
        out.add(AbilityCatalog.ref(power, slot));
        out.add(Math.max(0, remaining));
        out.add(total);
        out.add(active ? 1 : 0);
    }


    public static int cdNape() {
        return KbConfig.ticks(KbConfig.CD_NAPE);
    }

    public static int cdBlock() {
        return KbConfig.ticks(KbConfig.CD_BLOCK);
    }
}
