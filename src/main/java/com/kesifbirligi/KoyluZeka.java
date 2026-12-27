package com.kesifbirligi;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Köylü titanının yapay zekâsı: hafıza ve hedef seçimi, hareket ve takılma, dövüş temposu, saldırı okuma,
 * bedene göre yetenek kararları, geri çekilme, dost ateşi. İçinde oyuncu (kukla) varken çalışmaz.
 */
final class KoyluZeka {
    /**
     * Zorluk: {tepki, en kısa ara, en uzun ara, seri, en kısa mola, en uzun mola, okuma %, yetenek arası, yetenek rastgele, boks %}.
     */
    private static final int[][] TEMPO = {
            {20, 45, 75, 2, 60, 90, 15, 220, 140, 0},
            {10, 30, 60, 3, 40, 60, 35, 120, 80, 50},
            {5, 18, 35, 4, 25, 40, 60, 70, 50, 80}};
    /** Bu canın altında geri çekilir (Kolay çekilmez). */
    private static final float[] RETREAT = {0.0F, 0.20F, 0.25F};
    private static final double MEMORY_RANGE = 64.0;
    private static final int MAX_THREATS = 5;

    private static final class Threat {
        float amount;
        long last;
        long farSince = -1L;
    }

    private final ShifterTitan t;
    private final Map<UUID, Threat> threats = new HashMap<>();
    /** Ulaşılamayan (kendi seçtiği) hedefler: bu zamana kadar bırakılır. */
    private final Map<UUID, Long> ignored = new HashMap<>();
    private List<LivingEntity> near = new ArrayList<>();
    @Nullable private UUID current, napeAlert;
    private long napeAlertAt;
    private int scanTimer;
    // Kovalamaca ve vazgeçme
    @Nullable private UUID chaseId;
    private double chaseBest;
    private long chaseBestAt, farChaseSince = -1L;
    // Hareket ve takılma
    @Nullable private Vec3 checkPos;
    private int checkTimer, stuckCount, calmChecks, detourTicks, backTicks;
    private float detourYaw;
    private boolean climbOn;
    // Dövüş
    private int react, gap, combo = 3, pause, abilityTimer = 60, guardTicks, grabTicks, followUp, followSlot, protectTicks,
            spinTicks, chargeHold, breachTicks, ctTicks, blindTimer, crouchTicks, tossWait;
    private boolean stance, stanceRolled, retreating;
    private int grabRetry;
    private int retreatTicks, lastReadId = -1, lastReadStart = Integer.MIN_VALUE;

    KoyluZeka(ShifterTitan titan) {
        this.t = titan;
    }

    // ---------- Dışarıdan ----------

    void reset() {
        threats.clear();
        ignored.clear();
        near = new ArrayList<>();
        current = null;
        napeAlert = null;
        chaseId = null;
        farChaseSince = -1L;
        checkPos = null;
        stuckCount = calmChecks = detourTicks = backTicks = 0;
        climbOn = false;
        react = gap = pause = guardTicks = grabTicks = followUp = protectTicks = spinTicks = chargeHold = breachTicks = ctTicks = 0;
        combo = 3;
        abilityTimer = 60;
        stance = stanceRolled = retreating = false;
        retreatTicks = 0;
    }

    /** Başlangıç hedefi (dönüşmeden önceki saldırgan). */
    void remember(UUID id, float amount) {
        Threat th = threats.computeIfAbsent(id, k -> new Threat());
        th.amount += amount;
        th.last = t.level().getGameTime();
    }

    @Nullable
    UUID currentTarget() {
        return current;
    }

    /** Birisi vurdu (ense vuruşu: hemen o tarafa döner). */
    void onHurt(LivingEntity attacker, float amount, boolean nape) {
        LivingEntity who = resolve(attacker);
        if (who == t || t.isShifter(who) || who.getVehicle() == t) return;
        long now = t.level().getGameTime();
        Threat th = threats.computeIfAbsent(who.getUUID(), k -> new Threat());
        th.amount += Math.max(1.0F, amount);
        th.last = now;
        th.farSince = -1L;
        ignored.remove(who.getUUID());
        if (nape) {
            napeAlert = who.getUUID();
            napeAlertAt = now;
        }
        // Titan kullanıcısı: titandan inince de hatırlansın diye kendisi de
        if (who instanceof ShifterTitan st && !st.isVillagerTitan() && st.getShifter() != null) {
            Threat inner = threats.computeIfAbsent(st.getShifter(), k -> new Threat());
            inner.amount += Math.max(1.0F, amount) * 0.5F;
            inner.last = now;
            inner.farSince = -1L;
        }
        if (threats.size() > MAX_THREATS) {
            UUID weakest = null;
            float low = Float.MAX_VALUE;
            for (Map.Entry<UUID, Threat> e : threats.entrySet()) {
                float v = effective(e.getValue(), now);
                if (v < low && !e.getKey().equals(who.getUUID())) {
                    low = v;
                    weakest = e.getKey();
                }
            }
            if (weakest != null) threats.remove(weakest);
        }
    }

    /** Titanın içindeki oyuncu yerine titanı (titan kullanıcısı ya da saf titan oyuncu). */
    static LivingEntity resolve(LivingEntity e) {
        if (e instanceof Player p && p.getVehicle() instanceof ShifterTitan st && st.isShifter(p)) return st;
        if (e instanceof Player p && p.getVehicle() instanceof PureTitan pt && pt.isHuman(p)) return pt;
        return e;
    }

    /** Yapay zekâ duruyor (kukla, yere serilme, dönüşüm...): duruşlar bırakılır. */
    void pause() {
        if (guardTicks > 0 || stance) {
            t.aiGuard(false);
            guardTicks = 0;
            stance = false;
        }
        stanceRolled = false;
        if (crouchTicks > 0 || t.isTitanCrouching()) {
            t.setFlag(ShifterTitan.CROUCHING, false);
            crouchTicks = 0;
        }
        t.aiBack = false;
        if (chargeHold > 0) t.aiGuard(false); // Savaş: gerili çekiç vurmadan iner
        chargeHold = 0;
    }

    // ---------- Ana döngü ----------

    /** true: meşgul (hedefi var, yürüyor ya da çekiliyor). */
    boolean tick(ServerLevel sl, KoyluTitan.Settings cfg) {
        long now = sl.getGameTime();
        int d = Mth.clamp(cfg.difficulty, 0, 2);
        int[] tp = TEMPO[d];
        if (--scanTimer <= 0) {
            scanTimer = 10;
            scan(sl, now);
        }
        if (gap > 0) gap--;
        if (abilityTimer > 0) abilityTimer--;
        tickTimers();
        t.aiBack = false;

        // Kör: hedef seçemez, olduğu yerde korunur ve savurur
        if (t.isBlinded()) {
            blind();
            return true;
        }
        // Bilinç aktarımı: diz çöker, can dolar
        if (t instanceof ZirhliTitan z && z.isConsciousnessTransferActive()) {
            stop();
            if (--ctTicks <= 0 || t.getHealth() >= t.getMaxHealth() * 0.7F) t.villagerAbility(9);
            return true;
        }
        if (t.isGrabbing()) handleGrab(sl, cfg);
        else grabTicks = 0;

        // ---- Hedef ve gidilecek yer ----
        int cmd = t.founderCommand();
        LivingEntity target = null;
        Vec3 goal = null;
        double w = t.getBbWidth();
        double stop = 3.0;
        boolean commit = false, hold = false;
        ServerPlayer follow = null;
        if (cmd == 1) {
            target = pick(sl, cfg, null, now, true);
            hold = true;
        } else if (cmd == 2) {
            goal = t.founderPos();
            stop = 12.0 + w;
        } else if (cmd == 3) {
            goal = t.founderPos();
            // Kurucu'nun gösterdiği hedef (yanındaki biri değil)
            Entity ordered = t.founderTarget() != null ? sl.getEntity(t.founderTarget()) : null;
            if (ordered instanceof TitanPart part) ordered = part.getParent();
            if (ordered instanceof ShifterTitan.ShifterPart part) ordered = part.getParent();
            target = ordered instanceof LivingEntity l && l.isAlive() && t.validAiTarget(l) ? l : nearestAround(t.founderPos(), 12.0);
            stop = 4.0;
            commit = true;
        } else if (cmd == 4 || cmd == 5) {
            // Muhafız/Nöbet yeri (ya da Kurucu'yu almaya gidiyor): oraya gider, saldırana karşılık verir
            goal = t.founderPos();
            stop = 2.0 + w / 2.0;
            target = pick(sl, cfg, null, now, true);
            hold = true;
        } else {
            switch (t.aiOrder) {
                case KoyluTitan.O_FOLLOW -> {
                    follow = t.aiFollow != null ? sl.getServer().getPlayerList().getPlayer(t.aiFollow) : null;
                    if (follow != null && follow.level() == sl) {
                        goal = follow.position();
                        stop = 10.0 + w / 2.0;
                    } else {
                        follow = null;
                    }
                    target = pick(sl, cfg, follow, now, false);
                }
                case KoyluTitan.O_STAY -> {
                    target = pick(sl, cfg, null, now, false);
                    hold = true;
                }
                case KoyluTitan.O_GOTO -> {
                    if (t.aiPos != null) {
                        goal = t.aiPos;
                        if (new Vec3(t.aiPos.x - t.getX(), 0.0, t.aiPos.z - t.getZ()).length() < 3.0 + w / 2.0) t.aiOrder = KoyluTitan.O_STAY;
                    }
                }
                case KoyluTitan.O_ATTACK -> {
                    Entity e = t.aiTarget != null ? sl.getEntity(t.aiTarget) : null;
                    if (e instanceof TitanPart part) e = part.getParent();
                    if (e instanceof LivingEntity l && l.isAlive() && t.validAiTarget(l)) {
                        target = l;
                        commit = true;
                    } else {
                        t.aiOrder = KoyluTitan.O_FREE;
                        t.aiTarget = null;
                    }
                }
                default -> target = pick(sl, cfg, null, now, false);
            }
        }
        if (target != null && !target.getUUID().equals(current)) {
            stanceRolled = false;
            if (stance) {
                stance = false;
                if (guardTicks <= 0) t.aiGuard(false);
            }
        }
        current = target != null ? target.getUUID() : null;

        double yaw = Math.toRadians(t.getYRot());
        Vec3 forward = new Vec3(-Math.sin(yaw), 0.0, Math.cos(yaw));
        double reach = ShifterTitan.attackRange() * t.reachScale();
        boolean inReach = target != null && t.inReach(target, forward, reach, 0.5);
        double edge = target != null ? edgeDistance(target) : 0.0;
        float hp = t.getHealth() / t.getMaxHealth();

        // ---- Vazgeçme: kendi seçtiği hedefe 15 saniyede yaklaşamazsa 30 saniye bırakır ----
        if (target != null && !commit && !hold) {
            double dist = flat(target.position().subtract(t.position())).length();
            if (!target.getUUID().equals(chaseId)) {
                chaseId = target.getUUID();
                chaseBest = dist;
                chaseBestAt = now;
            } else if (dist < chaseBest - 2.0 || inReach) {
                chaseBest = Math.min(chaseBest, dist);
                chaseBestAt = now;
            } else if (now - chaseBestAt > 300) {
                ignored.put(target.getUUID(), now + 600);
                chaseId = null;
                target = null;
                current = null;
                inReach = false;
            }
        }

        // ---- Geri çekilme ----
        // Sadece zarar verebilecek bir titandan çekilir; tehdit gidince ya da hedef yorgun düşünce hemen bırakır
        boolean danger = dangerous(target) && !eatable(target, cfg);
        if (!retreating && danger && d > 0 && hp < RETREAT[d] && !t.staminaTooLow() && !commit && cmd == 0) startRetreat(target, d);
        if (retreating && (!danger || ++retreatTicks > 1200 || hp >= 0.5F || t.staminaTooLow() || commit || cmd != 0)) retreating = false;
        boolean cornered = retreating && target != null && (edge < reach * 0.8 || stuckCount >= 2);
        boolean fight = target != null && (!retreating || cornered);

        // ---- Hareket ----
        Vec3 face = null;
        if (fight) {
            face = target.position();
            if (!inReach && !hold) {
                goal = approachPoint(sl, target, reach);
                stop = Math.max(1.0, reach * 0.3);
            } else if (inReach) {
                goal = null;
            }
            // Ayağının dibindeki küçük hedefe yumruk değmiyor: birkaç adım geri
            if (!inReach && small(target) && flat(target.position().subtract(t.position())).length() < w * 0.5 + 1.0) backTicks = 20;
        } else if (retreating && target != null) {
            Vec3 away = flat(t.position().subtract(target.position()));
            if (away.lengthSqr() < 1.0E-4) away = forward;
            goal = follow != null ? follow.position() : t.position().add(away.normalize().scale(30.0));
            stop = 4.0;
        }
        boolean moving = false, running = false;
        double goalDist = 0.0;
        Vec3 toGoal = null;
        if (goal != null) {
            toGoal = flat(goal.subtract(t.position()));
            goalDist = toGoal.length() - w / 2.0;
            if (goalDist > stop) {
                moving = true;
                running = (goalDist > 20.0 || retreating) && t.runSpeed() > t.walkSpeed();
                if (face == null || !fight) face = goal;
            }
        }
        if (backTicks > 0) {
            backTicks--;
            moving = true;
            running = false;
            t.aiBack = true;
        }
        float wantYaw = face != null ? yawTo(face) : t.getYRot();
        if (detourTicks > 0 && moving && !t.aiBack) {
            detourTicks--;
            wantYaw = detourYaw;
        }
        if (face != null || detourTicks > 0) {
            float turned = t.getYRot() + Mth.clamp(Mth.wrapDegrees(wantYaw - t.getYRot()), -12.0F, 12.0F);
            t.setYRot(turned);
            t.yBodyRot = turned;
            t.yHeadRot = turned;
        }
        // Savaş çekici gerip bekliyor ya da hücum ediliyorsa yürümez
        if (chargeHold > 0) moving = false;
        t.setFlag(ShifterTitan.MOVING, moving);
        t.setFlag(ShifterTitan.RUNNING, running);
        t.aiSpeed = moving ? (running ? t.runSpeed() : t.walkSpeed()) : 0.0;
        if (moving && toGoal != null && !t.aiBack) checkStuck(toGoal, goalDist);
        else {
            checkPos = null;
            checkTimer = 0;
        }
        tickClimb();

        // ---- Dövüş ----
        if (fight) {
            combat(sl, cfg, target, inReach, edge, hp, d, tp, now);
        } else {
            if (stance && guardTicks <= 0) {
                stance = false;
                t.aiGuard(false);
            }
            if (!(t instanceof ZirhliTitan) || !moving) setCrouch(false);
        }
        // Zırhlı hücumu: yakına gelince ya da 5 saniye sonra biter
        if (t instanceof ZirhliTitan z && z.isBreaching()) {
            if (++breachTicks > 100 || target == null || edge < 6.0 || retreating) t.villagerAbility(4);
        } else {
            breachTicks = 0;
        }
        return target != null || moving || retreating;
    }

    // ---------- Hedef seçimi ----------

    private void scan(ServerLevel sl, long now) {
        near = sl.getEntitiesOfClass(LivingEntity.class, t.getBoundingBox().inflate(KbConfig.d(KbConfig.VILLAGER_SCAN), 16.0, KbConfig.d(KbConfig.VILLAGER_SCAN)),
                e -> e != t && e.isAlive() && e.getVehicle() != t);
        ignored.values().removeIf(until -> until < now);
        if (napeAlert != null && now - napeAlertAt > 60) napeAlert = null;
        Map<UUID, Threat> moved = new HashMap<>();
        for (Iterator<Map.Entry<UUID, Threat>> it = threats.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<UUID, Threat> e = it.next();
            Entity ent = sl.getEntity(e.getKey());
            // Yenik düşen titan: içindeki kişi hedef olur (yorgun titan kullanıcısı)
            if (ent instanceof ShifterTitan st && st.isDefeated() && st.getShifter() != null) {
                moved.put(st.getShifter(), e.getValue());
                it.remove();
                continue;
            }
            if (ent == null) {
                // Başka boyutta ya da yüklenmemiş: oyuncuysa ve başka boyuttaysa unutulur
                ServerPlayer p = sl.getServer().getPlayerList().getPlayer(e.getKey());
                if (p != null && p.level() != sl || p == null && now - e.getValue().last > 1200) it.remove();
                continue;
            }
            if (!t.validAiTarget(ent)) {
                it.remove();
                continue;
            }
            if (ent.distanceTo(t) > MEMORY_RANGE) {
                Threat th = e.getValue();
                if (th.farSince < 0) th.farSince = now;
                else if (now - th.farSince > 200) it.remove();
            } else {
                e.getValue().farSince = -1L;
            }
        }
        for (Map.Entry<UUID, Threat> e : moved.entrySet()) {
            Threat th = threats.computeIfAbsent(e.getKey(), k -> new Threat());
            th.amount += e.getValue().amount;
            th.last = Math.max(th.last, e.getValue().last);
        }
    }

    /** Tehdit: verilen hasar, her 10 saniyede yarıya iner. */
    private static float effective(Threat th, long now) {
        return th.amount * (float) Math.pow(0.5, (now - th.last) / 200.0);
    }

    @Nullable
    private LivingEntity pick(ServerLevel sl, KoyluTitan.Settings cfg, @Nullable ServerPlayer follow, long now, boolean reachOnly) {
        double reach = ShifterTitan.attackRange() * t.reachScale() + t.getBbWidth();
        // 1) Ensesine vuran
        if (napeAlert != null) {
            LivingEntity e = living(sl, napeAlert);
            if (e != null) e = resolve(e);
            if (e != null && t.validAiTarget(e)) return e;
        }
        // 2) Takip ettiği oyuncuya saldıran titan (tarafsız modda yok)
        if (follow != null && cfg.side != KoyluTitan.NEUTRAL && follow.getLastHurtByMob() != null) {
            LivingEntity h = resolve(follow.getLastHurtByMob());
            if ((h instanceof PureTitan || h instanceof ShifterTitan) && t.validAiTarget(h) && !ignored.containsKey(h.getUUID())) {
                remember(h.getUUID(), 1.0F);
                return h;
            }
        }
        // 3) Saldırganlar: en tehlikelisi (mevcut hedef iki kat geride kalmadıkça değişmez)
        LivingEntity best = null, cur = null;
        double bestScore = 0.0, curScore = 0.0;
        for (Map.Entry<UUID, Threat> e : threats.entrySet()) {
            if (ignored.containsKey(e.getKey())) continue;
            LivingEntity l = living(sl, e.getKey());
            if (l != null) l = resolve(l); // titana girdiyse titanı
            if (l == null || !t.validAiTarget(l) || l.distanceTo(t) > MEMORY_RANGE) continue;
            if (reachOnly && l.distanceTo(t) > reach) continue;
            double score = effective(e.getValue(), now) / (1.0 + l.distanceTo(t) / 32.0) + 0.01;
            if (score > bestScore) {
                bestScore = score;
                best = l;
            }
            if (l.getUUID().equals(current)) {
                cur = l;
                curScore = score;
            }
        }
        if (cur != null && curScore * 2.0 >= bestScore) return cur;
        if (best != null) return best;
        if (reachOnly || cfg.side == KoyluTitan.NEUTRAL) return null;
        // 4) Tarafa göre: saf titanlar (elinde biri olan önce), düşman modunda oyuncular ve köylüler de
        LivingEntity pickBest = null;
        double pickScore = Double.MAX_VALUE;
        for (LivingEntity l : near) {
            LivingEntity r = resolve(l);
            if (r != l && near.contains(r)) continue; // titandaki oyuncu: titanı listede zaten
            if (!sideWanted(r, cfg) || !t.validAiTarget(r) || ignored.containsKey(r.getUUID())) continue;
            if (KurucuEmir.isFounder(r) || follow != null && r == follow || isPuppeteer(r)) continue;
            double score = r.distanceTo(t);
            if (r instanceof PureTitan pt && holdsSomeone(pt)) score -= 20.0; // kurtarma
            if (r.getUUID().equals(current)) score -= 6.0; // hedef değiştirmekte isteksiz
            if (score < pickScore) {
                pickScore = score;
                pickBest = r;
            }
        }
        return pickBest;
    }

    /** Taraf ayarı bu varlığı hedef yapar mı: dost ve düşman saf titanlara, düşman oyunculara, köylülere ve titanlarına. */
    private boolean sideWanted(LivingEntity l, KoyluTitan.Settings cfg) {
        if (cfg.side == KoyluTitan.NEUTRAL) return false;
        if (l instanceof PureTitan) return true;
        if (cfg.side != KoyluTitan.HOSTILE) return false;
        if (l instanceof ShifterTitan st) return !st.isVillagerTitan() && st.getControllingPassenger() instanceof Player;
        if (l instanceof Player p) return !p.isCreative() && !p.isSpectator() && !(p.getVehicle() instanceof ShifterTitan);
        return Titans.isVillagerLike(l);
    }

    /** Düşman mı: saldırgan ya da tarafa göre hedef. */
    private boolean enemy(LivingEntity l, KoyluTitan.Settings cfg) {
        LivingEntity r = resolve(l);
        if (r == t || t.isShifter(r)) return false;
        if (r.getUUID().equals(current) || threats.containsKey(r.getUUID())) return true;
        return sideWanted(r, cfg) && !KurucuEmir.isFounder(r) && t.validAiTarget(r);
    }

    private boolean isPuppeteer(LivingEntity l) {
        return l instanceof Player && l.getVehicle() instanceof ShifterTitan st && st.isPuppet(l);
    }

    private static boolean holdsSomeone(PureTitan pt) {
        for (Entity p : pt.getPassengers()) {
            if (p instanceof Player || Titans.isVillagerLike(p)) return true;
        }
        return false;
    }

    @Nullable
    private static LivingEntity living(ServerLevel sl, UUID id) {
        Entity e = sl.getEntity(id);
        if (e instanceof TitanPart part) e = part.getParent();
        return e instanceof LivingEntity l ? l : null;
    }

    @Nullable
    private LivingEntity nearestAround(Vec3 at, double range) {
        LivingEntity best = null;
        double bestDist = range * range;
        for (LivingEntity l : near) {
            LivingEntity r = resolve(l);
            if (!t.validAiTarget(r) || KurucuEmir.isFounder(r)) continue;
            double dd = r.position().distanceToSqr(at);
            if (dd < bestDist) {
                bestDist = dd;
                best = r;
            }
        }
        return best;
    }

    // ---------- Hareket ----------

    /** Hedefe yaklaşma noktası: aynı hedefe giden dost köylü titanı varsa yandan dolanır. */
    private Vec3 approachPoint(ServerLevel sl, LivingEntity target, double reach) {
        Vec3 from = flat(t.position().subtract(target.position()));
        if (from.lengthSqr() < 1.0E-4) return target.position();
        for (LivingEntity l : near) {
            if (l instanceof ShifterTitan other && other != t && other.isVillagerTitan() && target.getUUID().equals(other.zeka.currentTarget())
                    && other.distanceTo(t) < 20.0 && other.getUUID().compareTo(t.getUUID()) < 0) {
                double a = Math.toRadians(t.getUUID().hashCode() % 2 == 0 ? 55.0 : -55.0);
                Vec3 n = from.normalize();
                Vec3 rot = new Vec3(n.x * Math.cos(a) - n.z * Math.sin(a), 0.0, n.x * Math.sin(a) + n.z * Math.cos(a));
                return target.position().add(rot.scale(reach * 0.6 + t.getBbWidth() / 2.0 + target.getBbWidth() / 2.0));
            }
        }
        return target.position();
    }

    /** Yarım saniyede neredeyse hiç ilerleyemezse takılmıştır. */
    private void checkStuck(Vec3 toGoal, double goalDist) {
        if (t.isTitanAttacking() || t.inJumpArc() || !t.onGround() && !climbing()) {
            checkPos = null;
            checkTimer = 0;
            return;
        }
        if (checkPos == null) {
            checkPos = t.position();
            checkTimer = 0;
            return;
        }
        if (++checkTimer < 10) return;
        double moved = t.position().distanceTo(checkPos);
        checkPos = t.position();
        checkTimer = 0;
        if (moved < 0.7) {
            calmChecks = 0;
            onStuck(toGoal, goalDist);
        } else if (moved > 1.5 && ++calmChecks >= 3) {
            stuckCount = 0;
        }
    }

    private void onStuck(Vec3 toGoal, double goalDist) {
        stuckCount++;
        Vec3 dir = toGoal.lengthSqr() > 1.0E-4 ? toGoal.normalize() : flat(t.getLookAngle()).normalize();
        double scale = Mth.clamp(goalDist / 30.0, 0.25, 1.0);
        int n = stuckCount;
        // 1. çare: zıpla (mesafeye göre kısa ya da uzun)
        if ((n == 1 || n == 2 || n == 5) && t.aiJump(dir.x * scale, dir.z * scale)) return;
        // 2. çare: bedene özel (tırman, tünel aç, yık)
        if ((n == 2 || n == 3) && bodyUnstuck()) return;
        // 3. çare: daha açık tarafa dolan
        int side = openSide(dir);
        if (n % 2 == 0) side = -side;
        detourYaw = (float) (Math.atan2(-dir.x, dir.z) * Mth.RAD_TO_DEG) + side * (n >= 6 ? 120.0F : 70.0F);
        detourTicks = 40;
    }

    /** Sol mu sağ mı daha açık (1: sol, -1: sağ). */
    private int openSide(Vec3 dir) {
        Vec3 left = new Vec3(dir.z, 0.0, -dir.x);
        int l = 0, r = 0;
        for (int i = 3; i <= 12; i += 3) {
            if (!solidAt(t.position().add(left.scale(i + t.getBbWidth() / 2.0)))) l++;
            if (!solidAt(t.position().subtract(left.scale(i + t.getBbWidth() / 2.0)))) r++;
        }
        return l >= r ? 1 : -1;
    }

    private boolean solidAt(Vec3 p) {
        for (double dy : new double[]{0.5, 3.0, 6.0}) {
            if (t.level().getBlockState(net.minecraft.core.BlockPos.containing(p.x, t.getY() + dy, p.z)).isSolid()) return true;
        }
        return false;
    }

    private boolean bodyUnstuck() {
        if (t instanceof ZirhliTitan z) {
            if (!z.isClimbEnabled() && !z.isBreaching()) {
                t.villagerAbility(8);
                climbOn = true;
                return true;
            }
            if (t.griefing() && z.isLegsShattered() && !z.isBreaching() && !z.isInChargeRecovery()) {
                if (z.isClimbEnabled()) t.villagerAbility(8);
                climbOn = false;
                t.villagerAbility(4);
                return true;
            }
            return false;
        }
        if (t instanceof SaldiriTitan s && !(t instanceof KurucuTitan)) {
            if (t.villagerHardening() && !s.isArmsHardened()) {
                t.villagerAbility(6);
                return true;
            }
            return false;
        }
        if (t instanceof JawTitan j && t.griefing() && j.barrageCooldown() <= 0 && !j.isBarraging()) {
            t.villagerAbility(3);
            return true;
        }
        return false;
    }

    private boolean climbing() {
        return t instanceof ZirhliTitan z && z.isTitanClimbing() || t instanceof SaldiriTitan s && s.isTitanClimbing();
    }

    /** Zırhlı: duvarı aşınca tırmanmayı kapatır. */
    private void tickClimb() {
        if (climbOn && t instanceof ZirhliTitan z && stuckCount == 0 && !z.isTitanClimbing() && z.isClimbEnabled()) {
            t.villagerAbility(8);
            climbOn = false;
        }
    }

    private void stop() {
        t.aiSpeed = 0.0;
        t.setFlag(ShifterTitan.MOVING, false);
        t.setFlag(ShifterTitan.RUNNING, false);
    }

    // ---------- Dövüş ----------

    private void tickTimers() {
        if (guardTicks > 0 && --guardTicks == 0 && !stance) t.aiGuard(false);
        if (protectTicks > 0 && --protectTicks == 0 && t instanceof SaldiriTitan s && s.isProtecting()) t.villagerAbility(s.protectSlot());
        if (spinTicks > 0 && --spinTicks == 0 && t instanceof SavasCekiciTitan sv && sv.isSpinning()) t.villagerAbility(3);
        if (chargeHold > 0 && --chargeHold == 0) t.useInput(false); // Savaş: güçlü yere vuruş
        if (crouchTicks > 0 && --crouchTicks == 0) t.setFlag(ShifterTitan.CROUCHING, false);
        if (followUp > 0 && --followUp == 0 && followSlot > 0 && !t.isTitanAttacking()) {
            t.villagerAbility(followSlot);
            followSlot = 0;
        }
        if (t instanceof ZirhliTitan z && z.tossPhase() == 1 && --tossWait <= 0) z.aiReleaseToss();
    }

    /** Bu hedefe atılan yumruk: 5 yumruktan önce yetenek kullanılmaz (savunma hariç). */
    private int punches;
    @Nullable private UUID punchFor;

    private void combat(ServerLevel sl, KoyluTitan.Settings cfg, LivingEntity target, boolean inReach, double edge, float hp, int d,
                        int[] tp, long now) {
        if (!target.getUUID().equals(punchFor)) {
            punchFor = target.getUUID();
            punches = 0;
        }
        boolean early = punches < 5 && hp >= 0.4F;
        // Yorgun düşmüş titan kullanıcısı: hiç vurmaz, alan yeteneği kullanmaz; yanına gidip tutar (tutunca yer)
        if (eatable(target, cfg)) {
            setCrouch(false);
            if (stance) {
                stance = false;
                if (guardTicks <= 0) t.aiGuard(false);
            }
            if (!t.isGrabbing() && !t.isTitanAttacking() && --grabRetry <= 0 && edge < 10.0 && frontDot(target) > 0.5) {
                grabRetry = 10;
                try {
                    t.aiGrab();
                } catch (RuntimeException ignored) {
                }
            }
            return;
        }
        boolean titan = target instanceof ShifterTitan;
        // Saldırı okuma: menzildeki düşman titan vuruşa başlayınca vuruş inmeden korunur
        if (!t.isGrabbing()) readAttacks(cfg, tp);
        // Boks duruşu (Saldırı ve Zırhlı, titanlara karşı)
        boolean stanceBody = t instanceof SaldiriTitan || t instanceof ZirhliTitan;
        if (stanceBody && titan && edge < ShifterTitan.attackRange() * t.reachScale() + 6.0) {
            if (!stanceRolled) {
                stanceRolled = true;
                stance = t.getRandom().nextInt(100) < tp[9];
            }
            if (stance && !t.isArmed() && !t.isGuardBroken() && !t.isGrabbing()) t.aiGuard(true);
        } else if (stance) {
            stance = false;
            if (guardTicks <= 0) t.aiGuard(false);
        }
        // Zırhlı: yerdeki insana eğilip vurur (direkler ayaktayken değmiyor)
        setCrouch(t instanceof ZirhliTitan && inReach && small(target) && target.getY() + target.getBbHeight() < t.getY() + 4.0);

        // Temel saldırılar (zorluğa göre tempo)
        boolean guarding = guardTicks > 0 && !stance;
        boolean guardBreak = d > 0 && target instanceof ShifterTitan st && st.isGuarding() && facing(st, t);
        if (!inReach) react = tp[0];
        if (pause > 0) {
            pause--;
        } else if (inReach && !guarding && !t.isTitanAttacking() && !t.attackOnCooldown() && !t.isGrabbing() && chargeHold <= 0) {
            if (react > 0) {
                react--;
            } else if (gap <= 0) {
                if (!(opening(target) && !early && heavy(d))) {
                    try {
                        t.triggerAttack();
                        punches++;
                    } catch (RuntimeException ignored) {
                    }
                }
                // Gard kırma: rakip korunuyorsa üst üste hızlı vurur
                gap = guardBreak ? 6 + t.getRandom().nextInt(5) : tp[1] + t.getRandom().nextInt(tp[2] - tp[1] + 1);
                if (--combo <= 0) {
                    combo = tp[3];
                    pause = guardBreak ? 0 : tp[4] + t.getRandom().nextInt(tp[5] - tp[4] + 1);
                }
            }
        }
        // Yetenekler
        if (abilityTimer <= 0 && !early && !t.isTitanAttacking() && !t.isGrabbing() && chargeHold <= 0 && !guarding) {
            boolean used;
            try {
                used = d == 0 ? easyAbility(target, inReach, cfg) : bodyAbility(sl, cfg, target, inReach, edge, hp, d, now);
            } catch (RuntimeException e) {
                used = false;
            }
            abilityTimer = used ? tp[7] + t.getRandom().nextInt(tp[8]) : 10;
        }
    }

    /** Düşman titanların vuruşunu görüp korunur (Çene geri sıçrar). */
    private void readAttacks(KoyluTitan.Settings cfg, int[] tp) {
        double range = ShifterTitan.attackRange() * t.reachScale() + t.getBbWidth() + 6.0;
        for (LivingEntity l : near) {
            if (!(l instanceof ShifterTitan e) || !enemy(e, cfg) || e.distanceTo(t) > range) continue;
            if (!e.isTitanAttacking() || e.attackElapsed() > 6 || !facing(e, t)) continue;
            int start = e.tickCount - e.attackElapsed();
            if (e.getId() == lastReadId && Math.abs(start - lastReadStart) <= 1) continue;
            lastReadId = e.getId();
            lastReadStart = start;
            if (t.getRandom().nextInt(100) >= tp[6]) continue;
            if (t instanceof JawTitan) {
                double yaw = Math.toRadians(t.getYRot());
                t.aiJump(Math.sin(yaw) * 0.3, -Math.cos(yaw) * 0.3);
            } else if (!t.isGuardBroken()) {
                t.aiGuard(true);
                guardTicks = 25;
            }
            return;
        }
    }

    /** Açık: yere serilmiş, gardı kırık, kör, etkisiz ya da Zırhlı hücumdan toparlanıyor. */
    private static boolean opening(LivingEntity target) {
        if (!(target instanceof ShifterTitan st)) return false;
        return st.isKnocked() || st.isGuardBroken() || st.isBlinded() || st.isIncapacitated()
                || st instanceof ZirhliTitan z && z.isInChargeRecovery();
    }

    /** Ağır vuruşunu kullanır (açık yakalayınca). */
    private boolean heavy(int d) {
        if (d == 0) return false;
        if (t instanceof KurucuTitan) return false;
        if (t instanceof DisiTitan) {
            t.villagerAbility(2); // tekme
            return true;
        }
        if (t instanceof SaldiriTitan) {
            t.villagerAbility(4);
            return true;
        }
        if (t instanceof ZirhliTitan z && z.heavyCooldown() <= 0) {
            t.villagerAbility(3);
            return true;
        }
        if (t instanceof SavasCekiciTitan sv && sv.hasHammer()) {
            t.villagerAbility(1);
            return true;
        }
        if (t instanceof JawTitan j && j.chompCooldown() <= 0) {
            t.villagerAbility(5);
            return true;
        }
        return false;
    }

    /** Kolay: eskisi gibi, menzildeyken temel yeteneklerden rastgele biri. */
    private boolean easyAbility(LivingEntity target, boolean inReach, KoyluTitan.Settings cfg) {
        int[] slots;
        if (t instanceof KurucuTitan || t instanceof DisiTitan) slots = new int[]{1, 2};
        else if (t instanceof SaldiriTitan) slots = new int[]{1, 2, 4};
        else if (t instanceof ZirhliTitan) slots = new int[]{1, 2};
        else if (t instanceof JawTitan) slots = new int[]{1, 2};
        else if (t instanceof SavasCekiciTitan) slots = new int[]{2};
        else return false;
        boolean jaw = t instanceof JawTitan;
        if (!inReach && !jaw) return false;
        int slot = slots[t.getRandom().nextInt(slots.length)];
        if (slot == 1 && !jaw && innocent(cfg, frontPoint(5.0), 9.0)) return false;
        t.villagerAbility(slot, jaw && slot == 1 ? target.getId() : -1);
        return true;
    }

    private boolean bodyAbility(ServerLevel sl, KoyluTitan.Settings cfg, LivingEntity target, boolean inReach, double edge, float hp, int d,
                                long now) {
        boolean titan = target instanceof ShifterTitan;
        boolean pure = target instanceof PureTitan;
        boolean small = small(target);
        double reach = ShifterTitan.attackRange() * t.reachScale();
        float stamina = t.villagerStaminaFraction();
        boolean cheapOnly = stamina < 0.25F && cfg.autoRevert;
        double dot = frontDot(target);
        if (edge > 25.0) {
            if (farChaseSince < 0) farChaseSince = now;
        } else {
            farChaseSince = -1L;
        }

        if (t instanceof KurucuTitan) {
            if (small && edge < 8.0 && dot > 0.5 && grabWanted(target)) {
                t.aiGrab();
                return true;
            }
            if (frontCount(cfg, reach + 2.0) >= 2 && !innocent(cfg, frontPoint(5.0), 9.0)) return use(1);
            if (titan && edge < 4.0) return use(2);
            if (hp < 0.4F && target instanceof ShifterTitan st && st.isTitanAttacking() && t instanceof SaldiriTitan s && !s.isProtecting()) {
                protectTicks = 30;
                return use(3);
            }
            return false;
        }
        if (t instanceof DisiTitan f) {
            if (small && edge < 8.0 && dot > 0.5 && grabWanted(target)) {
                t.aiGrab();
                return true;
            }
            // Kanca atmış düşmanlar: telleri koparır (dosta dokunmaz)
            if (f.wireCooldown() <= 0 && !f.isWireYanking() && hookedEnemy(cfg)) return use(4);
            if (frontCount(cfg, reach + 2.0) >= 2 && !innocent(cfg, frontPoint(5.0), 9.0)) return use(1);
            // Tekme: titan kullanıcısını savurur, saf titanın ensesini koparır
            if ((titan || pure) && edge < 6.0 && dot > 0.5) return use(2);
            if (hp < 0.4F && target instanceof ShifterTitan st && st.isTitanAttacking() && !f.isProtecting()) {
                protectTicks = 30;
                return use(f.protectSlot());
            }
            if (inReach && t.getRandom().nextInt(3) == 0) return use(2);
            return false;
        }
        if (t instanceof SaldiriTitan s) {
            if (small && edge < 8.0 && dot > 0.5 && grabWanted(target)) {
                t.aiGrab();
                return true;
            }
            if (frontCount(cfg, reach + 2.0) >= 2 && !innocent(cfg, frontPoint(5.0), 9.0)) return use(1);
            if (titan && edge < 4.0) {
                if (d == 2) {
                    followSlot = 4;
                    followUp = 22;
                }
                return use(2);
            }
            if (hp < 0.4F && target instanceof ShifterTitan st && st.isTitanAttacking() && !s.isProtecting()) {
                protectTicks = 30;
                return use(3);
            }
            if (t.villagerHardening() && titan && !s.isArmsHardened() && !cheapOnly) return use(6);
            if (inReach && t.getRandom().nextInt(3) == 0) return use(t.getRandom().nextBoolean() ? 4 : 2);
            return false;
        }
        if (t instanceof ZirhliTitan z) {
            if (hp < 0.3F && !z.isConsciousnessTransferUsed()) {
                ctTicks = 600;
                return use(9);
            }
            if (edge > 25.0 && !z.isLegsShattered() && now - farChaseSince > 200) return use(5);
            if (edge > 25.0 && z.isLegsShattered() && !z.isBreaching() && !z.isInChargeRecovery() && !cheapOnly
                    && !innocent(cfg, t.position().add(flat(target.position().subtract(t.position())).normalize().scale(12.0)), 12.0)) {
                if (z.isClimbEnabled()) t.villagerAbility(8);
                climbOn = false;
                breachTicks = 0;
                return use(4);
            }
            if (titan && edge >= 10.0 && edge <= 40.0 && dot > 0.8 && pureNear(12.0) && z.tossPhase() == 0) {
                tossWait = 8;
                return use(6);
            }
            if (z.heavyCooldown() <= 0 && opening(target)) return use(3);
            boolean ground = small && target.getY() + target.getBbHeight() < t.getY() + 4.0;
            if (inReach && z.stompCooldown() <= 0 && (frontCount(cfg, reach + 2.0) >= 2 || ground) && !innocent(cfg, frontPoint(5.0), 9.0)) return use(1);
            if (edge < 4.0 && z.kickCooldown() <= 0) {
                if (d == 2 && z.heavyCooldown() <= 0) {
                    followSlot = 3;
                    followUp = 22;
                }
                return use(2);
            }
            if (small && edge < 8.0 && dot > 0.5 && grabWanted(target)) {
                t.aiGrab();
                return true;
            }
            return false;
        }
        if (t instanceof JawTitan j) {
            if (behindEnemy(cfg, 6.0) && j.kickbackCooldown() <= 0) return use(2);
            if (edge >= 12.0 && edge <= 60.0 && j.pounceCooldown() <= 0 && t.onGround()) {
                t.villagerAbility(1, target.getId());
                if (d == 2) {
                    followSlot = 5;
                    followUp = 30;
                }
                return true;
            }
            if (edge <= 6.0 && dot > 0.5 && j.chompCooldown() <= 0 && (titan || pure || small && grabWanted(target))) return use(5);
            if (inReach && (titan || frontCount(cfg, reach + 2.0) >= 2) && j.barrageCooldown() <= 0 && !cheapOnly
                    && !innocent(cfg, frontPoint(6.0), 9.0)) return use(3);
            if (t.villagerHardening() && !j.napeHardened() && smallEnemyNear(cfg, 12.0)) return use(4);
            return false;
        }
        if (t instanceof SavasCekiciTitan sv) {
            if (!t.onGround()) return false;
            if (!sv.hasHammer()) return use(9);
            if ((aroundCount(cfg, 30.0) >= 3 || smallAroundCount(cfg, 30.0) >= 2) && sv.fieldCooldown() <= 0 && !cheapOnly
                    && !innocent(cfg, t.position(), 31.0)) {
                if (d == 2 && sv.impaleCooldown() <= 0) {
                    followSlot = 8;
                    followUp = 40;
                }
                return use(5);
            }
            if (aroundCount(cfg, 25.0) >= 2 && sv.thornsCooldown() <= 0 && !cheapOnly && !innocent(cfg, t.position(), 26.0)) return use(4);
            if ((titan || pure) && sv.impaleCooldown() <= 0 && edge >= 2.0 && edge <= 14.0 && dot > 0.85
                    && !innocent(cfg, frontPoint(10.0), 7.0)) return use(8);
            if (surrounded(cfg) && !innocent(cfg, t.position(), reach + t.getBbWidth() + 2.0)) {
                spinTicks = 60;
                return use(3);
            }
            if (edge >= 8.0 && edge <= 20.0 && dot > 0.85 && !innocent(cfg, frontPoint(14.0), 8.0)) {
                t.useInput(true); // çekici gerer (korunur), bırakınca güçlü yere vuruş
                chargeHold = 20;
                return true;
            }
            if (small && edge < 10.0 && dot > 0.5 && grabWanted(target)) {
                t.aiGrab();
                return true;
            }
            if (inReach) return use(t.getRandom().nextBoolean() || innocent(cfg, frontPoint(4.0), 5.0) ? 1 : 2);
            return false;
        }
        return false;
    }

    /** Dişi Titan'a kanca atmış, düşman (saldıran ya da tarafına göre hedef) bir oyuncu var mı. */
    private boolean hookedEnemy(KoyluTitan.Settings cfg) {
        for (net.minecraft.server.level.ServerPlayer p : Odm.hookedOn(t)) {
            if (threats.containsKey(p.getUUID()) || sideWanted(p, cfg)) return true;
        }
        return false;
    }

    private boolean use(int slot) {
        t.villagerAbility(slot);
        return true;
    }

    /** Canı azaldı: bedene göre son çare, sonra geri çekilme. */
    private void startRetreat(LivingEntity target, int d) {
        retreating = true;
        retreatTicks = 0;
        try {
            if (t instanceof ZirhliTitan z && !z.isConsciousnessTransferUsed()) {
                ctTicks = 600;
                t.villagerAbility(9);
                retreating = false; // bilinç aktarımı yeter
            } else if (t instanceof SavasCekiciTitan sv && sv.fieldCooldown() <= 0 && t.onGround()) {
                t.villagerAbility(5);
            } else if (t instanceof SaldiriTitan s && !(t instanceof KurucuTitan) && !(t instanceof DisiTitan) && t.villagerHardening() && s.siperCooldown() <= 0
                    && t.onGround() && frontDot(target) > 0.5) {
                t.villagerAbility(6, SaldiriTitan.SIPER_HOLD);
            }
        } catch (RuntimeException ignored) {
        }
    }

    // ---------- Tutma ve yeme ----------

    private void handleGrab(ServerLevel sl, KoyluTitan.Settings cfg) {
        grabTicks++;
        if (t instanceof ZirhliTitan z && z.isTossing()) return; // saf titan fırlatma kendi akar
        if (t instanceof SaldiriTitan s && (s.isThrowing() || s.isEating())) return;
        if (t instanceof ZirhliTitan z && (z.isThrowing() || z.isEating())) return;
        if (grabTicks == 20) {
            Entity held = t.grabbed();
            // Sadece yorgun düşmüş, düşmanı olan titan kullanıcısı yenir (gücünü alır); diğerleri fırlatılır
            if (held instanceof LivingEntity l && eatable(l, cfg)) t.aiEat();
            else t.aiThrow();
        } else if (grabTicks > 200) {
            t.releaseGrab();
        }
    }

    /** Zarar verebilecek bir titan (yenik düşmemiş titan kullanıcısı ya da saf titan). */
    private static boolean dangerous(@Nullable LivingEntity e) {
        return e instanceof ShifterTitan st && !st.isDefeated() && !st.isDismounting() || e instanceof PureTitan;
    }

    private boolean eatable(@Nullable LivingEntity l, KoyluTitan.Settings cfg) {
        if (l == null) return false;
        MinecraftServer server = t.getServer();
        if (server == null || Titans.powersOf(server, l.getUUID()).isEmpty()) return false;
        MobEffectInstance weak = l.getEffect(MobEffects.WEAKNESS);
        if (weak == null || weak.getAmplifier() < 4) return false;
        if (Dokunulmaz.blocks(l, t) || KristalUyku.sealed(l)) return false;
        return threats.containsKey(l.getUUID()) || sideWanted(l, cfg);
    }

    private static boolean grabWanted(LivingEntity target) {
        return ShifterTitan.canBeGrabbed(target);
    }

    // ---------- Kör ----------

    private void blind() {
        stop();
        if ((t instanceof SaldiriTitan || t instanceof ZirhliTitan) && !t.isArmed() && !t.isGuardBroken()) {
            t.aiGuard(true);
            guardTicks = 10;
        } else if (guardTicks > 0) {
            guardTicks = Math.max(guardTicks, 2);
        }
        if (--blindTimer <= 0) {
            blindTimer = 30;
            float turned = t.getYRot() + (t.getRandom().nextFloat() - 0.5F) * 120.0F;
            t.setYRot(turned);
            t.yBodyRot = turned;
            t.yHeadRot = turned;
            try {
                if (t instanceof JawTitan) t.villagerAbility(2);
                else if (!t.isTitanAttacking() && !t.attackOnCooldown()) t.triggerAttack();
            } catch (RuntimeException ignored) {
            }
        }
    }

    // ---------- Yardımcılar ----------

    private void setCrouch(boolean on) {
        if (on) {
            if (!t.isTitanCrouching()) t.setFlag(ShifterTitan.CROUCHING, true);
            crouchTicks = 20;
        } else if (crouchTicks > 0 && t.isTitanCrouching() && t instanceof ZirhliTitan && crouchTicks < 15) {
            t.setFlag(ShifterTitan.CROUCHING, false);
            crouchTicks = 0;
        }
    }

    private static boolean small(LivingEntity e) {
        return !(e instanceof ShifterTitan) && !(e instanceof PureTitan);
    }

    private static Vec3 flat(Vec3 v) {
        return new Vec3(v.x, 0.0, v.z);
    }

    private float yawTo(Vec3 p) {
        return (float) (Math.atan2(-(p.x - t.getX()), p.z - t.getZ()) * Mth.RAD_TO_DEG);
    }

    /** Gövdelerin kenarları arası yatay mesafe. */
    private double edgeDistance(LivingEntity e) {
        return Math.max(0.0, flat(e.position().subtract(t.position())).length() - t.getBbWidth() / 2.0 - e.getBbWidth() / 2.0);
    }

    private double frontDot(Entity e) {
        Vec3 to = flat(e.position().subtract(t.position()));
        if (to.lengthSqr() < 1.0E-4) return 1.0;
        double yaw = Math.toRadians(t.getYRot());
        return to.normalize().dot(new Vec3(-Math.sin(yaw), 0.0, Math.cos(yaw)));
    }

    /** a, b'ye dönük mü. */
    private static boolean facing(LivingEntity a, LivingEntity b) {
        Vec3 to = flat(b.position().subtract(a.position()));
        if (to.lengthSqr() < 1.0E-4) return true;
        double yaw = Math.toRadians(a.getYRot());
        return to.normalize().dot(new Vec3(-Math.sin(yaw), 0.0, Math.cos(yaw))) > 0.5;
    }

    private Vec3 frontPoint(double dist) {
        double yaw = Math.toRadians(t.getYRot());
        return t.position().add(-Math.sin(yaw) * (dist + t.getBbWidth() / 2.0), 0.0, Math.cos(yaw) * (dist + t.getBbWidth() / 2.0));
    }

    private int frontCount(KoyluTitan.Settings cfg, double range) {
        int n = 0;
        for (LivingEntity l : near) {
            if (l.getVehicle() instanceof ShifterTitan || !enemy(l, cfg)) continue;
            if (edgeDistance(l) <= range && frontDot(l) > 0.3) n++;
        }
        return n;
    }

    private int aroundCount(KoyluTitan.Settings cfg, double range) {
        int n = 0;
        for (LivingEntity l : near) {
            if (l.getVehicle() instanceof ShifterTitan || !enemy(l, cfg)) continue;
            if (edgeDistance(l) <= range) n++;
        }
        return n;
    }

    /** Etraftaki küçük düşmanlar (Manevra kullananlar dahil). */
    private int smallAroundCount(KoyluTitan.Settings cfg, double range) {
        int n = 0;
        for (LivingEntity l : near) {
            if (!small(l) || l.getVehicle() != null || !enemy(l, cfg)) continue;
            if (edgeDistance(l) <= range) n++;
        }
        return n;
    }

    private boolean smallEnemyNear(KoyluTitan.Settings cfg, double range) {
        return smallAroundCount(cfg, range) > 0;
    }

    private boolean behindEnemy(KoyluTitan.Settings cfg, double range) {
        for (LivingEntity l : near) {
            if (l.getVehicle() instanceof ShifterTitan || !enemy(l, cfg)) continue;
            if (edgeDistance(l) <= range && frontDot(l) < -0.2) return true;
        }
        return false;
    }

    /** İki yandan sarılmış: sağında ve solunda yakın düşman var. */
    private boolean surrounded(KoyluTitan.Settings cfg) {
        double yaw = Math.toRadians(t.getYRot());
        Vec3 right = new Vec3(-Math.cos(yaw), 0.0, -Math.sin(yaw));
        boolean l = false, r = false;
        for (LivingEntity e : near) {
            if (e.getVehicle() instanceof ShifterTitan || !enemy(e, cfg) || edgeDistance(e) > 10.0) continue;
            double side = flat(e.position().subtract(t.position())).dot(right);
            if (side > 1.0) r = true;
            if (side < -1.0) l = true;
        }
        return l && r;
    }

    private boolean pureNear(double range) {
        for (LivingEntity l : near) {
            if (l instanceof PureTitan pt && pt.getVehicle() == null && !TitanToss.isTossed(pt) && pt.distanceTo(t) <= range + t.getBbWidth()) return true;
        }
        return false;
    }

    /**
     * Alanda masum var mı: takip ettiği oyuncu, Kurucu ya da düşman olmayan oyuncu, köylü veya titan.
     * Dokunulmazlar zaten hasar almıyor, onlar sayılmaz.
     */
    private boolean innocent(KoyluTitan.Settings cfg, Vec3 center, double radius) {
        AABB box = new AABB(center, center).inflate(radius, 12.0, radius);
        for (LivingEntity l : near) {
            if (!box.intersects(l.getBoundingBox()) || l instanceof PureTitan) continue;
            if (l.getVehicle() instanceof ShifterTitan) continue; // titanın kendisi sayılır
            if (Dokunulmaz.blocks(l, t)) continue;
            boolean person = l instanceof Player p && !p.isCreative() && !p.isSpectator() || Titans.isVillagerLike(l) || l instanceof ShifterTitan;
            if (!person) continue;
            if (KurucuEmir.isFounder(l) || t.aiFollow != null && l.getUUID().equals(t.aiFollow)) return true;
            if (!enemy(l, cfg)) return true;
        }
        return false;
    }
}
