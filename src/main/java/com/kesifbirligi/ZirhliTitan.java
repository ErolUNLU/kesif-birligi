package com.kesifbirligi;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.ForgeMod;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.core.animation.AnimationController;
import software.bernie.geckolib.core.animation.AnimationState;
import software.bernie.geckolib.core.animation.RawAnimation;
import software.bernie.geckolib.core.object.PlayState;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Zırhlı Titan (DAoT ArmoredTitanEntity). Can 400, 15 boyunda (eğilince 10). Ensesi zırhlı: can %30'un altına inene
 * kadar bıçak kesemez; can azken ense zırhı kırılır, titan topallar, koşamaz ve zıplayamaz.
 * Sol tık sol-sağ direk. Yetenekler: 1 yere vurma, 2 tekme, 3 ağır saldırı (atılarak), 4 hücum modu, 5 bacak zırhını
 * kırma (ancak bundan sonra koşar), 6 saf titan fırlatma, 7 tutma, 8 tırmanma, 9 bilinç aktarımı (dönüşüm başına bir kez).
 */
public class ZirhliTitan extends ShifterTitan {
    private static final RawAnimation IDLE = RawAnimation.begin().thenLoop("idle");
    private static final RawAnimation WALK = RawAnimation.begin().thenLoop("walk");
    private static final RawAnimation RUN = RawAnimation.begin().thenLoop("run");
    private static final RawAnimation RUN_NORMAL = RawAnimation.begin().thenLoop("run_normal");
    private static final RawAnimation IDLE_UPPER = RawAnimation.begin().thenLoop("idle_upper");
    private static final RawAnimation WALK_UPPER = RawAnimation.begin().thenLoop("walk_upper");
    private static final RawAnimation RUN_UPPER = RawAnimation.begin().thenLoop("run_upper");
    private static final RawAnimation RUN_NORMAL_UPPER = RawAnimation.begin().thenLoop("run_normal_upper");
    private static final RawAnimation ATTACK1 = RawAnimation.begin().thenPlayAndHold("attack1");
    private static final RawAnimation ATTACK2 = RawAnimation.begin().thenPlayAndHold("attack2");
    private static final RawAnimation JAB_L = RawAnimation.begin().thenPlayAndHold("jab_l");
    private static final RawAnimation JAB_R = RawAnimation.begin().thenPlayAndHold("jab_r");
    private static final RawAnimation GROUNDSMASH = RawAnimation.begin().thenPlayAndHold("graundsmash");
    private static final RawAnimation GROUNDSMASH_IDLE = RawAnimation.begin().thenPlayAndHold("idlegraundsmash");
    private static final RawAnimation KICK = RawAnimation.begin().thenPlayAndHold("kick");
    private static final RawAnimation KICK_IDLE = RawAnimation.begin().thenPlayAndHold("idlekick");
    private static final RawAnimation HEAVY = RawAnimation.begin().thenPlayAndHold("heavy1");
    private static final RawAnimation SHIFT = RawAnimation.begin().thenPlayAndHold("shift");
    private static final RawAnimation DISMOUNT = RawAnimation.begin().thenLoop("dismount");
    private static final RawAnimation ARMED_IDLE = RawAnimation.begin().thenLoop("armedidle");
    private static final RawAnimation BLOCK = RawAnimation.begin().thenLoop("block");
    private static final RawAnimation CHARGE_END = RawAnimation.begin().thenPlayAndHold("charge_end");
    private static final RawAnimation CROUCH_IDLE = RawAnimation.begin().thenLoop("crouchidle");
    private static final RawAnimation CROUCH_WALK = RawAnimation.begin().thenLoop("crouchwalk");
    private static final RawAnimation CROUCH_WALK_UPPER = RawAnimation.begin().thenLoop("crouchwalk_upper");
    private static final RawAnimation CROUCH_IDLE_UPPER = RawAnimation.begin().thenLoop("crouchidle_upper");
    private static final RawAnimation CROUCH_ARMED = RawAnimation.begin().thenLoop("croucharmed");
    private static final RawAnimation IMPALED_ANIM = RawAnimation.begin().thenLoop("impaled");
    private static final RawAnimation JUMP = RawAnimation.begin().thenPlayAndHold("jump");
    private static final RawAnimation FALLING_ANIM = RawAnimation.begin().thenLoop("falling");
    private static final RawAnimation LAND = RawAnimation.begin().thenPlayAndHold("land");
    private static final RawAnimation DEATH = RawAnimation.begin().thenPlayAndHold("death");
    private static final RawAnimation CLIMB = RawAnimation.begin().thenLoop("climb");
    private static final RawAnimation CT = RawAnimation.begin().thenLoop("ct");
    private static final RawAnimation HOLD = RawAnimation.begin().thenLoop("hold");
    private static final RawAnimation THROW_CHARGE = RawAnimation.begin().thenLoop("throw_charge");
    private static final RawAnimation TOSS_AIM = RawAnimation.begin().thenLoop("titan_toss_aim");
    private static final RawAnimation TOSS_THROW = RawAnimation.begin().thenPlayAndHold("titan_toss_throw");
    private static final RawAnimation THROW = RawAnimation.begin().thenPlayAndHold("throw");
    private static final RawAnimation EAT = RawAnimation.begin().thenPlayAndHold("eat");
    private static final RawAnimation LIMP = RawAnimation.begin().thenLoop("limp");
    private static final RawAnimation LIMP_UPPER = RawAnimation.begin().thenLoop("limp_upper");
    private static final RawAnimation LIMP_IDLE = RawAnimation.begin().thenLoop("limp_idle");
    private static final RawAnimation LIMP_IDLE_UPPER = RawAnimation.begin().thenLoop("limp_idle_upper");
    private static final RawAnimation HIT_FRONT_LEFT = RawAnimation.begin().thenPlayAndHold("hitfrontleft");
    private static final RawAnimation HIT_FRONT_RIGHT = RawAnimation.begin().thenPlayAndHold("hitfrontright");
    private static final RawAnimation HIT_BACK_LEFT = RawAnimation.begin().thenPlayAndHold("hitbackleft");
    private static final RawAnimation HIT_BACK_RIGHT = RawAnimation.begin().thenPlayAndHold("hitbackright");

    private static final EntityDataAccessor<Boolean> ARMED = SynchedEntityData.defineId(ZirhliTitan.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> CLIMB_ENABLED = SynchedEntityData.defineId(ZirhliTitan.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> CLIMBING = SynchedEntityData.defineId(ZirhliTitan.class, EntityDataSerializers.BOOLEAN);
    /** 0 yok, 1 tutuyor, 2 fırlatmaya hazırlanıyor, 3 fırlatıyor, 4 yiyor. */
    private static final EntityDataAccessor<Integer> GRAB_PHASE = SynchedEntityData.defineId(ZirhliTitan.class, EntityDataSerializers.INT);
    /** Saf titan fırlatma: 0 yok, 1 tutup nişan alıyor, 2 fırlatıyor. */
    private static final EntityDataAccessor<Integer> TOSS_PHASE = SynchedEntityData.defineId(ZirhliTitan.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> WAS_MOVING = SynchedEntityData.defineId(ZirhliTitan.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> BREACHING = SynchedEntityData.defineId(ZirhliTitan.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> CHARGE_RECOVERY = SynchedEntityData.defineId(ZirhliTitan.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Integer> CHARGE_RUN = SynchedEntityData.defineId(ZirhliTitan.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> LEGS_SHATTERED = SynchedEntityData.defineId(ZirhliTitan.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> CT_ACTIVE = SynchedEntityData.defineId(ZirhliTitan.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> CT_USED = SynchedEntityData.defineId(ZirhliTitan.class, EntityDataSerializers.BOOLEAN);
    /** Varyant: 0 normal, 1 Kara Zırhlı (sadece doku). */
    private static final EntityDataAccessor<Integer> VARIANT = SynchedEntityData.defineId(ZirhliTitan.class, EntityDataSerializers.INT);
    public static final String[] VARIANT_IDS = {"normal", "kara"};
    public static final String KARA_TAG = "armored_variant_kara";
    private static final EntityDataAccessor<Integer> STOMP_CD = SynchedEntityData.defineId(ZirhliTitan.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> KICK_CD = SynchedEntityData.defineId(ZirhliTitan.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> HEAVY_CD = SynchedEntityData.defineId(ZirhliTitan.class, EntityDataSerializers.INT);

    public static final int GROUNDSMASH_NUM = 3, KICK_NUM = 4, HEAVY_NUM = 5, JAB_L_NUM = 10, JAB_R_NUM = 11;
    private static final int THROW_TICKS = 20, THROW_LAUNCH_TICK = 12, EAT_TICKS = 60, EAT_DROP_TICK = 24, EAT_DAMAGE_TICK = 30;
    private static final EntityDimensions STANDING = EntityDimensions.scalable(3.0F, 15.0F);
    private static final EntityDimensions CROUCHING_DIMS = EntityDimensions.scalable(3.0F, 10.0F);

    private boolean nextJabRight;
    private int throwTicks, eatTicks, climbAnimTicks, tossTicks;
    private boolean eatDropDone, eatDamageDone, tossReleased, heavyLungeDone;
    private float climbTargetYaw = Float.NaN, chargeHeadingYaw = Float.NaN;
    private double rideForward = 0.1, speed = 0.3, smoothedLegSpeed = 1.0;
    private int dimsKey = -1;
    // Hücum
    private int chargeRunTicks, chargeRecoveryTicks, chargeTick, chargeSlideTicks, chargeSlideTotal, chargeSoundCooldown;
    private double chargeSlideSpeed;
    private Vec3 chargeSlideDir;
    private final Map<UUID, Integer> chargeHits = new HashMap<>();
    // Zırh kırılması
    private int legSteamTicks;
    private boolean napeShatterSeen, napeShatterInit;
    private int lastStompSound = -1;
    // İstemci
    private boolean lastCrouch, legsWereOverridden;
    private int crouchTransition;

    public ZirhliTitan(EntityType<? extends Monster> type, Level level) {
        super(type, level);
        setMaxUpStep(4.0F);
    }

    /** DAoT ArmoredTitanEntity.createAttributes: can 400, yerçekimi 0,5. */
    public static AttributeSupplier.Builder createArmoredAttributes() {
        return Monster.createMonsterAttributes().add(Attributes.MAX_HEALTH, 400.0).add(Attributes.MOVEMENT_SPEED, 1.275)
                .add(Attributes.ATTACK_DAMAGE, 15.0).add(Attributes.FOLLOW_RANGE, 48.0).add(Attributes.KNOCKBACK_RESISTANCE, 1.0)
                .add(ForgeMod.ENTITY_GRAVITY.get(), 0.5);
    }

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        entityData.define(ARMED, false);
        entityData.define(CLIMB_ENABLED, false);
        entityData.define(CLIMBING, false);
        entityData.define(GRAB_PHASE, 0);
        entityData.define(TOSS_PHASE, 0);
        entityData.define(WAS_MOVING, false);
        entityData.define(BREACHING, false);
        entityData.define(CHARGE_RECOVERY, false);
        entityData.define(CHARGE_RUN, 0);
        entityData.define(LEGS_SHATTERED, false);
        entityData.define(CT_ACTIVE, false);
        entityData.define(CT_USED, false);
        entityData.define(VARIANT, 0);
        entityData.define(STOMP_CD, 0);
        entityData.define(KICK_CD, 0);
        entityData.define(HEAVY_CD, 0);
    }

    // ---------- Tür ayarları ----------

    @Override
    public String titanName() {
        return "Zırhlı Titan";
    }

    @Override
    public String modelName() {
        return "armoredtitan";
    }

    /** DAoT ArmoredTitanRenderer: bacak zırhı kırılınca, ense zırhı kırılınca ya da ikisi birden. */
    @Override
    public String textureName() {
        boolean legs = isLegsShattered(), nape = isNapeShattered();
        String base = variant() == 1 ? "armoredtitan_kara" : "armoredtitan";
        if (legs && nape) return base + "_bothshatter";
        if (legs) return base + "_legshatter";
        if (nape) return base + "_napeshatter";
        return base;
    }

    public int variant() {
        return Math.max(0, Math.min(VARIANT_IDS.length - 1, entityData.get(VARIANT)));
    }

    public void setVariant(int variant) {
        entityData.set(VARIANT, Math.max(0, Math.min(VARIANT_IDS.length - 1, variant)));
    }

    /** Oyuncu ya da köylünün seçili varyantı (etiketinde saklanır). */
    public static int variantOf(Entity e) {
        return e.getTags().contains(KARA_TAG) ? 1 : 0;
    }

    public static void setVariantTag(Entity e, int variant) {
        if (variant == 1) e.addTag(KARA_TAG);
        else e.removeTag(KARA_TAG);
    }

    @Override
    public void addAdditionalSaveData(net.minecraft.nbt.CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("ArmoredVariant", variant());
    }

    @Override
    public void readAdditionalSaveData(net.minecraft.nbt.CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.contains("ArmoredVariant")) setVariant(tag.getInt("ArmoredVariant"));
    }

    @Override
    public float visualHeight() {
        return 15.0F;
    }

    @Override
    public float cameraHeight() {
        return getBbHeight();
    }

    @Override
    protected double configHealth() {
        return KbConfig.d(KbConfig.HP_ZIRHLI);
    }

    @Override
    protected int napeHits() {
        return 3;
    }

    @Override
    protected double walkSpeed() {
        return 0.3;
    }

    @Override
    protected double runSpeed() {
        return 0.85;
    }

    @Override
    protected double speedLerp() {
        return 0.09166666666666667;
    }

    @Override
    protected int comboCount() {
        return 2;
    }

    @Override
    protected int attackTicks(int attack) {
        return switch (attack) {
            case 1 -> 22;
            case 2 -> 15;
            case GROUNDSMASH_NUM, KICK_NUM -> 35;
            case HEAVY_NUM -> 45;
            case JAB_L_NUM, JAB_R_NUM -> 17;
            default -> 22;
        };
    }

    @Override
    protected int attackEffectTick(int attack) {
        return switch (attack) {
            case 1 -> 13;
            case 2 -> 7;
            case GROUNDSMASH_NUM -> 14;
            case KICK_NUM -> 18;
            case HEAVY_NUM -> 19;
            case JAB_L_NUM, JAB_R_NUM -> 4;
            default -> 10;
        };
    }

    @Override
    protected float damageMultiplier() {
        return 1.0F;
    }

    @Override
    protected float titanMultiplier() {
        return 1.25F;
    }

    @Override
    protected double reachScale() {
        return 1.0;
    }

    @Override
    protected boolean canCrouch() {
        return true;
    }

    /** DAoT getRidePosition: binici 12,7 blok yükseklikte (başın hizası). */
    @Override
    protected double riderHeight(boolean dismounting) {
        if (dismounting) return CROUCHING_DIMS.height - 1.2;
        return isTitanCrouching() ? 12.7 - (STANDING.height - CROUCHING_DIMS.height) : 12.7;
    }

    /** DAoT positionRider: 0,1 blok önde, tırmanırken 3 blok geride (yumuşak geçiş). */
    @Override
    protected double riderForward(boolean dismounting) {
        double target = isTitanClimbing() ? -3.0 : 0.1;
        if (dismounting) target += 1.0;
        rideForward += (target - rideForward) * 0.15;
        if (Math.abs(rideForward - target) < 0.01) rideForward = target;
        return rideForward;
    }

    @Override
    protected Vec3 napeModel() {
        return new Vec3(0.0, 217.32706 / 16.0, 18.48766 / 16.0);
    }

    @Override
    protected Vec3 eyeModel() {
        return new Vec3(0.0, 226.32706 / 16.0, -8.51234 / 16.0);
    }

    @Override
    protected Vec3 mouthModel() {
        return new Vec3(34.54662 / 16.0, 118.5444 / 16.0, 7.13167 / 16.0);
    }

    @Override
    public String grabBoneName() {
        return "grab_hitbox";
    }

    /** DAoT: koşarken 20, yürürken 30 tikte bir adım çifti (hücumda hıza göre). */
    @Override
    protected int stompInterval(boolean running) {
        double mult = isBreaching() ? (running ? chargeSpeedMultiplier() : 2.0 / 3.0) : 1.0;
        return Math.max(4, (int) Math.round((running ? 10.0 : 15.0) / mult));
    }

    @Override
    protected boolean fullBodyAttack(int num) {
        return num == GROUNDSMASH_NUM || num == KICK_NUM || num == HEAVY_NUM;
    }

    @Override
    protected boolean heavyHit(int num) {
        return num == GROUNDSMASH_NUM;
    }

    @Override
    protected float attackStamina(int num) {
        return fullBodyAttack(num) ? KbConfig.f(KbConfig.ST_ABILITY) : KbConfig.f(KbConfig.ST_HIT);
    }

    @Override
    public String markType() {
        return "armored";
    }

    @Override
    public EntityDimensions getDimensions(Pose pose) {
        if (entityData == null) return STANDING;
        return isTitanCrouching() || isDismounting() ? CROUCHING_DIMS : STANDING;
    }

    @Override
    protected void aiGuard(boolean on) {
        setArmed(on);
    }

    @Override
    protected void onGuardBroken() {
        entityData.set(ARMED, false);
    }

    // ---------- Durumlar ----------

    @Override
    public boolean isArmed() {
        return entityData.get(ARMED);
    }

    public boolean isClimbEnabled() {
        return entityData.get(CLIMB_ENABLED);
    }

    public boolean isTitanClimbing() {
        return entityData.get(CLIMBING);
    }

    public int grabPhase() {
        return entityData.get(GRAB_PHASE);
    }

    public int tossPhase() {
        return entityData.get(TOSS_PHASE);
    }

    public boolean isThrowCharging() {
        return grabPhase() == 2;
    }

    public boolean isThrowing() {
        return grabPhase() == 3;
    }

    public boolean isEating() {
        return grabPhase() == 4;
    }

    public boolean isTossing() {
        return tossPhase() != 0;
    }

    public boolean isBreaching() {
        return entityData.get(BREACHING);
    }

    public boolean isInChargeRecovery() {
        return entityData.get(CHARGE_RECOVERY);
    }

    public boolean isLegsShattered() {
        return entityData.get(LEGS_SHATTERED);
    }

    public boolean isConsciousnessTransferActive() {
        return entityData.get(CT_ACTIVE);
    }

    public boolean isConsciousnessTransferUsed() {
        return entityData.get(CT_USED);
    }

    public int stompCooldown() {
        return entityData.get(STOMP_CD);
    }

    public int kickCooldown() {
        return entityData.get(KICK_CD);
    }

    public int heavyCooldown() {
        return entityData.get(HEAVY_CD);
    }

    /** DAoT isLowHealth: can %30'un altında. */
    public boolean isLowHealth() {
        return isAlive() && !isDefeated() && getHealth() < getMaxHealth() * 0.3F;
    }

    /** DAoT isNapeShattered: can azken ense zırhı kırılır. */
    public boolean isNapeShattered() {
        return isLowHealth();
    }

    private boolean isLimping() {
        return isLowHealth() && !isTitanCrouching() && !isTitanAttacking();
    }

    public double chargeRunProgress() {
        return Math.min(1.0, entityData.get(CHARGE_RUN) / 200.0);
    }

    public double chargeSpeedMultiplier() {
        return 1.0 + 0.5 * chargeRunProgress();
    }

    private boolean isCharging() {
        return isBreaching() && isRunning() && isMoving();
    }

    // ---------- Zırh ve hasar (DAoT) ----------

    @Override
    public boolean napeHardened() {
        return !isNapeShattered();
    }

    @Override
    protected String napeHardMessage() {
        return "§cBu ense kesilemeyecek kadar sert!";
    }

    @Override
    protected BlockState napeShardState() {
        return Blocks.SAND.defaultBlockState();
    }

    /** DAoT: hücum modunda önden gelen titan vuruşları %20'ye iner. */
    @Override
    protected float titanDamageScale(Entity attacker, float amount) {
        if (isBreaching() && attackFromFront(attacker)) return amount * 0.2F;
        return amount;
    }

    private boolean attackFromFront(Entity attacker) {
        double dx = attacker.getX() - getX(), dz = attacker.getZ() - getZ();
        double len = Math.sqrt(dx * dx + dz * dz);
        if (len < 1.0E-4) return true;
        double yaw = Math.toRadians(getYRot());
        return (-Math.sin(yaw) * dx + Math.cos(yaw) * dz) / len > 0.0;
    }

    @Override
    protected boolean damageImmune() {
        return isConsciousnessTransferActive();
    }

    @Override
    protected boolean blindImmune() {
        return isBreaching() || isConsciousnessTransferActive();
    }

    /** DAoT: bilinç aktarımında can üç kat hızlı dolar. */
    @Override
    protected float regenPerTick() {
        return isConsciousnessTransferActive() ? super.regenPerTick() * 3.0F : super.regenPerTick();
    }

    @Override
    protected boolean jumpBlocked() {
        return isLowHealth() || isConsciousnessTransferActive() || isInChargeRecovery();
    }

    @Override
    protected boolean dismountBlocked() {
        return isConsciousnessTransferActive();
    }

    @Override
    protected boolean holdsGrabLoose() {
        return isEating();
    }

    @Override
    protected boolean riddenInputBlocked() {
        return isConsciousnessTransferActive() || isInChargeRecovery() || isTossing();
    }

    @Override
    protected boolean crouchBlocked() {
        return (isTitanAttacking() && fullBodyAttack(attackNumber())) || isGrabbing() || isThrowing() || isThrowCharging()
                || isInChargeRecovery() || isLowHealth() || isConsciousnessTransferActive();
    }

    @Override
    protected Vec3 dismountRiderPos(Entity rider) {
        if (!isShifter(rider)) return null;
        return new Vec3(nape.getX(), nape.getY() + nape.getBbHeight() / 2.0 - 1.5, nape.getZ());
    }

    /** DAoT nextArmoredStompSound: üç zırhlı adım sesinden biri (bir öncekinden farklı), perde 0,1. */
    @Override
    protected void playStompSound(ServerLevel sl, float volume) {
        sl.playSound(null, getX(), getY(), getZ(), Titans.sound(nextStompSound()), SoundSource.HOSTILE, volume, 0.1F);
    }

    private String nextStompSound() {
        int idx;
        do {
            idx = random.nextInt(3);
        } while (idx == lastStompSound);
        lastStompSound = idx;
        return "shifter.armored_stomp_" + (idx + 1);
    }

    /** DAoT setArmed: sağ tık; tutarken fırlatmaya hazırlanır / vazgeçer. */
    private void setArmed(boolean armed) {
        if (armed && isGuardBroken()) armed = false; // gardı kırıkken korunamaz
        entityData.set(ARMED, armed);
        if (isGrabbing() && !isTossing()) {
            int phase = grabPhase();
            if (armed && phase == 1) entityData.set(GRAB_PHASE, 2);
            else if (!armed && phase == 2) entityData.set(GRAB_PHASE, 1);
        }
    }

    @Override
    protected void useInput(boolean down) {
        if (isDefeated() || isConsciousnessTransferActive()) down = false;
        setArmed(down);
    }

    // ---------- Sol tık (DAoT triggerAttack: sol-sağ direk) ----------

    @Override
    public void triggerAttack() {
        if (knockedInput()) return;
        if (isDefeated() || isIncapacitated() || isImpaled()) return;
        if (tossPhase() == 1) {
            entityData.set(TOSS_PHASE, 2);
            tossTicks = 0;
            tossReleased = false;
            return;
        }
        if (tossPhase() == 2) return;
        if (isGrabbing() || isThrowing() || isEating()) {
            if (isThrowing() || isEating()) return;
            // Shift basılıyken sol tık: yer (elinde biri varken eğilme kapalı, tuşa bakılır)
            if (crouchHeld()) startEat();
            else if (grabPhase() == 2) startThrow();
            return;
        }
        if (attackOnCooldown() || isTransforming() || isDismounting()) return;
        if (isBreaching() || isInChargeRecovery() || isConsciousnessTransferActive()) return;
        entityData.set(WAS_MOVING, isMoving());
        int jab = nextJabRight ? JAB_R_NUM : JAB_L_NUM;
        nextJabRight = !nextJabRight;
        beginAttack(jab, attackTicks(jab));
    }

    // ---------- Yetenekler (DAoT triggerAbility) ----------

    @Override
    public void ability(ServerPlayer player, int slot, int target) {
        if (level().isClientSide() || knockedInput() || isDefeated() || isIncapacitated() || isImpaled()) return;
        if (isTransforming() || isDismounting() || isInChargeRecovery()) return;
        if (slot == 9) {
            if (isConsciousnessTransferActive()) {
                entityData.set(CT_ACTIVE, false);
            } else if (!isConsciousnessTransferUsed()) {
                startConsciousnessTransfer();
            } else {
                tell(player, "§cBilinç aktarımını bu dönüşümde zaten kullandın.");
            }
            return;
        }
        if (isConsciousnessTransferActive()) return;
        if (slot == 8) {
            boolean on = !isClimbEnabled();
            entityData.set(CLIMB_ENABLED, on);
            if (!on) entityData.set(CLIMBING, false);
            else entityData.set(BREACHING, false);
            level().playSound(null, getX(), getY() + 5.0, getZ(), SoundEvents.TURTLE_EGG_BREAK, SoundSource.HOSTILE, 4.0F, 0.5F);
            return;
        }
        if (isTitanClimbing()) return;
        if (slot == 6) {
            if (tossPhase() == 2) return;
            if (tossPhase() == 1) {
                releaseToss();
                return;
            }
            if (isGrabbing() || isThrowing() || isEating() || isBreaching()) return;
            tryTossGrabNearest(player);
            return;
        }
        if (slot == 5) {
            if (isLegsShattered()) return;
            entityData.set(LEGS_SHATTERED, true);
            legSteamTicks = 60;
            playShatterBurst(legEffectPos(true), legEffectPos(false));
            return;
        }
        if (slot == 7) {
            if (isThrowing() || isEating() || isTossing()) return;
            if (isGrabbing()) releaseGrabbed();
            else tryGrabNearest();
            return;
        }
        if (slot == 4) {
            boolean on = !isBreaching();
            entityData.set(BREACHING, on);
            return;
        }
        if (isBreaching() || attackOnCooldown()) return;
        entityData.set(WAS_MOVING, isMoving());
        switch (slot) {
            case 1 -> {
                if (stompCooldown() > 0) return;
                beginAttack(GROUNDSMASH_NUM, attackTicks(GROUNDSMASH_NUM));
                entityData.set(STOMP_CD, cdStomp());
            }
            case 2 -> {
                if (kickCooldown() > 0) return;
                beginAttack(KICK_NUM, attackTicks(KICK_NUM));
                entityData.set(KICK_CD, cdKick());
            }
            case 3 -> {
                if (heavyCooldown() > 0) return;
                beginAttack(HEAVY_NUM, attackTicks(HEAVY_NUM));
                entityData.set(HEAVY_CD, cdHeavy());
                heavyLungeDone = false;
            }
            default -> {
            }
        }
    }

    /** DAoT: titan diz çöker; bu sürede hasar almaz, canı hızlı dolar, bacak zırhı yeniden oluşur. */
    private void startConsciousnessTransfer() {
        entityData.set(CT_ACTIVE, true);
        entityData.set(CT_USED, true);
        entityData.set(BREACHING, false);
        entityData.set(CLIMB_ENABLED, false);
        entityData.set(CLIMBING, false);
        entityData.set(LEGS_SHATTERED, false);
        entityData.set(ARMED, false);
        stopAttack();
        legSteamTicks = 0;
        setFlag(RUNNING, false);
        if (tossPhase() != 0) releaseToss();
    }

    // ---------- Vuruş anı ----------

    @Override
    protected void attackImpact(int num) {
        if (num == KICK_NUM) {
            performKick();
            drainStamina(attackStamina(num));
            return;
        }
        if (num == HEAVY_NUM) {
            performHeavyAttack();
            drainStamina(attackStamina(num));
            return;
        }
        super.attackImpact(num);
    }

    /** Tekme: önündeki 6 bloktakileri (gövdenin kenarından) savurur. */
    private void performKick() {
        double yaw = Math.toRadians(getYRot());
        Vec3 forward = new Vec3(-Math.sin(yaw), 0.0, Math.cos(yaw));
        AABB box = getBoundingBox().inflate(6.0, 2.0, 6.0);
        for (LivingEntity target : level().getEntitiesOfClass(LivingEntity.class, box)) {
            if (target == this || target.getVehicle() == this || isShifter(target)) continue;
            if (target instanceof Player p && p.getVehicle() instanceof ShifterTitan) continue;
            Vec3 to = target.position().subtract(position());
            if (!inReach(target, forward, 6.0, 0.5)) continue;
            if (!clearPath(target)) continue; // arada blok varsa değmez
            if (target instanceof PureTitan pure) {
                pure.hitByShifter(this, pure.napeWithin(box) && pure.napePos().subtract(position()).normalize().dot(forward) > 0.5);
                continue;
            }
            float dmg = target instanceof ShifterTitan ? KbConfig.f(KbConfig.KICK_ZIRHLI) / 2.0F : KbConfig.f(KbConfig.KICK_ZIRHLI);
            boolean blocked = armedBlock(target);
            if (blocked) dmg *= 0.5F;
            target.hurt(damageSources().mobAttack(this), dmg);
            level().playSound(null, target.getX(), target.getY(), target.getZ(), Titans.sound("shifter.flesh_hit"), SoundSource.HOSTILE,
                    8.0F, 0.8F + random.nextFloat() * 0.1F);
            Vec3 h = new Vec3(to.x, 0.0, to.z).normalize();
            if (target instanceof ShifterTitan other) {
                other.setPendingKnockback(h.scale(blocked ? 3.0 : 6.0).add(0.0, blocked ? 1.5 : 3.0, 0.0));
                continue;
            }
            target.setDeltaMovement(h.scale(4.0).add(0.0, 2.5, 0.0));
            target.hurtMarked = true;
            target.hasImpulse = true;
        }
        level().playSound(null, getX(), getY(), getZ(), SoundEvents.PLAYER_ATTACK_KNOCKBACK, SoundSource.HOSTILE, 2.0F, 0.6F);
    }

    /** DAoT performHeavyLunge: ağır saldırının 11. tikinde ileri atılır. */
    private void performHeavyLunge() {
        double yaw = Math.toRadians(getYRot());
        setPendingKnockback(new Vec3(-Math.sin(yaw) * 5.5, 0.0, Math.cos(yaw) * 5.5));
        level().playSound(null, getX(), getY(), getZ(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.HOSTILE, 2.5F, 0.6F);
    }

    /** DAoT performHeavyAttack: yere vurur ve önündekilere 80 hasar (titan kullanıcılarına 48), büyük savrulma. */
    private void performHeavyAttack() {
        level().playSound(null, getX(), getY(), getZ(), SoundEvents.GENERIC_EXPLODE, SoundSource.HOSTILE, 3.0F, 0.5F);
        heavyGroundsmash();
        double yaw = Math.toRadians(getYRot());
        Vec3 forward = new Vec3(-Math.sin(yaw), 0.0, Math.cos(yaw));
        AABB box = getBoundingBox().inflate(KbConfig.d(KbConfig.ZIRHLI_RANGE), 10.0, KbConfig.d(KbConfig.ZIRHLI_RANGE));
        for (LivingEntity target : level().getEntitiesOfClass(LivingEntity.class, box)) {
            if (target == this || target.getVehicle() == this || isShifter(target)) continue;
            if (target instanceof Player p && p.getVehicle() instanceof ShifterTitan) continue;
            Vec3 to = target.position().subtract(position());
            if (to.normalize().dot(forward) <= 0.2 || to.horizontalDistance() >= KbConfig.d(KbConfig.ZIRHLI_RANGE)) continue;
            if (!clearPath(target)) continue; // arada blok varsa değmez
            if (target instanceof PureTitan pure) {
                pure.hitByShifter(this, pure.napeWithin(box));
                continue;
            }
            float dmg = target instanceof ShifterTitan ? KbConfig.f(KbConfig.HEAVY_ZIRHLI) * 0.6F : KbConfig.f(KbConfig.HEAVY_ZIRHLI);
            boolean blocked = armedBlock(target);
            if (blocked) dmg *= 0.5F;
            if (target instanceof Player) dmg = Math.min(dmg, 8.0F);
            target.hurt(damageSources().mobAttack(this), dmg);
            level().playSound(null, target.getX(), target.getY(), target.getZ(), Titans.sound("shifter.flesh_hit"), SoundSource.HOSTILE,
                    8.0F, 0.8F + random.nextFloat() * 0.1F);
            Vec3 h = new Vec3(to.x, 0.0, to.z).normalize();
            // DAoT: ağır saldırı Saldırı ve Savaş Çekici titanlarını yere serer
            if (target instanceof SaldiriTitan || target instanceof SavasCekiciTitan) {
                ((ShifterTitan) target).triggerKnockback(this);
                continue;
            }
            if (target instanceof ShifterTitan other) {
                other.setPendingKnockback(h.scale(blocked ? 3.0 : 5.0).add(0.0, blocked ? 1.0 : 2.0, 0.0));
                continue;
            }
            target.setDeltaMovement(h.scale(4.0).add(0.0, 1.5, 0.0));
            target.hurtMarked = true;
            target.hasImpulse = true;
        }
        impactShake(0.6F);
    }

    /** DAoT performGroundsmash (ağır saldırıda): önünde 5 blokta 3 genişliğinde, 2 derinliğinde çukur. */
    private void heavyGroundsmash() {
        if (!(level() instanceof ServerLevel sl)) return;
        double yaw = Math.toRadians(getYRot());
        double fx = -Math.sin(yaw), fz = Math.cos(yaw);
        double cx = getX() + fx * 5.0, cz = getZ() + fz * 5.0;
        int groundY = Mth.floor(getY());
        if (griefing()) {
            for (int dx = -3; dx <= 3; dx++) {
                for (int dz = -3; dz <= 3; dz++) {
                    if (dx * fx + dz * fz < -1.0 || dx * dx + dz * dz > 9) continue;
                    for (int dy = 0; dy >= -2; dy--) {
                        BlockPos pos = BlockPos.containing(cx + dx, groundY + dy, cz + dz);
                        BlockState st = sl.getBlockState(pos);
                        if (skipDebris(pos, st)) continue;
                        if (random.nextFloat() < 0.3F) {
                            flingSmashDebris(sl, pos, st, fx, fz);
                            continue;
                        }
                        sl.removeBlock(pos, false);
                    }
                }
            }
        }
        sl.playSound(null, cx, groundY, cz, SoundEvents.GENERIC_EXPLODE, SoundSource.HOSTILE, 2.0F, 0.5F);
    }

    // ---------- Hücum (DAoT breaching charge) ----------

    /** DAoT: hücumda dönüş yavaştır (başta 14, tam hızda 3,5 derece). */
    @Override
    protected Vec3 getRiddenInput(Player player, Vec3 travel) {
        if (isCharging() && !isDismounting() && !isTransforming() && !isSliding() && !riddenInputBlocked() && !isImpaled()) {
            float forward = player.zza, strafe = player.xxa;
            if (forward == 0.0F && strafe == 0.0F) return Vec3.ZERO;
            double cam = Math.toRadians(player.getYRot());
            double wx = strafe * Math.cos(cam) - forward * Math.sin(cam);
            double wz = forward * Math.cos(cam) + strafe * Math.sin(cam);
            double mag = Math.sqrt(forward * forward + strafe * strafe);
            if (wx * wx + wz * wz < 1.0E-6) return Vec3.ZERO;
            float desired = (float) Math.toDegrees(Math.atan2(-wx, wz));
            if (Float.isNaN(chargeHeadingYaw)) chargeHeadingYaw = getYRot();
            float maxTurn = (float) (14.0 - 10.5 * chargeRunProgress());
            float delta = Mth.clamp(Mth.wrapDegrees(desired - chargeHeadingYaw), -maxTurn, maxTurn);
            chargeHeadingYaw = Mth.wrapDegrees(chargeHeadingYaw + delta);
            double head = Math.toRadians(chargeHeadingYaw);
            double dx = -Math.sin(head), dz = Math.cos(head);
            double t = Math.toRadians(getYRot());
            double lx = dx * Math.cos(t) + dz * Math.sin(t);
            double lz = -dx * Math.sin(t) + dz * Math.cos(t);
            return new Vec3(lx * mag, 0.0, lz * mag);
        }
        chargeHeadingYaw = Float.NaN;
        return super.getRiddenInput(player, travel);
    }

    private void tickCharge(ServerLevel sl, boolean hasInput) {
        chargeHits.replaceAll((k, v) -> v - 1);
        chargeHits.values().removeIf(v -> v <= 0);
        if (chargeSoundCooldown > 0) chargeSoundCooldown--;
        boolean charging = isCharging();
        if (charging) {
            if (chargeRunTicks < 200) chargeRunTicks++;
        } else {
            if (chargeRunTicks > 10 && !isInChargeRecovery()) {
                entityData.set(CHARGE_RECOVERY, true);
                chargeRecoveryTicks = 0;
                startChargeSlide();
                spawnChargeEndDust(sl);
                sl.playSound(null, getX(), getY(), getZ(), Titans.sound(nextStompSound()), SoundSource.HOSTILE, 10.0F, 0.1F);
            }
            chargeRunTicks = 0;
        }
        if (entityData.get(CHARGE_RUN) != chargeRunTicks) entityData.set(CHARGE_RUN, chargeRunTicks);
        if (isInChargeRecovery()) {
            chargeRecoveryTicks++;
            if (chargeRecoveryTicks == 40) chargeEndSteam(sl);
            if (chargeRecoveryTicks >= 40 && hasInput) {
                entityData.set(CHARGE_RECOVERY, false);
                chargeRecoveryTicks = 0;
            }
            setFlag(MOVING, false);
            setFlag(RUNNING, false);
        }
        double yaw = Math.toRadians(getYRot());
        double fx = -Math.sin(yaw), fz = Math.cos(yaw);
        if (charging) {
            if (++chargeTick >= 5) {
                chargeTick = 0;
                performChargeDamage(fx, fz, chargeDamageScale(0.85 * chargeSpeedMultiplier()));
            }
            performChargeBlockBreaking(sl, fx, fz);
        } else {
            chargeTick = 0;
        }
        tickChargeSlide(sl);
    }

    private void startChargeSlide() {
        double mult = 1.0 + 0.5 * Math.min(1.0, chargeRunTicks / 200.0);
        Vec3 v = getDeltaMovement();
        Vec3 horiz = new Vec3(v.x, 0.0, v.z);
        double yaw = Math.toRadians(getYRot());
        chargeSlideDir = horiz.lengthSqr() > 1.0E-4 ? horiz.normalize() : new Vec3(-Math.sin(yaw), 0.0, Math.cos(yaw));
        chargeSlideSpeed = 0.85 * mult * 1.3;
        chargeSlideTicks = chargeSlideTotal = (int) Math.round(50.0 * mult);
    }

    private void tickChargeSlide(ServerLevel sl) {
        if (chargeSlideTicks <= 0 || chargeSlideDir == null) return;
        chargeSlideTicks--;
        float progress = chargeSlideTicks / (float) Math.max(1, chargeSlideTotal);
        double slide = chargeSlideSpeed * Math.sqrt(progress);
        if (onGround()) {
            Vec3 v = chargeSlideDir.scale(slide);
            setDeltaMovement(v.x, getDeltaMovement().y, v.z);
        }
        hurtMarked = true;
        if (getControllingPassenger() instanceof ServerPlayer sp) sp.hurtMarked = true;
        performChargeBlockBreaking(sl, chargeSlideDir.x, chargeSlideDir.z);
        if (chargeSlideTicks % 5 == 0) performChargeDamage(chargeSlideDir.x, chargeSlideDir.z, chargeDamageScale(slide));
        if (onGround()) {
            BlockState ground = sl.getBlockState(blockPosition().below());
            if (!ground.isAir()) {
                sl.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, ground), getX(), getY() + 0.15, getZ(), 14, 1.4, 0.25, 1.4, 0.18);
                sl.sendParticles(ParticleTypes.ASH, getX(), getY() + 0.2, getZ(), 10, 1.2, 0.15, 1.2, 0.05);
                if (chargeSlideTicks % 3 == 0) {
                    sl.playSound(null, getX(), getY(), getZ(), ground.getSoundType().getBreakSound(), SoundSource.HOSTILE,
                            1.5F + 1.5F * (float) Math.sqrt(progress), 0.15F + random.nextFloat() * 0.1F);
                }
            }
        }
        if (chargeSlideTicks <= 0) chargeSlideDir = null;
    }

    /** DAoT chargeDamageScaleForSpeed: tam hızda iki kat. */
    private static float chargeDamageScale(double horizSpeed) {
        return (float) (1.0 + Math.min(1.0, horizSpeed / 1.275));
    }

    /** DAoT performChargeDamage: önündeki 10 bloğa 10 hasar (hıza göre en fazla 20), her hedefe 1,5 saniyede bir. */
    private void performChargeDamage(double fx, double fz, float scale) {
        AABB box = getBoundingBox().inflate(10.0);
        Vec3 dir = new Vec3(fx, 0.0, fz).normalize();
        for (LivingEntity target : level().getEntitiesOfClass(LivingEntity.class, box)) {
            if (target == this || target.getVehicle() == this || isShifter(target) || chargeHits.containsKey(target.getUUID())) continue;
            if (target instanceof Player p && p.getVehicle() instanceof ShifterTitan) continue;
            Vec3 to = target.position().subtract(position());
            if (to.normalize().dot(dir) <= 0.3 || to.horizontalDistance() >= 10.0) continue;
            if (!clearPath(target)) continue; // arada blok varsa değmez
            chargeHits.put(target.getUUID(), 30);
            if (target instanceof PureTitan pure) {
                pure.hitByShifter(this, pure.napeWithin(box));
                continue;
            }
            float dmg = 10.0F * scale;
            boolean blocked = armedBlock(target);
            if (blocked) dmg *= 0.5F;
            target.hurt(damageSources().mobAttack(this), dmg);
            level().playSound(null, target.getX(), target.getY(), target.getZ(), Titans.sound("shifter.flesh_hit"), SoundSource.HOSTILE,
                    8.0F, 0.8F + random.nextFloat() * 0.1F);
            if (target instanceof ShifterTitan other) {
                other.setPendingKnockback(dir.scale(blocked ? 2.0 : 4.0).add(0.0, blocked ? 0.75 : 1.5, 0.0));
                continue;
            }
            target.setDeltaMovement(dir.multiply(4.0, 0.0, 4.0).add(0.0, 2.0, 0.0));
            target.hurtMarked = true;
            target.hasImpulse = true;
        }
    }

    /** DAoT performChargeBlockBreaking: önündeki 6 blok derinlikte, bedenin genişliği + 3 yanında, boyu kadar duvarı yıkar. */
    private void performChargeBlockBreaking(ServerLevel sl, double fx, double fz) {
        if (!griefing()) return;
        double rx = fz, rz = -fx;
        double half = getBbWidth() / 2.0 + 3.0;
        int height = Mth.ceil(getBbHeight());
        int baseY = Mth.floor(getY());
        boolean playedSound = false, brokeAny = false;
        for (int depth = 1; depth <= 6; depth++) {
            double cx = getX() + fx * depth, cz = getZ() + fz * depth;
            for (double w = -half; w <= half; w += 1.0) {
                int wx = Mth.floor(cx + rx * w), wz = Mth.floor(cz + rz * w);
                for (int dy = 0; dy < height; dy++) {
                    BlockPos pos = new BlockPos(wx, baseY + dy, wz);
                    BlockState st = sl.getBlockState(pos);
                    if (st.isAir() || st.getDestroySpeed(sl, pos) < 0.0F || st.is(BlockTags.WITHER_IMMUNE)
                            || st.getBlock() instanceof LiquidBlock && random.nextFloat() > 0.05F) continue;
                    boolean wall = dy >= 1;
                    if (!playedSound && wall) {
                        sl.playSound(null, pos, st.getSoundType().getBreakSound(), SoundSource.BLOCKS, 2.0F, 0.5F);
                        playedSound = true;
                    }
                    if (random.nextFloat() < 0.18F) flingSmashDebris(sl, pos, st, fx, fz);
                    else sl.removeBlock(pos, false);
                    if (wall) brokeAny = true;
                }
            }
        }
        if (brokeAny && chargeSoundCooldown <= 0) {
            impactCrashSound();
            chargeSoundCooldown = 7;
        }
    }

    private void spawnChargeEndDust(ServerLevel sl) {
        double baseY = getBoundingBox().minY;
        for (int i = 0; i < 90; i++) {
            double angle = random.nextDouble() * Math.PI * 2.0;
            double sp = 0.4 + random.nextDouble() * 0.7;
            double r = random.nextDouble() * 2.5;
            double px = getX() + Math.cos(angle) * r, pz = getZ() + Math.sin(angle) * r;
            BlockState below = sl.getBlockState(BlockPos.containing(px, baseY - 1.0, pz));
            if (below.isAir()) continue;
            sl.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, below), px, baseY + 0.1, pz, 0,
                    Math.cos(angle) * sp, 0.25 + random.nextDouble() * 0.35, Math.sin(angle) * sp, 1.0);
        }
    }

    /** DAoT triggerChargeEndSteam: hücum bitince gözlerden ve enseden buhar. */
    private void chargeEndSteam(ServerLevel sl) {
        Vec3 e = eye.position();
        sl.sendParticles(KesifBirligi.NAPE_STEAM.get(), e.x, e.y + 0.5, e.z, 25, 0.6, 0.4, 0.6, 0.03);
        sl.playSound(null, e.x, e.y, e.z, Titans.sound("odm.gas_boost"), SoundSource.HOSTILE, 1.0F, 0.8F);
    }

    // ---------- Zırh kırılması (DAoT playShatterBurst, emitShatterSteam) ----------

    private Vec3 legEffectPos(boolean left) {
        double yaw = Math.toRadians(yBodyRot);
        double side = left ? -0.9 : 0.9;
        return new Vec3(getX() + Math.cos(yaw) * side, getY() + 2.5, getZ() + Math.sin(yaw) * side);
    }

    private Vec3 napeEffectPos() {
        return nape.position().add(0.0, nape.getBbHeight() * 0.5, 0.0);
    }

    private void playShatterBurst(Vec3... positions) {
        if (!(level() instanceof ServerLevel sl) || positions.length == 0) return;
        Vec3 at = positions[0];
        sl.playSound(null, at.x, at.y, at.z, Titans.sound("shifter.armored_shatter"), SoundSource.HOSTILE, 8.0F, 1.0F);
        sl.playSound(null, at.x, at.y, at.z, SoundEvents.IRON_GOLEM_DAMAGE, SoundSource.HOSTILE, 8.0F, 0.5F + random.nextFloat() * 0.1F);
        BlockParticleOption shards = new BlockParticleOption(ParticleTypes.BLOCK, Blocks.SAND.defaultBlockState());
        for (Vec3 p : positions) sl.sendParticles(shards, p.x, p.y, p.z, 60, 0.5, 0.8, 0.5, 0.08);
    }

    private void emitShatterSteam(ServerLevel sl, Vec3 p) {
        sl.sendParticles(KesifBirligi.NAPE_STEAM.get(), p.x, p.y, p.z, 1, 0.3, 0.4, 0.3, 0.02);
        if (random.nextFloat() < 0.5F) sl.sendParticles(KesifBirligi.SHIFTER_TRAIL.get(), p.x, p.y + 0.2, p.z, 1, 0.15, 0.2, 0.15, 0.01);
    }

    private void tickShatter(ServerLevel sl) {
        boolean napeNow = isNapeShattered();
        if (!napeShatterInit) {
            napeShatterInit = true;
            napeShatterSeen = napeNow;
        } else if (napeNow && !napeShatterSeen) {
            napeShatterSeen = true;
            playShatterBurst(napeEffectPos());
        } else if (!napeNow && napeShatterSeen) {
            napeShatterSeen = false;
        }
        boolean venting = false;
        if (legSteamTicks > 0) {
            legSteamTicks--;
            emitShatterSteam(sl, legEffectPos(true));
            emitShatterSteam(sl, legEffectPos(false));
            venting = true;
        }
        if (napeNow && !isDismounting()) {
            emitShatterSteam(sl, napeEffectPos());
            venting = true;
        }
        if (venting && tickCount % 30 == 0) {
            sl.playSound(null, getX(), getY() + 2.0, getZ(), Titans.sound("odm.gas_boost"), SoundSource.HOSTILE, 0.6F, 1.2F);
        }
    }

    // ---------- Saf titan fırlatma (DAoT tryTossGrabNearest, tickToss) ----------

    /** 12 blok yatay, 6 blok dikey içindeki en yakın saf titanı eline alır. */
    private void tryTossGrabNearest(ServerPlayer player) {
        AABB box = getBoundingBox().inflate(12.0, 6.0, 12.0);
        Mob best = null;
        double bestDist = Double.MAX_VALUE;
        for (PureTitan pure : level().getEntitiesOfClass(PureTitan.class, box)) {
            if (!pure.isAlive() || pure.getVehicle() != null || TitanToss.isTossed(pure)) continue;
            double d = pure.distanceToSqr(this);
            if (d < bestDist) {
                bestDist = d;
                best = pure;
            }
        }
        if (best == null) {
            tell(player, "§cYakında fırlatılacak titan yok!");
            return;
        }
        if (!grab(best)) return;
        entityData.set(TOSS_PHASE, 1);
        tossTicks = 0;
        tossReleased = false;
    }

    private void releaseToss() {
        releaseGrab();
        entityData.set(TOSS_PHASE, 0);
        tossTicks = 0;
        tossReleased = false;
    }

    private void tickToss() {
        int phase = tossPhase();
        if (phase == 0) return;
        if (phase == 1) {
            if (!isGrabbing()) releaseToss();
            return;
        }
        tossTicks++;
        if (!tossReleased && tossTicks >= 16) {
            tossReleased = true;
            Entity target = grabbed();
            releaseGrab();
            if (target instanceof Mob mob && mob.isAlive()) {
                LivingEntity rider = getControllingPassenger();
                Vec3 dir = rider != null ? rider.getLookAngle() : getViewVector(1.0F);
                TitanToss.throwTitan(mob, dir, this);
            }
        }
        if (tossTicks >= 20) {
            entityData.set(TOSS_PHASE, 0);
            tossTicks = 0;
        }
    }

    // ---------- Tutma, fırlatma, yeme (DAoT grab, Saldırı ile aynı) ----------

    private void tryGrabNearest() {
        if (isGrabbing() || isThrowing() || isEating()) return;
        LivingEntity controller = getControllingPassenger();
        float yawDeg = controller != null ? controller.getYRot() : getYRot();
        double yaw = Math.toRadians(yawDeg);
        double fx = -Math.sin(yaw), fz = Math.cos(yaw);
        AABB box = getBoundingBox().inflate(10.0, 6.0, 10.0).move(fx * 4.0, 0.0, fz * 4.0);
        Entity best = null;
        double bestDot = -1.0, bestDist = Double.MAX_VALUE;
        int bestPrio = -1;
        for (Entity e : level().getEntities(this, box)) {
            if (!canBeGrabbed(e) || e == controller || protectsCommander(e)) continue;
            double dx = e.getX() - getX(), dz = e.getZ() - getZ();
            double horiz = Math.sqrt(dx * dx + dz * dz);
            if (horiz < 0.001 || horiz > 15.0) continue;
            if (!clearPath(e)) continue; // arada blok varsa değmez
            double dot = (dx * fx + dz * fz) / horiz;
            if (dot < 0.5) continue;
            double distSq = dx * dx + dz * dz;
            // Önce yorgun düşmüş titan kullanıcısı, sonra gücü olan köylü, sonra en öndeki ve en yakın
            int prio = grabPriority(e);
            if (prio < bestPrio || prio == bestPrio && (!(dot > bestDot - 0.05) || !(distSq < bestDist))) continue;
            bestPrio = prio;
            best = e;
            bestDot = dot;
            bestDist = distSq;
        }
        if (best != null && grab(best)) entityData.set(GRAB_PHASE, 1);
    }

    private void releaseGrabbed() {
        releaseGrab();
        entityData.set(GRAB_PHASE, 0);
    }

    // ---- Köylü titanı yapay zekâsı ----

    @Override
    protected void aiGrab() {
        if (!isGrabbing() && !isThrowing() && !isEating() && !isTossing()) tryGrabNearest();
    }

    @Override
    protected void aiThrow() {
        if (!isGrabbing() || isThrowing() || isEating() || isTossing()) return;
        int phase = grabPhase();
        if (phase != 1 && phase != 2) return;
        entityData.set(GRAB_PHASE, 3);
        throwTicks = 0;
    }

    @Override
    protected void aiEat() {
        if (!isTossing()) startEat();
    }

    /** Saf titanı tutup fırlatma: tuttuysa fırlatır. */
    void aiReleaseToss() {
        if (tossPhase() == 1) {
            entityData.set(TOSS_PHASE, 2);
            tossTicks = 0;
            tossReleased = false;
        }
    }

    private void startThrow() {
        if (!isGrabbing() || grabPhase() != 2) return;
        entityData.set(GRAB_PHASE, 3);
        throwTicks = 0;
    }

    private void startEat() {
        if (!isGrabbing()) return;
        int phase = grabPhase();
        if (phase != 1 && phase != 2) return;
        entityData.set(GRAB_PHASE, 4);
        eatTicks = 0;
        eatDropDone = false;
        eatDamageDone = false;
        setDeltaMovement(Vec3.ZERO);
    }

    private void launchGrabbed() {
        Entity grabbed = grabbed();
        if (grabbed == null) {
            releaseGrab();
            return;
        }
        double yaw = Math.toRadians(getYRot()), pitch = 0.0;
        if (getControllingPassenger() instanceof Player player) {
            yaw = Math.toRadians(player.getYRot());
            pitch = Math.toRadians(player.getXRot());
        }
        double ax = -Math.sin(yaw) * Math.cos(pitch), ay = -Math.sin(pitch), az = Math.cos(yaw) * Math.cos(pitch);
        releaseGrab();
        double horiz = Math.sqrt(ax * ax + az * az);
        double lx = horiz > 0.001 ? getX() + ax / horiz * 7.0 : getX() - Math.sin(Math.toRadians(getYRot())) * 7.0;
        double lz = horiz > 0.001 ? getZ() + az / horiz * 7.0 : getZ() + Math.cos(Math.toRadians(getYRot())) * 7.0;
        grabbed.noPhysics = false;
        grabbed.setNoGravity(false);
        grabbed.teleportTo(lx, getY() + 12.0, lz);
        grabbed.setDeltaMovement(ax * 4.2, ay * 4.2 + 0.8, az * 4.2);
        grabbed.hasImpulse = true;
        grabbed.hurtMarked = true;
    }

    private void tickThrow() {
        if (grabPhase() != 3) return;
        throwTicks++;
        if (throwTicks == THROW_LAUNCH_TICK) launchGrabbed();
        if (throwTicks >= THROW_TICKS) {
            entityData.set(GRAB_PHASE, 0);
            throwTicks = 0;
        }
    }

    private void tickEat() {
        if (grabPhase() != 4) return;
        eatTicks++;
        Entity grabbed = grabbed();
        if (grabbed == null || !grabbed.isAlive()) {
            releaseGrab();
            entityData.set(GRAB_PHASE, 0);
            eatTicks = 0;
            return;
        }
        if (eatTicks >= EAT_DROP_TICK && !eatDropDone) {
            eatDropDone = true;
            if (grabbed.getVehicle() == this) dropGrabbedKeepHold(grabbed);
        }
        if (eatTicks >= EAT_DAMAGE_TICK && !eatDamageDone) {
            eatDamageDone = true;
            if (grabbed instanceof LivingEntity living) Titans.eat(this, living, KbConfig.f(KbConfig.EAT_ZIRHLI));
            level().playSound(null, getX(), getY() + 8.0, getZ(), SoundEvents.PLAYER_ATTACK_CRIT, SoundSource.HOSTILE, 4.0F, 0.4F);
        }
        if (eatTicks >= EAT_TICKS) {
            releaseGrab();
            entityData.set(GRAB_PHASE, 0);
            eatTicks = 0;
        }
    }

    // ---------- Tırmanma (DAoT: 8. yuvayla açılır, duvara doğru yürüyünce) ----------

    private boolean detectWallInFront() {
        double yaw;
        if (getControllingPassenger() instanceof Player rider) {
            if (rider.zza <= 0.01F) return false;
            yaw = Math.toRadians(rider.getYRot());
        } else if (aiPushing()) {
            yaw = Math.toRadians(getYRot()); // köylü titanı yürürken
        } else {
            return false;
        }
        double px = getX() - Math.sin(yaw) * 2.0, pz = getZ() + Math.cos(yaw) * 2.0;
        for (double dy : new double[]{0.5, 2.5, 4.5, 6.5}) {
            if (level().getBlockState(BlockPos.containing(px, getY() + dy, pz)).isSolid()) return true;
        }
        return false;
    }

    @Override
    public boolean onClimbable() {
        return isTitanClimbing() || super.onClimbable();
    }

    @Override
    public void travel(Vec3 travel) {
        super.travel(travel);
        if (isTitanClimbing() && isControlledByLocalInstance()) {
            double t = (climbAnimTicks % 60) / 20.0;
            boolean pause = t >= 0.75 && t < 1.5 || t >= 2.25 && t < 3.0;
            float dirYaw = Float.isNaN(climbTargetYaw) ? getYRot() : climbTargetYaw;
            double r = Math.toRadians(dirYaw);
            setDeltaMovement(-Math.sin(r) * 0.35, pause ? 0.0 : 0.375, Math.cos(r) * 0.35);
            fallDistance = 0.0F;
        }
    }

    // ---------- Sürüş (DAoT getRiddenSpeed) ----------

    /** Yürüme 0,3, koşma 0,85 (hücumda hıza göre artar), topallama 0,225, hücum modunda yürüme 0,2, eğilme 0,15. */
    @Override
    protected float getRiddenSpeed(Player player) {
        if (isLanding() || isTossing() || isDefeated() || isKnocked() || isConsciousnessTransferActive() || isThrowCharging() || isThrowing() || isEating()) {
            speed = 0.0;
            return 0.0F;
        }
        boolean groundsmash = isTitanAttacking() && attackNumber() == GROUNDSMASH_NUM;
        boolean canRun = isRunning() && !groundsmash && !isTitanCrouching() && (!isArmed() || isBreaching());
        boolean limping = isLimping();
        double target = isTitanCrouching() ? 0.15 : canRun ? (isBreaching() && isMoving() ? 0.85 * chargeSpeedMultiplier() : 0.85)
                : limping ? 0.225 : isBreaching() ? 0.2 : 0.3;
        double step = speedLerp();
        speed = speed < target ? Math.min(speed + step, target) : Math.max(speed - step, target);
        double s = speed;
        if (isBlinded()) s *= 2.0 / 3.0;
        if (isHitSlowed()) s *= 0.5;
        // DAoT isInLimpPauseWindow: topallarken adım arasında durur
        int phase = tickCount % 40;
        if (limping && isMoving() && (phase < 4 || phase >= 20 && phase < 24)) s = 0.0;
        return (float) s;
    }

    @Override
    protected boolean steerRidden(Player player) {
        if (isTitanClimbing()) {
            if (Float.isNaN(climbTargetYaw)) climbTargetYaw = Math.round(player.getYRot() / 90.0F) * 90.0F;
            float yaw = getYRot() + Mth.wrapDegrees(climbTargetYaw - getYRot()) * 0.18F;
            setYRot(yaw);
            yRotO = yaw;
            yBodyRot = yaw;
            yBodyRotO = yaw;
            yHeadRot = yaw;
            yHeadRotO = yaw;
            return true;
        }
        if (isConsciousnessTransferActive()) return true;
        if (isArmed() && !isBreaching()) {
            float yaw = getYRot() + 0.5F * Mth.wrapDegrees(player.getYRot() - getYRot());
            setYRot(yaw);
            yBodyRot = yaw;
            yHeadRot = yaw;
            return true;
        }
        return false;
    }

    // ---------- Tik ----------

    @Override
    public void tick() {
        super.tick();
        int key = (isTitanCrouching() ? 2 : 0) | (isDismounting() ? 1 : 0);
        if (key != dimsKey) {
            dimsKey = key;
            refreshDimensions();
        }
        if (level().isClientSide()) {
            boolean crouch = isTitanCrouching();
            if (crouch != lastCrouch) {
                lastCrouch = crouch;
                crouchTransition = 6;
            } else if (crouchTransition > 0) {
                crouchTransition--;
            }
        }
        if (isTitanClimbing()) {
            climbAnimTicks++;
        } else {
            climbAnimTicks = 0;
            climbTargetYaw = Float.NaN;
        }
    }

    @Override
    protected void tickAbilities() {
        if (!(level() instanceof ServerLevel sl)) return;
        LivingEntity rider = getControllingPassenger();
        // Köylü titanında girdi yerine yapay zekâ (hücum sonrası toparlanma takılı kalmasın)
        boolean hasInput = rider != null ? Math.abs(rider.zza) > 0.01F || Math.abs(rider.xxa) > 0.01F : isVillagerTitan();
        countDown(STOMP_CD);
        countDown(KICK_CD);
        countDown(HEAVY_CD);
        // DAoT setSprinting: bacak zırhı kırılmadan, can azken, tırmanırken ya da bilinç aktarımında koşamaz
        if (isRunning() && (!isLegsShattered() || isLowHealth() || isTitanClimbing() || isConsciousnessTransferActive())) setFlag(RUNNING, false);
        if (isDefeated() || rider == null && !isVillagerTitan()) {
            if (isArmed()) entityData.set(ARMED, false);
            if (isBreaching()) entityData.set(BREACHING, false);
            if (isConsciousnessTransferActive()) entityData.set(CT_ACTIVE, false);
        }
        if (isConsciousnessTransferActive()) {
            setFlag(MOVING, false);
            setFlag(RUNNING, false);
            if (isArmed()) entityData.set(ARMED, false);
        }
        if (isImpaled() && isBreaching()) entityData.set(BREACHING, false);
        tickCharge(sl, hasInput);
        tickShatter(sl);
        if (isTitanAttacking() && attackNumber() == HEAVY_NUM && !heavyLungeDone && attackElapsed() >= 11) {
            heavyLungeDone = true;
            performHeavyLunge();
        }
        boolean canClimb = isClimbEnabled() && !isConsciousnessTransferActive() && !isDefeated() && !isIncapacitated() && !isImpaled()
                && !isDismounting() && !isTransforming() && !isTitanJumping() && !inJumpArc() && !isInChargeRecovery() && !isBreaching()
                && !isTitanAttacking() && !isGrabbing() && detectWallInFront();
        if (canClimb != isTitanClimbing()) entityData.set(CLIMBING, canClimb);
        if (!isGrabbing() && !isThrowing() && grabPhase() != 0) entityData.set(GRAB_PHASE, 0);
        tickThrow();
        tickEat();
        tickToss();
    }

    private void countDown(EntityDataAccessor<Integer> key) {
        int v = entityData.get(key);
        if (v > 0) entityData.set(key, v - 1);
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (key.equals(CT_ACTIVE)) refreshDimensions();
    }

    // ---------- Animasyon (DAoT ArmoredTitanEntity) ----------

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "movement_controller", 6, this::movementPredicate));
        controllers.add(new AnimationController<>(this, "action_controller", 6, this::actionPredicate));
        controllers.add(new AnimationController<>(this, "grab_arm_controller", 4, this::grabArmPredicate));
    }

    private PlayState grabArmPredicate(AnimationState<ZirhliTitan> state) {
        if (isTitanClimbing() || isConsciousnessTransferActive()) return PlayState.STOP;
        if (grabPhase() == 1) return state.setAndContinue(HOLD);
        return PlayState.STOP;
    }

    private double legAnimSpeed() {
        if (isBreaching() && isMoving() && !isRunning()) return 2.0 / 3.0;
        return isCharging() ? chargeSpeedMultiplier() : 1.0;
    }

    private PlayState movementPredicate(AnimationState<ZirhliTitan> state) {
        state.getController().transitionLength(crouchTransition > 0 ? 4 : 7);
        int num = attackNumber();
        boolean overridden = isDefeated() || isConsciousnessTransferActive() || isTransforming() || isDismounting() || isTitanJumping()
                || isTitanFalling() || isLanding() || isTitanClimbing() || isInChargeRecovery() || isThrowCharging() || isThrowing()
                || isEating() || isTossing() || hitReaction() > 0 || isTitanAttacking() && fullBodyAttack(num);
        if (legsWereOverridden && !overridden) state.getController().forceAnimationReset();
        legsWereOverridden = overridden;
        double target = legAnimSpeed();
        smoothedLegSpeed += (target - smoothedLegSpeed) * 0.15;
        if (Math.abs(smoothedLegSpeed - target) < 0.01) smoothedLegSpeed = target;
        state.getController().setAnimationSpeed(smoothedLegSpeed);
        if (isDefeated() || isConsciousnessTransferActive() || isTransforming() || isDismounting()) return PlayState.STOP;
        if (isTitanJumping() && !onGround()) return state.setAndContinue(JUMP);
        if (isTitanFalling()) return state.setAndContinue(FALLING_ANIM);
        if (isLanding()) return state.setAndContinue(LAND);
        if (isTitanClimbing()) return state.setAndContinue(CLIMB);
        if (isInChargeRecovery()) return state.setAndContinue(IDLE);
        if (isThrowCharging() || isThrowing() || isEating() || isTossing()) return state.setAndContinue(IDLE);
        if (isTitanCrouching()) return state.setAndContinue(isMoving() ? CROUCH_WALK : CROUCH_IDLE);
        if (isTitanAttacking() && (num == GROUNDSMASH_NUM || num == KICK_NUM)) return state.setAndContinue(IDLE);
        if (isMoving()) {
            if (isRunning()) {
                if (isBreaching()) return state.setAndContinue(RUN);
                if (!isArmed()) return state.setAndContinue(RUN_NORMAL);
            }
            return state.setAndContinue(isLowHealth() ? LIMP : WALK);
        }
        return state.setAndContinue(isLowHealth() ? LIMP_IDLE : IDLE);
    }

    private PlayState actionPredicate(AnimationState<ZirhliTitan> state) {
        state.getController().transitionLength(crouchTransition > 0 ? 4 : 7);
        state.getController().setAnimationSpeed(1.0);
        if (isDefeated()) return state.setAndContinue(DEATH);
        if (isConsciousnessTransferActive()) return state.setAndContinue(CT);
        if (isTransforming()) return state.setAndContinue(SHIFT);
        int cross = crossAnim();
        if (cross != 0) return state.setAndContinue(cross == CROSS_KICK ? KICK_IDLE : cross == CROSS_ROAR ? BLOCK : GROUNDSMASH_IDLE);
        if (isTitanClimbing()) return PlayState.STOP;
        if (isImpaled() && !isDismounting() && !isTitanAttacking()) return state.setAndContinue(IMPALED_ANIM);
        if (isLanding()) {
            state.getController().transitionLength(2);
            return state.setAndContinue(LAND);
        }
        if (isTitanJumping() && !onGround()) {
            state.getController().transitionLength(2);
            return state.setAndContinue(JUMP);
        }
        if (isTitanFalling()) {
            state.getController().transitionLength(4);
            return state.setAndContinue(FALLING_ANIM);
        }
        if (tossPhase() == 1) return state.setAndContinue(TOSS_AIM);
        if (tossPhase() == 2) return state.setAndContinue(TOSS_THROW);
        if (isThrowCharging()) return state.setAndContinue(THROW_CHARGE);
        if (isThrowing()) return state.setAndContinue(THROW);
        if (isEating()) return state.setAndContinue(EAT);
        if (isInChargeRecovery()) return state.setAndContinue(CHARGE_END);
        if (isTitanAttacking()) {
            int num = attackNumber();
            boolean wasMoving = entityData.get(WAS_MOVING);
            if (num == JAB_L_NUM || num == JAB_R_NUM) state.getController().transitionLength(2);
            return switch (num) {
                case 2 -> state.setAndContinue(ATTACK2);
                case GROUNDSMASH_NUM -> state.setAndContinue(wasMoving ? GROUNDSMASH : GROUNDSMASH_IDLE);
                case KICK_NUM -> state.setAndContinue(wasMoving ? KICK : KICK_IDLE);
                case HEAVY_NUM -> state.setAndContinue(HEAVY);
                case JAB_L_NUM -> state.setAndContinue(JAB_L);
                case JAB_R_NUM -> state.setAndContinue(JAB_R);
                default -> state.setAndContinue(ATTACK1);
            };
        }
        int hit = hitReaction();
        if (hit > 0) {
            return switch (hit) {
                case 2 -> state.setAndContinue(HIT_FRONT_RIGHT);
                case 3 -> state.setAndContinue(HIT_BACK_LEFT);
                case 4 -> state.setAndContinue(HIT_BACK_RIGHT);
                default -> state.setAndContinue(HIT_FRONT_LEFT);
            };
        }
        if (isDismounting()) return state.setAndContinue(DISMOUNT);
        if (isBreaching()) {
            if (isRunning() && isMoving()) {
                state.getController().setAnimationSpeed(chargeSpeedMultiplier());
                return state.setAndContinue(RUN_UPPER);
            }
            return state.setAndContinue(BLOCK);
        }
        if (isArmed()) return state.setAndContinue(isTitanCrouching() ? CROUCH_ARMED : ARMED_IDLE);
        if (isTitanCrouching()) return state.setAndContinue(isMoving() ? CROUCH_WALK_UPPER : CROUCH_IDLE_UPPER);
        if (isMoving()) {
            if (isRunning()) return state.setAndContinue(RUN_NORMAL_UPPER);
            return state.setAndContinue(isLowHealth() ? LIMP_UPPER : WALK_UPPER);
        }
        return state.setAndContinue(isLowHealth() ? LIMP_IDLE_UPPER : IDLE_UPPER);
    }

    public static int cdStomp() {
        return KbConfig.ticks(KbConfig.CD_STOMP);
    }

    public static int cdKick() {
        return KbConfig.ticks(KbConfig.CD_ZKICK);
    }

    public static int cdHeavy() {
        return KbConfig.ticks(KbConfig.CD_HEAVY);
    }
}
