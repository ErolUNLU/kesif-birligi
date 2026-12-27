package com.kesifbirligi;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.ForgeMod;
import net.minecraftforge.entity.PartEntity;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.core.animation.AnimationController;
import software.bernie.geckolib.core.animation.AnimationState;
import software.bernie.geckolib.core.animation.RawAnimation;
import software.bernie.geckolib.core.object.PlayState;

import javax.annotation.Nullable;
import java.util.HashSet;
import java.util.Set;

/**
 * Çene Titanı (DAoT TestShifterTitanEntity, Porco): küçük ve çok hızlı, 3'lü kombo, saldırırken her tick vurur, eğilemez.
 * Can 400, ense 3 vuruş. Yetenekler (DAoT): 1 atılma, 2 geri tekme, 3 kazma, 4 ense sertleştirme, 5 ısırma.
 * Sağ tık basılıyken havada duvara tutunur, tutunmuşken zıplama duvardan sıçratır.
 */
public class JawTitan extends ShifterTitan {
    private static final RawAnimation IDLE = RawAnimation.begin().thenLoop("idle");
    private static final RawAnimation WALK = RawAnimation.begin().thenLoop("walk");
    private static final RawAnimation RUN = RawAnimation.begin().thenLoop("run");
    private static final RawAnimation IDLE_UPPER = RawAnimation.begin().thenLoop("idle_upper");
    private static final RawAnimation WALK_UPPER = RawAnimation.begin().thenLoop("walk_upper");
    private static final RawAnimation RUN_UPPER = RawAnimation.begin().thenLoop("run_upper");
    private static final RawAnimation JUMP = RawAnimation.begin().thenPlayAndHold("jump");
    private static final RawAnimation FALL = RawAnimation.begin().thenLoop("fall");
    private static final RawAnimation HANG = RawAnimation.begin().thenLoop("hang");
    private static final RawAnimation LEFT_HANG = RawAnimation.begin().thenLoop("left_hang");
    private static final RawAnimation RIGHT_HANG = RawAnimation.begin().thenLoop("right_hang");
    private static final RawAnimation HANG_JUMP = RawAnimation.begin().thenPlayAndHold("hang_jump");
    private static final RawAnimation DISMOUNT = RawAnimation.begin().thenLoop("dismount");
    private static final RawAnimation ATTACK1 = RawAnimation.begin().thenPlayAndHold("attack1");
    private static final RawAnimation ATTACK2 = RawAnimation.begin().thenPlayAndHold("attack2");
    private static final RawAnimation ATTACK3 = RawAnimation.begin().thenPlayAndHold("attack3");
    private static final RawAnimation POUNCE1 = RawAnimation.begin().thenPlayAndHold("pounce1");
    private static final RawAnimation POUNCE2 = RawAnimation.begin().thenPlayAndHold("pounce2");
    private static final RawAnimation KICKBACK_ANIM = RawAnimation.begin().thenPlayAndHold("kickback");
    private static final RawAnimation BARRAGE_ANIM = RawAnimation.begin().thenLoop("barrage");
    private static final RawAnimation CHOMP_ANIM = RawAnimation.begin().thenPlayAndHold("chomp");
    private static final RawAnimation SHIFT = RawAnimation.begin().thenPlayAndHold("Transform");
    private static final RawAnimation DEATH = RawAnimation.begin().thenPlayAndHold("Death");

    private static final EntityDataAccessor<Boolean> LATCHED = SynchedEntityData.defineId(JawTitan.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Float> LATCH_NX = SynchedEntityData.defineId(JawTitan.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> LATCH_NZ = SynchedEntityData.defineId(JawTitan.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Boolean> HANG_JUMPING = SynchedEntityData.defineId(JawTitan.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Integer> POUNCE_CD = SynchedEntityData.defineId(JawTitan.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> KICKBACK_CD = SynchedEntityData.defineId(JawTitan.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> BARRAGE_CD = SynchedEntityData.defineId(JawTitan.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> CHOMP_CD = SynchedEntityData.defineId(JawTitan.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> CHOMPING = SynchedEntityData.defineId(JawTitan.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> NAPE_HARDENED = SynchedEntityData.defineId(JawTitan.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Integer> VARIANT = SynchedEntityData.defineId(JawTitan.class, EntityDataSerializers.INT);

    /**
     * DAoT Çene varyantları: 0 Porco, 1 Marcel, 2 Antik, 3 Ymir, 4 Wildmutt (Spring DAoT, sadece komut ve panelden); oyuncu etiketiyle
     * tutulur (Porco'nun etiketi yok).
     */
    public static final String[] VARIANT_IDS = {"porco", "marcel", "antik", "ymir", "wildmutt"};
    public static final String[] VARIANT_NAMES = {"Porco", "Marcel", "Antik", "Ymir", "Yaban Köpek"};
    private static final String[] VARIANT_MODELS = {"jaw_porco", "jaw_marcel", "jaw_ancient", "jaw_ymir", "jaw_wildmutt"};
    private static final String[] VARIANT_TAGS = {null, "jaw_variant_marcel", "jaw_variant_ancient", "jaw_variant_ymir", "jaw_variant_wildmutt"};
    /** Rastgele çıkan varyantlar (Wildmutt hariç; Wildmutt sadece komut ve panelden). */
    public static final int NORMAL_VARIANTS = 4;
    /** Her varyantın ense, göz ve ağız kemik merkezleri (geo, piksel). */
    private static final double[][][] VARIANT_BONES = {
            {{0.3249, 145.62934, 13.18201}, {0.3249, 159.62934, -11.81799}, {0.3249, 151.62934, -6.81799}},
            {{0.3249, 145.62934, 15.18201}, {0.3249, 159.62934, -15.81799}, {0.3249, 150.62934, -8.81799}},
            {{0.3249, 145.62934, 15.18201}, {0.3249, 166.62934, -13.81799}, {0.3249, 155.62934, -8.81799}},
            {{1.58955, 119.96685, 16.68503}, {-0.01045, 138.96685, -22.31497}, {-0.01045, 123.96685, -18.31497}},
            {{0.0, 122.32947, 20.40474}, {0.0, 135.32947, -8.59526}, {0.0, 127.32947, -6.6}}};

    /** Saldırı numaraları (DAoT). */
    public static final int POUNCE_1 = 11, POUNCE_2 = 12, KICKBACK = 13, BARRAGE = 14;
    /** DAoT ModConfig attackTitanKickDamage. */
    private static final int POUNCE_TICKS = 25, POUNCE_IMPACT_TICK = Math.round(22.5F), POUNCE_MIN_AIR_TICKS = 4;
    private static final int KICKBACK_TICKS = 14, KICKBACK_IMPACT_TICK = 10;
    private static final int BARRAGE_TICKS = 60;
    private static final int CHOMP_TICKS = 18, CHOMP_IMPACT_TICK = 9;
    private static final double POUNCE_TARGET_MAX_DIST = 80.0;
    public static final String HARDENING_TAG = "has_hardening";

    private double anchorX, anchorY, anchorZ;
    private boolean latchRequested;
    private int hangJumpRelatchCooldown, hangJumpTicks;
    private boolean hangJumpBoost;
    private int pounceAnimTicks, kickbackAnimTicks, barrageTicksLeft, barrageCycleTick, barrageCrashCooldown, chompAnimTicks;
    private boolean pounceImpactDone, pounceBoost, pounceWasAirborne, pounceSecondVariant, kickbackImpactDone, chompBitten;
    private double pounceSolvedH, pounceSolvedV;
    private int pounceClientBoostTicks;
    private int pounceFlightTarget = -1, pendingPounceTarget = -1, pendingPounceTick;
    private final Set<java.util.UUID> barrageHits = new HashSet<>();

    public JawTitan(EntityType<? extends Monster> type, Level level) {
        super(type, level);
    }

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        entityData.define(LATCHED, false);
        entityData.define(LATCH_NX, 0.0F);
        entityData.define(LATCH_NZ, 0.0F);
        entityData.define(HANG_JUMPING, false);
        entityData.define(POUNCE_CD, 0);
        entityData.define(KICKBACK_CD, 0);
        entityData.define(BARRAGE_CD, 0);
        entityData.define(CHOMP_CD, 0);
        entityData.define(CHOMPING, false);
        entityData.define(NAPE_HARDENED, false);
        entityData.define(VARIANT, 0);
    }

    // ---------- Varyant (DAoT getJawVariant / assignRandomVariant) ----------

    public int variant() {
        return Mth.clamp(entityData.get(VARIANT), 0, VARIANT_IDS.length - 1);
    }

    public void setVariant(int variant) {
        entityData.set(VARIANT, Mth.clamp(variant, 0, VARIANT_IDS.length - 1));
    }

    public static int variantOf(Entity e) {
        for (int i = VARIANT_TAGS.length - 1; i >= 1; i--) {
            if (e.getTags().contains(VARIANT_TAGS[i])) return i;
        }
        return 0;
    }

    public static void setVariantTag(Entity e, int variant) {
        for (String tag : VARIANT_TAGS) {
            if (tag != null) e.removeTag(tag);
        }
        if (variant > 0 && variant < VARIANT_TAGS.length) e.addTag(VARIANT_TAGS[variant]);
    }

    /** Çene gücü geçince rastgele bir varyant seçer (yenen birinden geçtiyse onunkini hariç tutar). */
    public static String assignRandomVariant(Entity e, int exclude) {
        java.util.List<Integer> pool = new java.util.ArrayList<>();
        for (int i = 0; i < NORMAL_VARIANTS; i++) {
            if (i != exclude) pool.add(i);
        }
        int chosen = pool.get(e.level().random.nextInt(pool.size()));
        setVariantTag(e, chosen);
        return VARIANT_NAMES[chosen];
    }

    private Vec3 bone(int which) {
        double[] b = VARIANT_BONES[variant()][which];
        return new Vec3(-b[0] / 16.0, b[1] / 16.0, b[2] / 16.0);
    }

    @Override
    public String titanName() {
        return "Çene Titanı";
    }

    @Override
    public String modelName() {
        return VARIANT_MODELS[variant()];
    }

    @Override
    public float visualHeight() {
        return 12.0F;
    }

    @Override
    public float cameraHeight() {
        return variant() == 2 ? 18.0F : 15.0F;
    }

    @Override
    protected double configHealth() {
        return KbConfig.d(KbConfig.HP_CENE);
    }

    @Override
    protected int napeHits() {
        return 3;
    }

    @Override
    protected double walkSpeed() {
        return 0.25875;
    }

    @Override
    protected double runSpeed() {
        return 1.46625;
    }

    @Override
    protected double speedLerp() {
        return 0.20125;
    }

    @Override
    protected int comboCount() {
        return 3;
    }

    @Override
    protected int attackTicks(int attack) {
        return switch (attack) {
            case 1 -> 20;
            case 2 -> 18;
            default -> 20;
        };
    }

    @Override
    protected int attackEffectTick(int attack) {
        return attack == 1 ? 7 : attack == 3 ? 14 : 6;
    }

    @Override
    protected float damageMultiplier() {
        return 2.0F;
    }

    @Override
    protected float titanMultiplier() {
        return 0.75F;
    }

    @Override
    protected double reachScale() {
        return 0.36666666666666664;
    }

    @Override
    protected boolean canCrouch() {
        return false;
    }

    @Override
    protected double riderHeight(boolean dismounting) {
        // DAoT: içeride gövdenin içinde (4,4), çıkışta belden yukarısı enseden dışarıda (2,15)
        return dismounting ? 2.15 : 4.4;
    }

    @Override
    protected double riderForward(boolean dismounting) {
        return dismounting ? -0.1 : 0.4;
    }

    @Override
    protected Vec3 napeModel() {
        return bone(0);
    }

    @Override
    protected Vec3 eyeModel() {
        return bone(1);
    }

    @Override
    protected Vec3 mouthModel() {
        return bone(2);
    }

    @Override
    protected int stompInterval(boolean running) {
        return running ? 12 : 15;
    }

    @Override
    protected boolean continuousDamage() {
        return true;
    }

    @Override
    protected boolean isAbilityAttack(int num) {
        return num >= POUNCE_1 && num <= BARRAGE;
    }

    @Override
    protected boolean fullBodyAttack(int num) {
        return isPounce(num) || num == KICKBACK;
    }

    // ---------- Durum ----------

    public static boolean isPounce(int num) {
        return num == POUNCE_1 || num == POUNCE_2;
    }

    public boolean isLatched() {
        return entityData.get(LATCHED);
    }

    public boolean isHangJumping() {
        return entityData.get(HANG_JUMPING);
    }

    public boolean isChomping() {
        return entityData.get(CHOMPING);
    }

    public boolean isBarraging() {
        return isTitanAttacking() && attackNumber() == BARRAGE;
    }

    @Override
    public boolean napeHardened() {
        return entityData.get(NAPE_HARDENED);
    }

    public int pounceCooldown() {
        return entityData.get(POUNCE_CD);
    }

    public int kickbackCooldown() {
        return entityData.get(KICKBACK_CD);
    }

    public int barrageCooldown() {
        return entityData.get(BARRAGE_CD);
    }

    public int chompCooldown() {
        return entityData.get(CHOMP_CD);
    }

    @Override
    protected boolean holdInPlace() {
        return isLatched();
    }

    private boolean busy() {
        return isTransforming() || isDismounting() || isDefeated();
    }

    // ---------- Yetenekler (DAoT triggerAbility) ----------

    @Override
    public void ability(ServerPlayer player, int slot, int target) {
        if (level().isClientSide() || isDefeated()) return;
        switch (slot) {
            case 1 -> {
                if (target != -1) {
                    pendingPounceTarget = target;
                    pendingPounceTick = tickCount;
                }
                startPounce();
            }
            case 2 -> startKickback();
            case 3 -> toggleBarrage();
            case 4 -> toggleNapeHardening(player);
            case 5 -> chompOrRelease();
            default -> {
            }
        }
    }

    private boolean canStartPounce() {
        return !busy() && !isTitanAttacking() && pounceCooldown() <= 0 && !isLatched();
    }

    // ---- 1: Atılma ----

    private void startPounce() {
        if (!canStartPounce()) return;
        pounceSecondVariant = !pounceSecondVariant;
        startAbilityAttack(pounceSecondVariant ? POUNCE_2 : POUNCE_1);
        pounceAnimTicks = POUNCE_TICKS;
        pounceImpactDone = false;
        pounceWasAirborne = false;
        entityData.set(POUNCE_CD, cdPounce());
        Vec3 aim = consumePounceAim();
        pounceBoost = true;
        startJumpArc(aim.x, aim.z);
        level().playSound(null, getX(), getY(), getZ(), SoundEvents.RAVAGER_ROAR, SoundSource.HOSTILE, 1.5F, 1.5F);
    }

    /** Hedefin nişan noktası: titanlarda ense (DAoT kilidi enseye alır), diğerlerinde gövdenin ortası. */
    public static Vec3 aimPoint(Entity e) {
        if (e instanceof PureTitan pure) return pure.napePos().add(0.0, 0.5, 0.0);
        if (e instanceof ShifterTitan st) return st.nape.position().add(0.0, st.nape.getBbHeight() * 0.5, 0.0);
        return e.position().add(0.0, e.getBbHeight() * 0.5, 0.0);
    }

    private Vec3 consumePounceAim() {
        int id = pendingPounceTarget;
        int stamped = pendingPounceTick;
        pendingPounceTarget = -1;
        pounceSolvedH = 0.0;
        pounceSolvedV = 0.0;
        pounceFlightTarget = -1;
        float yawRad = getYRot() * Mth.DEG_TO_RAD;
        Vec3 facing = new Vec3(-Mth.sin(yawRad), 0.0, Mth.cos(yawRad));
        if (id == -1 || tickCount - stamped > 10) return facing;
        Entity target = level().getEntity(id);
        if (target == null || !target.isAlive() || target == this || target.getVehicle() == this
                || target.distanceTo(this) > POUNCE_TARGET_MAX_DIST) return facing;
        Vec3 to = aimPoint(target).subtract(position().add(0.0, getBbHeight() * 0.5, 0.0));
        Vec3 flat = new Vec3(to.x, 0.0, to.z);
        if (flat.lengthSqr() < 0.01) return facing;
        flat = flat.normalize();
        float aimYaw = (float) (Math.atan2(flat.z, flat.x) * Mth.RAD_TO_DEG) - 90.0F;
        setYRot(aimYaw);
        yBodyRot = aimYaw;
        setYHeadRot(aimYaw);
        solvePounceArc(to.horizontalDistance(), to.y);
        pounceFlightTarget = id;
        return flat;
    }

    /**
     * DAoT solvePounceArc: hedefe inecek yayı bulur.
     */
    private void solvePounceArc(double horizontalDist, double verticalDelta) {
        double gravity = getAttributeValue(ForgeMod.ENTITY_GRAVITY.get());
        if (gravity <= 1.0E-4 || horizontalDist < 0.5) return;
        int budget = (int) Math.min(40L, Math.max(8L, Math.round(8.0 + horizontalDist * 0.35)));
        for (double vy = 6.0; vy >= 0.8; vy -= 0.1) {
            int flight = simulateArcTicks(vy, gravity, verticalDelta);
            if (flight < 5 || flight > budget) continue;
            double reach = horizontalDragReach(flight);
            if (reach < 1.0E-4) continue;
            double vx = horizontalDist / reach;
            if (vx > 10.0) continue;
            pounceSolvedH = vx;
            pounceSolvedV = vy;
            return;
        }
        pounceSolvedH = 10.0;
        pounceSolvedV = 6.0;
    }

    private static int simulateArcTicks(double vy, double gravity, double targetY) {
        double y = 0.0, v = vy;
        for (int t = 1; t <= 40; t++) {
            v = (v - gravity) * 0.98;
            y += v;
            if (v < 0.0 && y <= targetY) return t;
        }
        return -1;
    }

    private static double horizontalDragReach(int ticks) {
        double sum = 0.0, factor = 1.0;
        for (int t = 1; t <= ticks; t++) {
            factor *= 0.91;
            sum += factor;
        }
        return sum;
    }

    /** İstemci (sürenin ekranında): yayı hemen başlatır, fizik burada (DAoT startPounceLeapClient). */
    public void startPounceLeapClient(double dirX, double dirZ, int lockedTarget) {
        if (!level().isClientSide() || !canStartPounce()) return;
        pounceSolvedH = 0.0;
        pounceSolvedV = 0.0;
        Entity target = lockedTarget == -1 ? null : level().getEntity(lockedTarget);
        if (target != null && target.isAlive() && target.distanceTo(this) <= POUNCE_TARGET_MAX_DIST) {
            Vec3 to = aimPoint(target).subtract(position().add(0.0, getBbHeight() * 0.5, 0.0));
            solvePounceArc(to.horizontalDistance(), to.y);
        }
        if (dirX * dirX + dirZ * dirZ > 1.0E-4) {
            float aimYaw = (float) (Math.atan2(dirZ, dirX) * Mth.RAD_TO_DEG) - 90.0F;
            setYRot(aimYaw);
            yBodyRot = aimYaw;
            setYHeadRot(aimYaw);
        }
        pounceBoost = true;
        pounceClientBoostTicks = 35;
        startJumpArc(dirX, dirZ);
    }

    @Override
    protected float jumpVertical() {
        if (pounceBoost && pounceSolvedV > 0.0) return (float) pounceSolvedV;
        if (pounceBoost) return super.jumpVertical() * 1.3F;
        return hangJumpBoost ? super.jumpVertical() * 1.5F : super.jumpVertical();
    }

    @Override
    protected float jumpHorizontal() {
        if (pounceBoost && pounceSolvedH > 0.0) return (float) pounceSolvedH;
        if (pounceBoost) return super.jumpHorizontal() * 2.6F;
        return hangJumpBoost ? super.jumpHorizontal() * 1.5F : super.jumpHorizontal();
    }

    private boolean pounceConnectedMidair() {
        if (POUNCE_TICKS - pounceAnimTicks < POUNCE_MIN_AIR_TICKS || !pounceWasAirborne) return false;
        if (horizontalCollision || onGround()) return true;
        for (LivingEntity e : level().getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(1.5))) {
            if (e != this && !isOwn(e)) return true;
        }
        return false;
    }

    private boolean pounceReachedTarget() {
        if (pounceFlightTarget == -1) return false;
        Entity target = level().getEntity(pounceFlightTarget);
        if (target == null || !target.isAlive()) {
            pounceFlightTarget = -1;
            return false;
        }
        boolean titan = target instanceof PureTitan || target instanceof ShifterTitan;
        Vec3 aim = aimPoint(target);
        double size = titan ? 2.0 : target.getBbWidth();
        AABB box = (titan ? AABB.ofSize(aim, size, size, size) : target.getBoundingBox()).inflate(getBbWidth() * 0.5);
        Vec3 now = position(), before = new Vec3(xo, yo, zo);
        if (box.contains(now) || box.clip(before, now).isPresent()) return true;
        double reach = 2.5 + getBbWidth() * 0.5 + size * 0.5;
        Vec3 point = titan ? aim : target.position();
        return now.distanceToSqr(point) <= reach * reach;
    }

    /** DAoT performPounceImpact: 7 blok içinde büyük hasar ve savrulma, saf titanların ensesi kopar, önde çukur. */
    private void performPounceImpact() {
        float yawRad = getYRot() * Mth.DEG_TO_RAD;
        double fx = -Mth.sin(yawRad), fz = Mth.cos(yawRad);
        float damage = KbConfig.f(KbConfig.KICK_CENE) * 6.0F;
        AABB area = getBoundingBox().inflate(7.0);
        Set<PureTitan> killed = new HashSet<>();
        for (LivingEntity target : level().getEntitiesOfClass(LivingEntity.class, area)) {
            if (target == this || isOwn(target)) continue;
            if (!clearPath(target)) continue; // arada blok varsa değmez
            if (target instanceof PureTitan pure) {
                if (killed.add(pure)) pure.napeKill(this);
                continue;
            }
            // Titanlara 40, oyunculara en çok 8, diğer canlılara tam hasar
            target.hurt(damageSources().mobAttack(this), target instanceof ShifterTitan ? 40.0F : target instanceof Player ? Math.min(8.0F, damage) : damage);
            Vec3 away = target.position().subtract(position());
            double len = away.length();
            double kx = len > 0.01 ? away.x / len : fx, kz = len > 0.01 ? away.z / len : fz;
            target.setDeltaMovement(target.getDeltaMovement().add(kx * 1.1, 0.55, kz * 1.1));
            target.hurtMarked = true;
        }
        // DAoT oneTapPureTitanNapesInReach: gövdesi uzakta olsa da ensesi menzildeyse
        for (PureTitan pure : level().getEntitiesOfClass(PureTitan.class, area.inflate(16.0))) {
            if (!killed.contains(pure) && pure.isAlive() && pure.napeWithin(area)) {
                killed.add(pure);
                pure.napeKill(this);
            }
        }
        carveCrater(3.0, 4, 2);
        impactCrashSound();
        impactShake(1.3F);
        drainStamina(15.0F);
    }

    // ---- 2: Geri tekme ----

    private void startKickback() {
        if (busy() || isTitanAttacking() || kickbackCooldown() > 0 || isLatched()) return;
        startAbilityAttack(KICKBACK);
        kickbackAnimTicks = KICKBACK_TICKS;
        kickbackImpactDone = false;
        entityData.set(KICKBACK_CD, cdKickback());
    }

    /** DAoT performKickbackImpact: arkasındakilere (ya da dibindekilere) tekme, arkada çukur. */
    private void performKickbackImpact() {
        float yawRad = getYRot() * Mth.DEG_TO_RAD;
        double rearX = Mth.sin(yawRad), rearZ = -Mth.cos(yawRad);
        float damage = KbConfig.f(KbConfig.KICK_CENE) * 4.0F;
        for (LivingEntity target : level().getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(6.0))) {
            if (target == this || isOwn(target)) continue;
            Vec3 to = target.position().subtract(position());
            double h = to.horizontalDistance();
            boolean close = h < getBbWidth();
            double dot = h > 0.5 ? new Vec3(to.x, 0.0, to.z).normalize().dot(new Vec3(rearX, 0.0, rearZ)) : 1.0;
            if (!close && dot <= 0.2) continue;
            if (!clearPath(target)) continue; // arada blok varsa değmez
            Vec3 dir = new Vec3(to.x, 0.0, to.z);
            dir = dir.lengthSqr() < 0.01 ? new Vec3(rearX, 0.0, rearZ) : dir.normalize();
            Vec3 knock = dir.scale(2.2).add(0.0, 0.8, 0.0);
            if (target instanceof PureTitan pure) {
                pure.kickedByShifter(this, knock);
                continue;
            }
            target.hurt(damageSources().mobAttack(this), target instanceof ShifterTitan ? 25.0F : target instanceof Player ? Math.min(8.0F, damage) : damage);
            target.setDeltaMovement(knock);
            target.hurtMarked = true;
        }
        carveCrater(-3.0, 3, 2);
        impactCrashSound();
        impactShake(1.1F);
        drainStamina(15.0F);
    }

    // ---- 3: Kazma (yumruk yağmuru) ----

    private void toggleBarrage() {
        if (busy()) return;
        if (isBarraging()) {
            endBarrage();
            return;
        }
        if (isTitanAttacking() || barrageCooldown() > 0) return;
        startAbilityAttack(BARRAGE);
        barrageTicksLeft = BARRAGE_TICKS;
        barrageCycleTick = 0;
    }

    private void endBarrage() {
        barrageTicksLeft = 0;
        barrageCycleTick = 0;
        endAbilityAttack();
        entityData.set(BARRAGE_CD, cdBarrage());
    }

    /** DAoT barrageBore: önünde 3 blok yarıçaplı, 7 blok yüksek oyuk açar; aşağı bakıyorsan bir kat aşağı da kazar. */
    private boolean barrageBore() {
        if (!(level() instanceof ServerLevel sl) || !griefing()) return false;
        float yawRad = getYRot() * Mth.DEG_TO_RAD;
        double fx = -Mth.sin(yawRad), fz = Mth.cos(yawRad);
        double cx = getX() + fx * 2.5, cz = getZ() + fz * 2.5;
        int baseY = Mth.floor(getY());
        LivingEntity rider = getControllingPassenger();
        boolean down = rider == null || rider.getXRot() >= 15.0F;
        boolean sound = false, broke = false;
        int r = 3;
        for (int dx = -r; dx <= r; dx++) {
            for (int dy = down ? -1 : 0; dy <= 7; dy++) {
                for (int dz = -r; dz <= r; dz++) {
                    if (dx * dx + dz * dz > r * r) continue;
                    BlockPos pos = new BlockPos(Mth.floor(cx) + dx, baseY + dy, Mth.floor(cz) + dz);
                    BlockState st = sl.getBlockState(pos);
                    if (skipDebris(pos, st)) continue;
                    if (!sound) {
                        sl.playSound(null, pos, st.getSoundType().getBreakSound(), SoundSource.BLOCKS, 2.0F, 0.5F);
                        sound = true;
                    }
                    broke = true;
                    if (random.nextFloat() < 0.2F) {
                        flingCraterDebris(sl, pos, st, fx, fz);
                        continue;
                    }
                    sl.removeBlock(pos, false);
                }
            }
        }
        if (broke && barrageCrashCooldown <= 0) {
            impactCrashSound();
            barrageCrashCooldown = 8;
        }
        return broke;
    }

    // ---- 4: Ense sertleştirme ----

    private void toggleNapeHardening(ServerPlayer rider) {
        if (busy()) return;
        if (rider != null ? !isShifter(rider) : !isVillagerTitan()) return;
        boolean on = !napeHardened();
        if (on && !(rider != null ? Titans.hasHardening(rider) : villagerHardening())) {
            if (rider != null) rider.sendSystemMessage(Component.literal("§cBu yetenek için önce Zırh İksiri içmelisin."));
            return;
        }
        entityData.set(NAPE_HARDENED, on);
        level().playSound(null, getX(), getY() + 3.0, getZ(), SoundEvents.TURTLE_EGG_BREAK, SoundSource.HOSTILE, 4.0F, 0.5F);
        drainStamina(5.0F);
    }

    // ---- 5: Isırma ----

    private void chompOrRelease() {
        if (busy()) return;
        if (isGrabbing()) {
            releaseGrab();
            return;
        }
        if (isChomping() || isTitanAttacking() || chompCooldown() > 0) return;
        entityData.set(CHOMPING, true);
        chompAnimTicks = CHOMP_TICKS;
        chompBitten = false;
        entityData.set(CHOMP_CD, cdChomp());
    }

    /** DAoT chompBite: önündeki en yakını ısırır; titansa hasar (şifter 15, saf titan bir vuruş), değilse ağzına alır. */
    private void chompBite() {
        if (isGrabbing()) return;
        float yawRad = getYRot() * Mth.DEG_TO_RAD;
        double fx = -Mth.sin(yawRad), fz = Mth.cos(yawRad);
        Entity best = null;
        double bestForward = Double.MAX_VALUE;
        for (Entity e : level().getEntities(this, getBoundingBox().inflate(6.0, 3.0, 6.0))) {
            if (isOwn(e) || e instanceof PartEntity<?>) continue;
            boolean titan = e instanceof PureTitan || e instanceof ShifterTitan;
            if (!titan && !canBeGrabbed(e) || protectsCommander(e)) continue;
            if (!e.isAlive()) continue;
            double dx = e.getX() - getX(), dz = e.getZ() - getZ();
            double forward = dx * fx + dz * fz;
            if (forward < 0.0 || forward > 6.0 || Math.abs(dx * fz - dz * fx) > 3.0 || forward >= bestForward) continue;
            if (!clearPath(e)) continue; // arada blok varsa değmez
            best = e;
            bestForward = forward;
        }
        if (best == null) return;
        if (best instanceof ShifterTitan) {
            best.hurt(damageSources().mobAttack(this), 25.0F);
        } else if (best instanceof PureTitan pure) {
            pure.hitByShifter(this, false);
        } else {
            grab(best);
        }
    }

    @Override
    protected void aiGrab() {
        if (!isGrabbing()) chompOrRelease();
    }

    /** Ağzındakini yer (Shift + sol tık); 5 ile yemeden bırakır. */
    @Override
    protected void eatHeld() {
        if (busy() || isChomping() || !(grabbed() instanceof LivingEntity held)) return;
        entityData.set(CHOMPING, true);
        chompAnimTicks = CHOMP_TICKS;
        chompBitten = true; // ısırma anındaki yeni hedef aramasını atlar
        level().playSound(null, getX(), getY() + 3.0, getZ(), SoundEvents.PLAYER_ATTACK_CRIT, SoundSource.HOSTILE, 4.0F, 0.4F);
        Titans.eat(this, held, 30.0F);
        if (!held.isAlive()) releaseGrab();
    }

    /** Kendi binicisi, ağzındaki ya da kendi vuruş kutuları. */
    private boolean isOwn(Entity e) {
        return isShifter(e) || e.getVehicle() == this || (e instanceof PartEntity<?> part && part.getParent() == this);
    }

    @Override
    public double napeSteamLift() {
        return 1.0;
    }

    @Override
    public String markType() {
        return "jaw";
    }

    /** DAoT: Çene yere inince iniş duruşuna geçmez ve şok dalgası yapmaz. */
    @Override
    protected boolean usesLandingImpact() {
        return false;
    }

    // ---- Çukur (DAoT carveCrater) ----

    private void carveCrater(double offsetAlongFacing, int radius, int depth) {
        if (!(level() instanceof ServerLevel sl) || !griefing()) return;
        float yawRad = getYRot() * Mth.DEG_TO_RAD;
        double cx = getX() - Mth.sin(yawRad) * offsetAlongFacing, cz = getZ() + Mth.cos(yawRad) * offsetAlongFacing;
        int groundY = Mth.floor(getY());
        boolean sound = false;
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                if (dx * dx + dz * dz > radius * radius) continue;
                for (int dy = 0; dy >= -depth; dy--) {
                    BlockPos pos = new BlockPos(Mth.floor(cx) + dx, groundY + dy, Mth.floor(cz) + dz);
                    BlockState st = sl.getBlockState(pos);
                    if (skipDebris(pos, st)) continue;
                    if (!sound) {
                        sl.playSound(null, pos, st.getSoundType().getBreakSound(), SoundSource.BLOCKS, 2.0F, 0.5F);
                        sound = true;
                    }
                    if (random.nextFloat() < 0.25F) {
                        flingCraterDebris(sl, pos, st, -Mth.sin(yawRad), Mth.cos(yawRad));
                        continue;
                    }
                    sl.removeBlock(pos, false);
                }
            }
        }
    }

    /** DAoT flingCraterDebris: çukurdan sökülen blok havalanır, düştüğü yerde yeniden blok olur. */
    private void flingCraterDebris(ServerLevel sl, BlockPos pos, BlockState st, double fx, double fz) {
        sl.removeBlock(pos, false);
        double vx = fx * (0.4 + random.nextDouble() * 0.6) + (random.nextDouble() - 0.5) * 0.5;
        double vy = 0.45 + random.nextDouble() * 0.7;
        double vz = fz * (0.4 + random.nextDouble() * 0.6) + (random.nextDouble() - 0.5) * 0.5;
        CosmeticDebris.fling(sl, pos, st, vx, vy, vz, 1, false);
    }

    // ---------- Duvara tutunma (DAoT latch) ----------

    @Override
    protected void useInput(boolean down) {
        latchRequested = down;
        if (!down) unlatch();
    }

    private void unlatch() {
        if (isLatched()) {
            entityData.set(LATCHED, false);
            setNoGravity(false);
        }
    }

    private void tryLatch() {
        if (onGround()) return;
        AABB bb = getBoundingBox();
        float yawRad = getYRot() * Mth.DEG_TO_RAD;
        double fx = -Mth.sin(yawRad), fz = Mth.cos(yawRad);
        int[][] dirs = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
        int best = -1;
        double bestScore = -2.0;
        for (int i = 0; i < 4; i++) {
            if (!hasWall(bb, dirs[i][0], dirs[i][1])) continue;
            double align = dirs[i][0] * fx + dirs[i][1] * fz;
            if (align > bestScore) {
                bestScore = align;
                best = i;
            }
        }
        if (best < 0) return;
        entityData.set(LATCH_NX, (float) -dirs[best][0]);
        entityData.set(LATCH_NZ, (float) -dirs[best][1]);
        entityData.set(LATCHED, true);
        anchorX = getX();
        anchorY = getY();
        anchorZ = getZ();
        setDeltaMovement(Vec3.ZERO);
        setFlag(FALLING, false);
        fallDistance = 0.0F;
        setNoGravity(true);
    }

    private boolean hasWall(AABB bb, int dx, int dz) {
        double minX = bb.minX, maxX = bb.maxX, minZ = bb.minZ, maxZ = bb.maxZ;
        if (dx > 0) {
            minX = bb.maxX;
            maxX = bb.maxX + 1.2;
        } else if (dx < 0) {
            minX = bb.minX - 1.2;
            maxX = bb.minX;
        }
        if (dz > 0) {
            minZ = bb.maxZ;
            maxZ = bb.maxZ + 1.2;
        } else if (dz < 0) {
            minZ = bb.minZ - 1.2;
            maxZ = bb.minZ;
        }
        double yBot = bb.minY + 2.0, yTop = bb.minY + 4.5;
        for (int bx = Mth.floor(minX); bx < Mth.ceil(maxX); bx++) {
            for (int bz = Mth.floor(minZ); bz < Mth.ceil(maxZ); bz++) {
                for (int by = Mth.floor(yBot); by < Mth.ceil(yTop); by++) {
                    BlockPos pos = new BlockPos(bx, by, bz);
                    if (level().getBlockState(pos).isRedstoneConductor(level(), pos)) return true;
                }
            }
        }
        return false;
    }

    /** Tutunmuşken zıplama: duvardan baktığın yöne sıçrar (DAoT doHangJump). */
    @Override
    public void triggerJump(Player player) {
        if (isLatched()) {
            // İstemci de hemen bırakır (sunucunun onayını beklemeden fizik başlasın)
            unlatch();
            hangJumpRelatchCooldown = 10;
            float yawRad = player.getYRot() * Mth.DEG_TO_RAD;
            hangJumpBoost = true;
            startJumpArc(-Mth.sin(yawRad), Mth.cos(yawRad));
            if (!level().isClientSide()) entityData.set(HANG_JUMPING, true);
            hangJumpTicks = 30;
            fallDistance = 0.0F;
            return;
        }
        super.triggerJump(player);
    }

    // ---------- Tik ----------

    @Override
    protected void tickAbilities() {
        boolean attacking = isTitanAttacking();
        int num = attackNumber();
        tickDown(POUNCE_CD);
        tickDown(CHOMP_CD);
        tickDown(BARRAGE_CD);
        tickDown(KICKBACK_CD);

        if (attacking && isPounce(num)) {
            pounceAnimTicks--;
            if (!onGround()) pounceWasAirborne = true;
            boolean keyframe = POUNCE_TICKS - pounceAnimTicks >= POUNCE_IMPACT_TICK;
            if (!pounceImpactDone && (pounceReachedTarget() || keyframe || pounceConnectedMidair())) {
                pounceImpactDone = true;
                performPounceImpact();
            }
            if (pounceAnimTicks <= 0) {
                endAbilityAttack();
                pounceBoost = false;
                pounceSolvedH = 0.0;
                pounceSolvedV = 0.0;
                pounceFlightTarget = -1;
            }
        }
        if (isChomping()) {
            chompAnimTicks--;
            if (!chompBitten && CHOMP_TICKS - chompAnimTicks >= CHOMP_IMPACT_TICK) {
                chompBitten = true;
                chompBite();
            }
            if (chompAnimTicks <= 0) {
                entityData.set(CHOMPING, false);
                chompAnimTicks = 0;
            }
        }
        if (attacking && num == BARRAGE) {
            barrageTicksLeft--;
            if (barrageCrashCooldown > 0) barrageCrashCooldown--;
            int cycle = barrageCycleTick % 10;
            if (cycle == 3 || cycle == 6) {
                barrageHits.clear();
                applyAttackDamage(barrageHits);
                playAttackImpactSound();
                boolean tore = barrageBore();
                impactShake(tore ? 0.6F : 0.35F);
            }
            barrageCycleTick++;
            if (barrageTicksLeft <= 0) endBarrage();
        }
        if (attacking && num == KICKBACK) {
            kickbackAnimTicks--;
            if (!kickbackImpactDone && KICKBACK_TICKS - kickbackAnimTicks >= KICKBACK_IMPACT_TICK) {
                kickbackImpactDone = true;
                performKickbackImpact();
            }
            if (kickbackAnimTicks <= 0) endAbilityAttack();
        }
        if (pounceBoost && !isTitanAttacking()) pounceBoost = false;
        if (hangJumpRelatchCooldown > 0) hangJumpRelatchCooldown--;
        if (isLatched() && isDismounting()) {
            unlatch();
            latchRequested = false;
        }
        if (latchRequested && !isLatched() && !onGround() && hangJumpRelatchCooldown == 0 && !busy()) tryLatch();
        if (isLatched()) {
            setPos(anchorX, anchorY, anchorZ);
            setDeltaMovement(Vec3.ZERO);
            fallDistance = 0.0F;
            if (getControllingPassenger() == null) {
                unlatch();
                latchRequested = false;
            }
        }
        if (isHangJumping()) {
            hangJumpTicks--;
            if (hangJumpTicks <= 0 || onGround() || isLatched()) {
                entityData.set(HANG_JUMPING, false);
                hangJumpTicks = 0;
                hangJumpBoost = false;
            }
        }
        if (isDefeated() && napeHardened()) entityData.set(NAPE_HARDENED, false);
    }

    private void tickDown(EntityDataAccessor<Integer> key) {
        int v = entityData.get(key);
        if (v > 0) entityData.set(key, v - 1);
    }

    @Override
    protected void clientTickAbilities() {
        if (!isHangJumping() && hangJumpTicks <= 0) hangJumpBoost = false;
        if (hangJumpTicks > 0) hangJumpTicks--;
        if (pounceClientBoostTicks > 0) {
            if (--pounceClientBoostTicks == 0) {
                pounceBoost = false;
                pounceSolvedH = 0.0;
                pounceSolvedV = 0.0;
            }
        } else {
            pounceBoost = false;
        }
    }

    // ---------- Animasyon (DAoT: hareket ve üst gövde iki ayrı denetleyici) ----------

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "movement", 6, this::movement));
        controllers.add(new AnimationController<>(this, "action", 6, this::action));
    }

    @Nullable
    private RawAnimation hangAnimation() {
        if (!isLatched()) return null;
        float nx = entityData.get(LATCH_NX), nz = entityData.get(LATCH_NZ);
        if (nx == 0.0F && nz == 0.0F) return null;
        double faceX = -nx, faceZ = -nz;
        double yaw = Math.toRadians(getYRot());
        double fx = -Math.sin(yaw), fz = Math.cos(yaw);
        if (fx * faceX + fz * faceZ > Math.cos(Math.toRadians(45.0))) return HANG;
        return fx * faceZ - fz * faceX > 0.0 ? RIGHT_HANG : LEFT_HANG;
    }

    @Nullable
    private RawAnimation abilityAnimation() {
        if (!isTitanAttacking()) return null;
        return switch (attackNumber()) {
            case POUNCE_1 -> POUNCE1;
            case POUNCE_2 -> POUNCE2;
            case KICKBACK -> KICKBACK_ANIM;
            default -> null;
        };
    }

    @Nullable
    private PlayState common(AnimationState<JawTitan> state) {
        if (isDefeated()) return state.setAndContinue(DEATH);
        if (isTransforming()) return state.setAndContinue(SHIFT);
        if (isDismounting()) return state.setAndContinue(DISMOUNT);
        if (isHangJumping()) return state.setAndContinue(HANG_JUMP);
        RawAnimation hang = hangAnimation();
        if (hang != null) return state.setAndContinue(hang);
        RawAnimation ability = abilityAnimation();
        if (ability != null) return state.setAndContinue(ability);
        // Başka gücün yetenekleri bu bedenin en yakın animasyonlarıyla
        if (crossShielded()) return state.setAndContinue(IDLE);
        int cross = crossAnim();
        if (cross != 0) return state.setAndContinue(cross == CROSS_KICK ? KICKBACK_ANIM : cross == CROSS_ROAR ? CHOMP_ANIM : ATTACK3);
        return null;
    }

    private PlayState movement(AnimationState<JawTitan> state) {
        state.getController().setAnimationSpeed(1.0);
        PlayState c = common(state);
        if (c != null) return c;
        if (isTitanJumping()) return state.setAndContinue(JUMP);
        if (isTitanFalling()) return state.setAndContinue(FALL);
        if (isMoving()) {
            state.getController().setAnimationSpeed(1.15);
            return state.setAndContinue(isRunning() ? RUN : WALK);
        }
        return state.setAndContinue(IDLE);
    }

    private PlayState action(AnimationState<JawTitan> state) {
        state.getController().setAnimationSpeed(1.0);
        PlayState c = common(state);
        if (c != null) return c;
        if (isBarraging()) return state.setAndContinue(BARRAGE_ANIM);
        if (isChomping()) return state.setAndContinue(CHOMP_ANIM);
        if (isTitanAttacking()) {
            switch (attackNumber()) {
                case 1 -> {
                    return state.setAndContinue(ATTACK1);
                }
                case 2 -> {
                    return state.setAndContinue(ATTACK2);
                }
                case 3 -> {
                    return state.setAndContinue(ATTACK3);
                }
                default -> {
                }
            }
        }
        if (isTitanJumping()) return state.setAndContinue(JUMP);
        if (isTitanFalling()) return state.setAndContinue(FALL);
        if (isMoving()) {
            state.getController().setAnimationSpeed(1.15);
            return state.setAndContinue(isRunning() ? RUN_UPPER : WALK_UPPER);
        }
        return state.setAndContinue(IDLE_UPPER);
    }

    public static int cdPounce() {
        return KbConfig.ticks(KbConfig.CD_POUNCE);
    }

    public static int cdKickback() {
        return KbConfig.ticks(KbConfig.CD_KICKBACK);
    }

    public static int cdBarrage() {
        return KbConfig.ticks(KbConfig.CD_BARRAGE);
    }

    public static int cdChomp() {
        return KbConfig.ticks(KbConfig.CD_CHOMP);
    }
}
