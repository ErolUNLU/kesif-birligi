package com.kesifbirligi;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.ForgeMod;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.core.animation.AnimationController;
import software.bernie.geckolib.core.animation.AnimationState;
import software.bernie.geckolib.core.animation.RawAnimation;
import software.bernie.geckolib.core.object.PlayState;

import javax.annotation.Nullable;

/**
 * Saldırı Titanı (DAoT AttackTitanEntity). Can 400, ense 3 vuruş, 15 boyunda (eğilince 10).
 * Sol tık: 2 vuruşluk kombo; sağ tık basılıyken silahlı duruş (önden gelen titan vuruşları yarıya iner, sol tık sağ-sol
 * direk). Yetenekler: 1 yere vurma, 2 tekme, 3 korunma, 6 kol sertleştirme (Zırh İksiri ister; sertken duvara
 * tırmanır), 7 tutma (tutarken sağ tık + sol tık fırlatır, eğilip sol tık yer). 4 ve 9 DAoT'ta da işlevsiz.
 */
public class SaldiriTitan extends ShifterTitan {
    private static final RawAnimation IDLE = RawAnimation.begin().thenLoop("idle");
    private static final RawAnimation WALK = RawAnimation.begin().thenLoop("walk");
    private static final RawAnimation RUN = RawAnimation.begin().thenLoop("run");
    private static final RawAnimation IDLE_UPPER = RawAnimation.begin().thenLoop("idle_upper");
    private static final RawAnimation WALK_UPPER = RawAnimation.begin().thenLoop("walk_upper");
    private static final RawAnimation RUN_UPPER = RawAnimation.begin().thenLoop("run_upper");
    private static final RawAnimation DISMOUNT_CROUCH = RawAnimation.begin().thenLoop("dismount_crouch");
    private static final RawAnimation ATTACK1 = RawAnimation.begin().thenPlayAndHold("attack1");
    private static final RawAnimation ATTACK2 = RawAnimation.begin().thenPlayAndHold("attack2");
    private static final RawAnimation JAB_L = RawAnimation.begin().thenPlayAndHold("jab_l");
    private static final RawAnimation JAB_R = RawAnimation.begin().thenPlayAndHold("jab_r");
    private static final RawAnimation PROTECT = RawAnimation.begin().thenPlayAndHold("protect");
    private static final RawAnimation DEATH = RawAnimation.begin().thenPlayAndHold("death");
    private static final RawAnimation GROUNDSMASH = RawAnimation.begin().thenPlayAndHold("graundsmash");
    private static final RawAnimation GROUNDSMASH_IDLE = RawAnimation.begin().thenPlayAndHold("idlegraundsmash");
    private static final RawAnimation KICK = RawAnimation.begin().thenPlayAndHold("kick");
    private static final RawAnimation KICK_IDLE = RawAnimation.begin().thenPlayAndHold("idlekick");
    private static final RawAnimation SHIFT = RawAnimation.begin().thenPlayAndHold("shift");
    private static final RawAnimation DISMOUNT = RawAnimation.begin().thenLoop("dismount");
    private static final RawAnimation ARMED_IDLE = RawAnimation.begin().thenLoop("armedidle");
    private static final RawAnimation CROUCH_IDLE = RawAnimation.begin().thenLoop("crouchidle");
    private static final RawAnimation CROUCH_WALK = RawAnimation.begin().thenLoop("crouchwalk");
    private static final RawAnimation CROUCH_WALK_UPPER = RawAnimation.begin().thenLoop("crouchwalk_upper");
    private static final RawAnimation CROUCH_IDLE_UPPER = RawAnimation.begin().thenLoop("crouchidle_upper");
    private static final RawAnimation CROUCH_ARMED = RawAnimation.begin().thenLoop("croucharmed");
    private static final RawAnimation JUMP = RawAnimation.begin().thenPlayAndHold("jump");
    private static final RawAnimation FALLING = RawAnimation.begin().thenLoop("falling");
    private static final RawAnimation LAND = RawAnimation.begin().thenPlayAndHold("land");
    private static final RawAnimation CLIMB = RawAnimation.begin().thenLoop("climb");
    private static final RawAnimation HOLD = RawAnimation.begin().thenLoop("hold");
    private static final RawAnimation THROW_CHARGE = RawAnimation.begin().thenLoop("throw_charge");
    private static final RawAnimation THROW = RawAnimation.begin().thenPlayAndHold("throw");
    private static final RawAnimation EAT = RawAnimation.begin().thenPlayAndHold("eat");
    private static final RawAnimation ROAR = RawAnimation.begin().thenPlayAndHold("roar");
    private static final RawAnimation PUNCH = RawAnimation.begin().thenPlayAndHold("punch");
    private static final RawAnimation IMPALED_ANIM = RawAnimation.begin().thenLoop("impaled");
    private static final RawAnimation KNOCKED_ANIM = RawAnimation.begin().thenPlayAndHold("knocked");
    /** Başka gücün yetenekleri: Zırhlı'nın hücum koşusu ve bilinç aktarımı (Zırhlı animasyonlarından aktarıldı). */
    private static final RawAnimation CROSS_CHARGE_ANIM = RawAnimation.begin().thenLoop("cross_charge");
    private static final RawAnimation CROSS_CHARGE_UPPER = RawAnimation.begin().thenLoop("cross_charge_upper");
    private static final RawAnimation CROSS_CT_ANIM = RawAnimation.begin().thenLoop("cross_ct");

    private static final EntityDataAccessor<Boolean> ARMED = SynchedEntityData.defineId(SaldiriTitan.class, EntityDataSerializers.BOOLEAN);
    /** 0 yok, 1 eller sert, 2 eller sert ve tırmanıyor. */
    private static final EntityDataAccessor<Integer> HARDENING = SynchedEntityData.defineId(SaldiriTitan.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> CLIMBING = SynchedEntityData.defineId(SaldiriTitan.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> PROTECTING = SynchedEntityData.defineId(SaldiriTitan.class, EntityDataSerializers.BOOLEAN);
    /** 0 yok, 1 tutuyor, 2 fırlatmaya hazırlanıyor, 3 fırlatıyor, 4 yiyor. */
    private static final EntityDataAccessor<Integer> GRAB_PHASE = SynchedEntityData.defineId(SaldiriTitan.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> FULLY_DISMOUNTED = SynchedEntityData.defineId(SaldiriTitan.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> WAS_MOVING = SynchedEntityData.defineId(SaldiriTitan.class, EntityDataSerializers.BOOLEAN);
    /** Binicinin Zırh İksiri içmiş olup olmadığı (yetenek çubuğunda 6. yuva kilidi için). */
    private static final EntityDataAccessor<Boolean> RIDER_HARDENING = SynchedEntityData.defineId(SaldiriTitan.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> ROARING = SynchedEntityData.defineId(SaldiriTitan.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> WALLING = SynchedEntityData.defineId(SaldiriTitan.class, EntityDataSerializers.BOOLEAN);
    /** Saldırı varyantı: 0 Eren, 1 Grisha, 2 Kruger, 3 Antik (Spring DAoT modelleri; sadece görünüş). */
    private static final EntityDataAccessor<Integer> ATTACK_VARIANT = SynchedEntityData.defineId(SaldiriTitan.class, EntityDataSerializers.INT);
    public static final String[] VARIANT_NAMES = {"Eren", "Grisha", "Kruger", "Antik"};
    private static final String[] VARIANT_MODELS = {"attacktitan2", "attack2titan", "attack3titan", "attack4titan"};
    private static final String[] VARIANT_TAGS = {null, "attack_variant_grisha", "attack_variant_kruger", "attack_variant_antik"};

    public static final int GROUNDSMASH_NUM = 3, KICK_NUM = 4, PROTECT_NUM = 5, PUNCH_NUM = 6, JAB_L_NUM = 10, JAB_R_NUM = 11;
    /** DAoT triggerRoar: 93 tick kükreme. */
    private static final int ROAR_TICKS = 93;
    private static final int ABILITY_TICKS = 35, JAB_TICKS = 20;
    private static final int THROW_TICKS = 20, THROW_LAUNCH_TICK = 12, EAT_TICKS = 60, EAT_DROP_TICK = 24, EAT_DAMAGE_TICK = 30;
    public static final int HARDENING_TRANSITION_TICKS = 20;
    private static final EntityDimensions STANDING = EntityDimensions.scalable(3.0F, 15.0F);
    private static final EntityDimensions CROUCHING_DIMS = EntityDimensions.scalable(3.0F, 10.0F);
    private static final EntityDimensions DISMOUNTED_DIMS = EntityDimensions.scalable(3.0F, 7.5F);

    private boolean nextJabRight;
    private int throwTicks, eatTicks, climbAnimTicks, roarTicks;
    private boolean eatDropDone, eatDamageDone;
    private float climbTargetYaw = Float.NaN;
    private double rideForward = 1.0, speed = 0.3;
    private int dimsKey = -1;
    /** Yürüyüş adımı: DAoT anahtar karelerine göre (ilk 23, sonra 15 ve 30 tickte bir). */
    private int stepCount;
    // İstemci: eğilme geçişi ve sertleşme geçişi
    private boolean lastCrouch;
    private int crouchTransition;
    private int displayedHardening, previousHardening;
    private long hardeningStart = -1L;
    private boolean hardeningSynced;

    public SaldiriTitan(EntityType<? extends Monster> type, Level level) {
        super(type, level);
        setMaxUpStep(4.0F);
    }

    /** DAoT AttackTitanEntity.createAttributes: can 400, yerçekimi 0,5. */
    public static AttributeSupplier.Builder createAttackAttributes() {
        return Monster.createMonsterAttributes().add(Attributes.MAX_HEALTH, 400.0).add(Attributes.MOVEMENT_SPEED, 0.85)
                .add(Attributes.ATTACK_DAMAGE, 15.0).add(Attributes.FOLLOW_RANGE, 48.0).add(Attributes.KNOCKBACK_RESISTANCE, 1.0)
                .add(ForgeMod.ENTITY_GRAVITY.get(), 0.5);
    }

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        entityData.define(ARMED, false);
        entityData.define(HARDENING, 0);
        entityData.define(CLIMBING, false);
        entityData.define(PROTECTING, false);
        entityData.define(GRAB_PHASE, 0);
        entityData.define(FULLY_DISMOUNTED, false);
        entityData.define(WAS_MOVING, false);
        entityData.define(RIDER_HARDENING, false);
        entityData.define(ROARING, false);
        entityData.define(WALLING, false);
        entityData.define(ATTACK_VARIANT, 0);
    }

    public int attackVariant() {
        return Math.max(0, Math.min(VARIANT_MODELS.length - 1, entityData.get(ATTACK_VARIANT)));
    }

    public void setAttackVariant(int variant) {
        entityData.set(ATTACK_VARIANT, Math.max(0, Math.min(VARIANT_MODELS.length - 1, variant)));
    }

    /** Oyuncu ya da köylünün seçili Saldırı varyantı (etiketinde saklanır). */
    public static int variantOf(net.minecraft.world.entity.Entity e) {
        for (int i = VARIANT_TAGS.length - 1; i >= 1; i--) {
            if (e.getTags().contains(VARIANT_TAGS[i])) return i;
        }
        return 0;
    }

    public static void setVariantTag(net.minecraft.world.entity.Entity e, int variant) {
        for (String tag : VARIANT_TAGS) {
            if (tag != null) e.removeTag(tag);
        }
        if (variant > 0 && variant < VARIANT_TAGS.length) e.addTag(VARIANT_TAGS[variant]);
    }

    @Override
    public void addAdditionalSaveData(net.minecraft.nbt.CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("AttackVariant", attackVariant());
    }

    @Override
    public void readAdditionalSaveData(net.minecraft.nbt.CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.contains("AttackVariant")) setAttackVariant(tag.getInt("AttackVariant"));
    }

    // ---------- Tür ayarları ----------

    @Override
    public String titanName() {
        return "Saldırı Titanı";
    }

    @Override
    public String modelName() {
        return VARIANT_MODELS[attackVariant()];
    }

    /** Varyantlar da Saldırı Titanı'nın kendi animasyonlarını kullanır. */
    @Override
    public String animationName() {
        return "attacktitan2";
    }

    /** DAoT AttackTitanModel.textureFor: sert eller (tırmanırken de el dokusu, ayak dokusu yok). */
    @Override
    public String textureName() {
        return textureFor(attackVariant(), displayedHardening());
    }

    /** Varyantın dokusu: sertleşince elleri ve bilekleri kristal (her varyantın kendi sertleşmiş el dokusu). */
    public static String textureFor(int variant, int mode) {
        if (variant <= 0 || variant >= VARIANT_MODELS.length) return textureFor(mode);
        return mode == 0 ? VARIANT_MODELS[variant] : VARIANT_MODELS[variant] + "_hardened_hands";
    }

    public static String textureFor(int mode) {
        return mode == 0 ? "attacktitan2" : "attacktitan2_hardened_hands";
    }

    @Override
    public float visualHeight() {
        return 15.0F;
    }

    /** DAoT ShifterTitan.cameraHeight: bedenin boyu. */
    @Override
    public float cameraHeight() {
        return getBbHeight();
    }

    @Override
    protected double configHealth() {
        return KbConfig.d(KbConfig.HP_SALDIRI);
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
        return 0.95;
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
            case 1 -> 20;
            case 2 -> 18;
            case GROUNDSMASH_NUM, KICK_NUM -> ABILITY_TICKS;
            case PUNCH_NUM -> 20;
            case JAB_L_NUM, JAB_R_NUM -> JAB_TICKS;
            case PROTECT_NUM -> Integer.MAX_VALUE;
            default -> 20;
        };
    }

    @Override
    protected int attackEffectTick(int attack) {
        return switch (attack) {
            case 1 -> 14;
            case 2 -> 12;
            case GROUNDSMASH_NUM -> 14;
            case KICK_NUM -> 18;
            case PUNCH_NUM -> 8;
            case JAB_L_NUM, JAB_R_NUM -> 10;
            case PROTECT_NUM -> Integer.MAX_VALUE;
            default -> 10;
        };
    }

    @Override
    protected float damageMultiplier() {
        return 1.0F;
    }

    @Override
    protected float titanMultiplier() {
        // Saldırı'nın vuruşları titanlar arasında en güçlüsü (dev Kurucu kendi çarpanını kullanır)
        return this instanceof KurucuDevTitan ? damageMultiplier() : 1.5F;
    }

    @Override
    protected double reachScale() {
        return 1.0;
    }

    @Override
    protected boolean canCrouch() {
        return true;
    }

    /** Binici başın hizasında (bedenin tepesi); çıkış duruşunda ensenin biraz altında. */
    @Override
    protected double riderHeight(boolean dismounting) {
        if (dismounting) return CROUCHING_DIMS.height - 1.2;
        return isTitanCrouching() ? CROUCHING_DIMS.height : STANDING.height;
    }

    /** DAoT positionRider: binici 1 blok önde, tırmanırken 3 blok geride, çıkışta 2 blok önde (yumuşak geçiş). */
    @Override
    protected double riderForward(boolean dismounting) {
        double target = isTitanClimbing() ? -3.0 : 1.0;
        if (dismounting) target += 1.0;
        rideForward += (target - rideForward) * 0.15;
        if (Math.abs(rideForward - target) < 0.01) rideForward = target;
        return rideForward;
    }

    @Override
    protected Vec3 napeModel() {
        return new Vec3(0.0, 207.32163 / 16.0, 15.43737 / 16.0);
    }

    @Override
    protected Vec3 eyeModel() {
        return new Vec3(0.0, 225.32163 / 16.0, -14.56263 / 16.0);
    }

    /** Elde tutulan varlık sağ elin kavrama kemiğinde durur. */
    @Override
    protected Vec3 mouthModel() {
        return new Vec3(28.29846 / 16.0, 105.46871 / 16.0, 2.4523 / 16.0);
    }

    @Override
    public String grabBoneName() {
        return "grab_hitbox";
    }

    /** DAoT: koşarken her 6 tickte bir; yürürken ilk adım 23, sonra sırayla 15 ve 30 tickte bir. */
    @Override
    protected int stompInterval(boolean running) {
        if (running) return 6;
        stepCount++;
        return stepCount == 1 ? 23 : stepCount % 2 == 0 ? 15 : 30;
    }

    @Override
    protected boolean fullBodyAttack(int num) {
        return num == GROUNDSMASH_NUM || num == KICK_NUM || num == PROTECT_NUM || num == PUNCH_NUM;
    }

    @Override
    protected boolean heavyHit(int num) {
        return num == GROUNDSMASH_NUM || num == PUNCH_NUM;
    }

    @Override
    protected float attackStamina(int num) {
        return num == GROUNDSMASH_NUM || num == KICK_NUM || num == PUNCH_NUM ? KbConfig.f(KbConfig.ST_ABILITY) : KbConfig.f(KbConfig.ST_HIT);
    }

    @Override
    public String markType() {
        return "attack";
    }

    @Override
    public EntityDimensions getDimensions(Pose pose) {
        if (entityData == null) return STANDING;
        if (entityData.get(FULLY_DISMOUNTED)) return DISMOUNTED_DIMS;
        return isTitanCrouching() || isDismounting() ? CROUCHING_DIMS : STANDING;
    }

    /** Alt sınıfın yeteneği için oynayan animasyon (Kurucu II: dev tekme, kükreme), yoksa null. */
    @javax.annotation.Nullable
    protected RawAnimation abilityAnimation() {
        return null;
    }

    protected double abilityAnimationSpeed() {
        return 1.0;
    }

    @Override
    protected void aiGuard(boolean on) {
        setArmed(on);
    }

    @Override
    protected void onGuardBroken() {
        entityData.set(ARMED, false);
        cancelProtect();
    }

    @Override
    public boolean isGuarding() {
        return isArmed() || isProtecting();
    }

    // ---------- Durumlar ----------

    @Override
    public boolean isArmed() {
        return entityData.get(ARMED);
    }

    @Override
    public boolean isArmsHardened() {
        return entityData.get(HARDENING) != 0;
    }

    public int hardeningMode() {
        return entityData.get(HARDENING);
    }

    public boolean isTitanClimbing() {
        return entityData.get(CLIMBING);
    }

    public boolean isProtecting() {
        return entityData.get(PROTECTING);
    }

    public int grabPhase() {
        return entityData.get(GRAB_PHASE);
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

    public boolean isFullyDismounted() {
        return entityData.get(FULLY_DISMOUNTED);
    }

    public boolean isRoaring() {
        return entityData.get(ROARING);
    }

    public boolean isWalling() {
        return entityData.get(WALLING);
    }

    /** Kükreme ya da duvar örme: titan yerinde kalır, başka bir şey yapamaz. */
    protected boolean busyPose() {
        return isRoaring() || isWalling();
    }

    public boolean riderHasHardening() {
        return entityData.get(RIDER_HARDENING);
    }

    @Override
    protected boolean holdsGrabLoose() {
        return isEating();
    }

    @Override
    protected boolean riddenInputBlocked() {
        return isProtecting() || busyPose();
    }

    /** Çıkış duruşunda titan kullanıcısı tam ensede durur: belden yukarısı ensenin dışında. */
    @Override
    protected Vec3 dismountRiderPos(Entity rider) {
        if (!isShifter(rider)) return null;
        return new Vec3(nape.getX(), nape.getY() + nape.getBbHeight() / 2.0 - 1.5, nape.getZ());
    }

    // ---------- Kükreme (DAoT triggerRoar, tuşu R) ----------

    @Override
    protected void roarInput() {
        if (level().isClientSide() || busyPose() || isKnocked() || isDefeated() || isIncapacitated() || isTransforming() || isDismounting()
                || isTitanAttacking() || isTitanClimbing() || isGrabbing() || !onGround()) return;
        entityData.set(ROARING, true);
        roarTicks = ROAR_TICKS;
        level().playSound(null, getX(), getEyeY(), getZ(), Titans.sound("shifter.attack_roar"), SoundSource.HOSTILE, 8.0F, 1.0F);
        roarFreeze();
    }

    @Override
    protected boolean crouchBlocked() {
        return (isTitanAttacking() && fullBodyAttack(attackNumber())) || isGrabbing() || isThrowing() || isThrowCharging();
    }

    @Override
    protected void onFullDismount() {
        // DAoT usesKneelDismount: boş beden diz çöker, yere vurur
        setFlag(DISMOUNTING, false);
        entityData.set(FULLY_DISMOUNTED, true);
        stomp();
    }

    /** DAoT setArmed: sağ tık; bir şey tutarken fırlatmaya hazırlanır / vazgeçer. */
    private void setArmed(boolean armed) {
        if (armed && isGuardBroken()) armed = false; // gardı kırıkken korunamaz
        entityData.set(ARMED, armed);
        if (isGrabbing()) {
            int phase = grabPhase();
            if (armed && phase == 1) entityData.set(GRAB_PHASE, 2);
            else if (!armed && phase == 2) entityData.set(GRAB_PHASE, 1);
        }
    }

    @Override
    protected void useInput(boolean down) {
        if (isDefeated()) down = false;
        setArmed(down);
    }

    // ---------- Sol tık (DAoT triggerAttack) ----------

    @Override
    public void triggerAttack() {
        if (knockedInput()) return;
        if (isDefeated() || isIncapacitated() || busyPose()) return;
        if (isProtecting()) {
            cancelProtect();
            return;
        }
        if (isGrabbing() || isThrowing() || isEating()) {
            if (isThrowing() || isEating()) return;
            // Shift basılıyken sol tık: yer (elinde biri varken eğilme kapalı, tuşa bakılır)
            if (crouchHeld()) startEat();
            else if (grabPhase() == 2) startThrow();
            return;
        }
        if (attackOnCooldown() || isTransforming() || isDismounting()) return;
        entityData.set(WAS_MOVING, isMoving());
        if (isArmed()) {
            int jab = nextJabRight ? JAB_R_NUM : JAB_L_NUM;
            nextJabRight = !nextJabRight;
            beginAttack(jab, JAB_TICKS);
            return;
        }
        int next = nextUnarmedAttack();
        beginAttack(next, attackTicks(next));
    }

    /** Silahsız sol tıkta sıradaki vuruş (Dişi Titan'ın kendi kombosu var). */
    protected int nextUnarmedAttack() {
        return nextComboAttack();
    }

    // ---------- Yetenekler (DAoT triggerAbility) ----------

    @Override
    public void ability(ServerPlayer player, int slot, int target) {
        if (level().isClientSide() || knockedInput() || isDefeated() || busyPose()) return;
        // DAoT handleTitanAbility: 6 ve 9 Zırh İksiri ister
        if ((slot == 6 || slot == 8 || slot == 9) && !(player != null ? Titans.hasHardening(player) : villagerHardening())) {
            if (player != null) player.sendSystemMessage(Component.literal("§cBu yetenek için önce Zırh İksiri içmelisin."));
            return;
        }
        if (isTransforming() || isDismounting()) return;
        if (slot == 6) {
            // Basılı tutunca (istemci target -2 gönderir) kristal siper; kısa basınca kol sertleşmesi
            if (target == SIPER_HOLD) startSiper(player);
            else toggleHardening(player);
            return;
        }
        if (isTitanClimbing()) return;
        if (slot == 7) {
            if (isThrowing() || isEating()) return;
            if (isGrabbing()) {
                releaseGrabbed();
            } else {
                tryGrabNearest();
            }
            return;
        }
        if (slot == 8) {
            if (player == null) return; // köylü titanı kendiliğinden kale örmez (titan çöker)
            if (isGrabbing() || isThrowing() || isEating() || attackOnCooldown() || !onGround()) return;
            if (isProtecting()) cancelProtect();
            startWall(player);
            return;
        }
        if (slot == 3 && isProtecting()) {
            cancelProtect();
            return;
        }
        if (isProtecting()) cancelProtect();
        if (attackOnCooldown()) return;
        entityData.set(WAS_MOVING, isMoving());
        switch (slot) {
            case 1 -> beginAttack(GROUNDSMASH_NUM, ABILITY_TICKS);
            case 2 -> beginAttack(KICK_NUM, ABILITY_TICKS);
            // Ağır yumruk: DAoT'ta simgesi var ama işlevsizdi; modeldeki "punch" animasyonuyla tek, sert yumruk
            case 4 -> beginAttack(PUNCH_NUM, 20);
            case 3 -> startProtect();
            default -> {
            }
        }
    }

    /** Korunma duruşu (Saldırı 3, Dişi 5). */
    protected void startProtect() {
        if (isGuardBroken()) return; // gardı kırıkken korunamaz
        entityData.set(WAS_MOVING, isMoving());
        entityData.set(PROTECTING, true);
        beginAttack(PROTECT_NUM, Integer.MAX_VALUE);
    }

    /** Köylü yapay zekâsı için korunma yuvası. */
    public int protectSlot() {
        return 3;
    }

    /** Yerinde durup kükreme (animasyon süresi kadar). */
    protected void beginRoar(int ticks) {
        entityData.set(ROARING, true);
        roarTicks = ticks;
    }

    /** Saldırı başlarken titan yürüyor muydu (yürürken/dururken farklı animasyon). */
    protected boolean wasMovingOnAttack() {
        return entityData.get(WAS_MOVING);
    }

    protected void setWasMovingOnAttack(boolean moving) {
        entityData.set(WAS_MOVING, moving);
    }

    protected void cancelProtect() {
        if (!isProtecting()) return;
        entityData.set(PROTECTING, false);
        stopAttack();
    }

    /** DAoT toggleHardening: kollar sertleşir/çözülür, 10 dayanıklılık. */
    private void toggleHardening(ServerPlayer rider) {
        entityData.set(HARDENING, isArmsHardened() ? 0 : 1);
        level().playSound(null, getX(), getY() + 5.0, getZ(), SoundEvents.TURTLE_EGG_BREAK, SoundSource.HOSTILE, 4.0F, 0.5F);
        drainStamina(10.0F);
    }

    // ---------- Vuruş anı ----------

    @Override
    protected void attackImpact(int num) {
        if (num == KICK_NUM) {
            performKick();
            return;
        }
        super.attackImpact(num);
        if (num == PUNCH_NUM) impactShake(0.6F);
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
            float dmg = target instanceof ShifterTitan ? KbConfig.f(KbConfig.KICK_SALDIRI) / 2.0F : KbConfig.f(KbConfig.KICK_SALDIRI);
            dmg *= damageMultiplier();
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

    // ---------- Tutma, fırlatma, yeme (DAoT grab) ----------

    /** DAoT tryGrabNearest: önündeki 10 blok içinde en çok önde ve en yakın canlı. */
    protected void tryGrabNearest() {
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

    protected void releaseGrabbed() {
        releaseGrab();
        entityData.set(GRAB_PHASE, 0);
    }

    // ---- Köylü titanı yapay zekâsı ----

    @Override
    protected void aiGrab() {
        if (!isGrabbing() && !isThrowing() && !isEating()) tryGrabNearest();
    }

    @Override
    protected void aiThrow() {
        if (!isGrabbing() || isThrowing() || isEating()) return;
        int phase = grabPhase();
        if (phase != 1 && phase != 2) return;
        entityData.set(GRAB_PHASE, 3);
        throwTicks = 0;
    }

    @Override
    protected void aiEat() {
        startEat();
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

    /** DAoT launchGrabbedEntity: kameranın baktığı yöne 4,2 hızla fırlatır. */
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
        double len = Math.sqrt(ax * ax + ay * ay + az * az);
        if (len > 0.001) {
            ax /= len;
            ay /= len;
            az /= len;
        }
        releaseGrab();
        double horiz = Math.sqrt(ax * ax + az * az);
        double lx, lz;
        if (horiz > 0.001) {
            lx = getX() + ax / horiz * 7.0;
            lz = getZ() + az / horiz * 7.0;
        } else {
            double fy = Math.toRadians(getYRot());
            lx = getX() - Math.sin(fy) * 7.0;
            lz = getZ() + Math.cos(fy) * 7.0;
        }
        grabbed.noPhysics = false;
        grabbed.setNoGravity(false);
        grabbed.teleportTo(lx, getY() + 12.0, lz);
        double speed = 4.2;
        grabbed.setDeltaMovement(ax * speed, ay * speed + 0.8, az * speed);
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
            if (grabbed.getVehicle() == this) {
                // Elden ağza düşer: binmeden çıkar ama tutuluyor sayılır (holdsGrabLoose)
                dropGrabbedKeepHold(grabbed);
            }
        }
        if (eatTicks >= EAT_DAMAGE_TICK && !eatDamageDone) {
            eatDamageDone = true;
            if (grabbed instanceof LivingEntity living) Titans.eat(this, living, KbConfig.f(KbConfig.EAT_SALDIRI));
            level().playSound(null, getX(), getY() + 8.0, getZ(), SoundEvents.PLAYER_ATTACK_CRIT, SoundSource.HOSTILE, 4.0F, 0.4F);
        }
        if (eatTicks >= EAT_TICKS) {
            releaseGrab();
            entityData.set(GRAB_PHASE, 0);
            eatTicks = 0;
        }
    }

    // ---------- Tırmanma (DAoT: sert kollarla duvara doğru yürüyünce) ----------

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

    // ---------- Sürüş ----------

    /** DAoT getRiddenSpeed: yürüme 0,3 (DAoT varyant temposu ile 0,2), koşma 0,85, eğilme 0,15. */
    @Override
    protected float getRiddenSpeed(Player player) {
        if (isLanding() || isDefeated() || isKnocked() || busyPose() || isThrowCharging() || isThrowing() || isEating()) {
            speed = 0.0;
            return 0.0F;
        }
        boolean groundsmash = isTitanAttacking() && attackNumber() == GROUNDSMASH_NUM;
        boolean canRun = isRunning() && !groundsmash && !isArmed() && !isTitanCrouching();
        double target = isTitanCrouching() ? 0.15 : canRun ? 0.85 : 0.3;
        double step = speedLerp();
        speed = speed < target ? Math.min(speed + step, target) : Math.max(speed - step, target);
        if (isBlinded()) speed *= 2.0 / 3.0;
        if (!canRun && !isTitanCrouching()) speed /= 1.5;
        // DAoT applyHitSlow: vurulunca bir süre yarı hız
        return (float) (isHitSlowed() ? speed * 0.5 : speed);
    }

    /** DAoT tickRidden: tırmanırken duvara (90 derecelik yönlere), silahlıyken kameraya döner. */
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
        if (isArmed()) {
            float yaw = getYRot() + 0.5F * Mth.wrapDegrees(player.getYRot() - getYRot());
            setYRot(yaw);
            yBodyRot = yaw;
            yHeadRot = yaw;
            return true;
        }
        return false;
    }

    // ---------- Kristal kale (8. yuva): titanın durduğu yerde, etrafını saran sertleşmiş duvar ----------

    private final java.util.List<KristalKale.Cell> wallCells = new java.util.ArrayList<>();
    private int wallTick, wallPlaced, wallTicks = 50;
    private boolean wallCollapse;
    private double wallOuter;

    /** Saldırı Titanı: 12 blok yüksek, 2 kalın, iç yarıçap 5; bütün gücünü verir, sonunda çöker. */
    /** Sertleşme tuşu basılı tutuldu: kristal siper. */
    public static final int SIPER_HOLD = -2;
    private static final int SIPER_TICKS = 40;
    private boolean wallSiper;
    private int siperCooldown;

    public int siperCooldown() {
        return siperCooldown;
    }

    /** Diz çöküp yumruğunu yere vurur; önünde yelpaze gibi açılan dallı kristal siper büyür. */
    private void startSiper(ServerPlayer player) {
        if (isGrabbing() || isThrowing() || isEating() || isWalling() || attackOnCooldown() || !onGround()) return;
        if (siperCooldown > 0) {
            tell(player, "§cKristal siper hazır değil: §f" + (siperCooldown + 19) / 20 + " sn");
            return;
        }
        if (isProtecting()) cancelProtect();
        double yaw = Math.toRadians(getYRot());
        Vec3 forward = new Vec3(-Math.sin(yaw), 0.0, Math.cos(yaw));
        Vec3 origin = position().add(forward.scale(getBbWidth() / 2.0 + 3.0));
        java.util.List<KristalKale.Cell> cells = KristalKale.planSiper(level(), origin, getYRot(), 1.0, random);
        AABB body = getBoundingBox();
        cells.removeIf(c -> new AABB(c.pos()).intersects(body));
        if (cells.isEmpty()) {
            tell(player, "§cBurada siper örecek yer yok.");
            return;
        }
        wallCells.clear();
        wallCells.addAll(cells);
        wallTick = 0;
        wallPlaced = 0;
        wallTicks = SIPER_TICKS;
        wallCollapse = false;
        wallSiper = true;
        entityData.set(WALLING, true);
        entityData.set(WAS_MOVING, false);
        siperCooldown = KbConfig.ticks(KbConfig.CD_SIPER);
        drainStamina(KbConfig.f(KbConfig.SIPER_STAMINA));
        level().playSound(null, getX(), getY(), getZ(), SoundEvents.GENERIC_EXPLODE, SoundSource.HOSTILE, 3.0F, 0.6F);
        level().playSound(null, getX(), getY(), getZ(), SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.HOSTILE, 6.0F, 0.5F);
        impactShake(0.8F);
    }

    private void startWall(ServerPlayer player) {
        // Kurucu gücü olan (Saldırı bedeninde) çökmez, kalenin dışına çıkıp devam eder
        boolean founder = Titans.powersOf(player.server, player.getUUID()).contains(TitanPowers.Power.KURUCU);
        startFortress(player, 5, 12, 2, 50, !founder);
    }

    /** Titanın etrafında kristal kale örmeye başlar (KristalKale planı, alttan yukarı büyür). */
    protected boolean startFortress(ServerPlayer player, int innerRadius, int height, int thickness, int ticks, boolean collapse) {
        java.util.List<KristalKale.Cell> cells = KristalKale.plan(level(), position(), innerRadius, height, thickness, getYRot(), random);
        AABB body = getBoundingBox();
        cells.removeIf(c -> new AABB(c.pos()).intersects(body));
        if (cells.isEmpty()) {
            player.displayClientMessage(Component.literal("§cBurada kale örecek yer yok."), true);
            return false;
        }
        wallCells.clear();
        wallCells.addAll(cells);
        wallTick = 0;
        wallPlaced = 0;
        wallTicks = ticks;
        wallCollapse = collapse;
        wallSiper = false;
        wallOuter = KristalKale.outerReach(innerRadius, height, thickness);
        entityData.set(WALLING, true);
        entityData.set(WAS_MOVING, false);
        level().playSound(null, getX(), getY() + 5.0, getZ(), SoundEvents.TURTLE_EGG_BREAK, SoundSource.HOSTILE, 4.0F, 0.5F);
        level().playSound(null, getX(), getY(), getZ(), SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.HOSTILE, 6.0F, 0.5F);
        return true;
    }

    private void tickWall() {
        if (!isWalling()) return;
        if (!(level() instanceof net.minecraft.server.level.ServerLevel sl)) return;
        // Ense kesilirse ya da titan bırakılırsa kale yarım kalır
        if (isDefeated() || isIncapacitated() || isDismounting() || getShifter() == null || wallCells.isEmpty()) {
            entityData.set(WALLING, false);
            wallCells.clear();
            return;
        }
        wallTick++;
        if (wallSiper && wallTick % 3 == 0) {
            // Siper örülürken titanın üstünde kristal parçacıkları ve parlama
            sl.sendParticles(new net.minecraft.core.particles.BlockParticleOption(net.minecraft.core.particles.ParticleTypes.BLOCK,
                    KesifBirligi.HARDENED_CRYSTAL_BLOCK.get().defaultBlockState()), getX(), getY() + getBbHeight() * 0.5, getZ(), 12,
                    getBbWidth() * 0.5, getBbHeight() * 0.4, getBbWidth() * 0.5, 0.05);
            sl.sendParticles(net.minecraft.core.particles.ParticleTypes.END_ROD, getX(), getY() + getBbHeight() * 0.5, getZ(), 4,
                    getBbWidth() * 0.5, getBbHeight() * 0.4, getBbWidth() * 0.5, 0.02);
        }
        int target = Math.min(wallCells.size(), (int) Math.ceil(wallCells.size() * (wallTick / (double) wallTicks)));
        BlockPos last = KristalKale.place(sl, wallCells, wallPlaced, target, random);
        wallPlaced = target;
        if (last != null && wallTick % 3 == 0) {
            sl.playSound(null, last, SoundEvents.AMETHYST_CLUSTER_PLACE, SoundSource.BLOCKS, 4.0F, 0.5F + random.nextFloat() * 0.3F);
            sl.playSound(null, last, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS, 4.0F, 0.4F + random.nextFloat() * 0.4F);
        }
        if (wallTick % 10 == 0) {
            sl.playSound(null, getX(), getY(), getZ(), SoundEvents.GLASS_BREAK, SoundSource.BLOCKS, 3.0F, 0.4F + random.nextFloat() * 0.2F);
        }
        if (wallTick >= wallTicks) {
            entityData.set(WALLING, false);
            BlockPos end = wallCells.get(wallCells.size() - 1).pos();
            wallCells.clear();
            sl.playSound(null, end, SoundEvents.GLASS_PLACE, SoundSource.BLOCKS, 4.0F, 0.5F);
            // Kale bitti: titan kalenin dışına çıkar (içinde mahsur kalmaz); siper önünde olduğu için gerekmez
            if (!wallSiper) KristalKale.moveOutside(this, wallOuter);
            // Saldırı: bütün gücünü kaleye verdi, titan dışarıda çöker, içindeki düşer
            if (wallCollapse) collapseSpent();
        }
    }

    // ---------- Tik ----------

    @Override
    public void tick() {
        super.tick();
        int key = (isFullyDismounted() ? 4 : 0) | (isTitanCrouching() ? 2 : 0) | (isDismounting() ? 1 : 0);
        if (key != dimsKey) {
            dimsKey = key;
            refreshDimensions();
        }
        if (!level().isClientSide()) {
            if (siperCooldown > 0) siperCooldown--;
            serverTickAttack();
        } else {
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

    private void serverTickAttack() {
        LivingEntity rider = getControllingPassenger();
        boolean hasHardening = rider instanceof ServerPlayer sp ? Titans.hasHardening(sp)
                : rider != null ? rider.getTags().contains(JawTitan.HARDENING_TAG) : villagerHardening();
        if (entityData.get(RIDER_HARDENING) != hasHardening) entityData.set(RIDER_HARDENING, hasHardening);
        if (getShifter() != null && isFullyDismounted()) entityData.set(FULLY_DISMOUNTED, false);
        // Boş beden kolunu indirir; köylü titanını yapay zekâ yönetir (korunması sıfırlanmaz)
        if (isDefeated() || rider == null && !isVillagerTitan()) {
            if (isArmed()) entityData.set(ARMED, false);
            if (isProtecting()) cancelProtect();
        }
        tickWall();
        if (roarTicks > 0) {
            roarTicks--;
            if (roarTicks <= 0 || isDefeated() || isIncapacitated() || isDismounting()) {
                roarTicks = 0;
                entityData.set(ROARING, false);
            }
        }
        boolean canClimb = (isArmsHardened() || crossFlag(CROSS_CLIMB)) && !isDismounting() && !isTransforming() && !isTitanJumping() && !inJumpArc()
                && !isGrabbing() && !isThrowing() && !isThrowCharging() && !isEating() && detectWallInFront();
        if (canClimb != isTitanClimbing()) entityData.set(CLIMBING, canClimb);
        int mode = hardeningMode();
        if (mode == 1 && canClimb) entityData.set(HARDENING, 2);
        else if (mode == 2 && !canClimb) entityData.set(HARDENING, 1);
        if (!isGrabbing() && !isThrowing() && grabPhase() != 0) entityData.set(GRAB_PHASE, 0);
        tickThrow();
        tickEat();
    }

    // ---------- Sertleşme geçişi (istemci, DAoT AttackTitanRenderer) ----------

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (key.equals(FULLY_DISMOUNTED)) refreshDimensions();
        if (level().isClientSide() && key.equals(HARDENING)) {
            int mode = entityData.get(HARDENING);
            if (!hardeningSynced) {
                hardeningSynced = true;
                displayedHardening = previousHardening = mode;
                hardeningStart = -1L;
                return;
            }
            // Elden ele sertlik değişmeden tırmanma (1 <-> 2) doku değiştirmez
            if (textureFor(mode).equals(textureFor(displayedHardening))) {
                displayedHardening = mode;
                return;
            }
            previousHardening = displayedHardening;
            displayedHardening = mode;
            hardeningStart = level().getGameTime();
        }
    }

    public int displayedHardening() {
        return level().isClientSide() && hardeningSynced ? displayedHardening : hardeningMode();
    }

    public int previousHardening() {
        return previousHardening;
    }

    public long hardeningStart() {
        return hardeningStart;
    }

    // ---------- Animasyon (DAoT: hareket, üst gövde ve kavrayan kol) ----------

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "movement_controller", 6, this::movementPredicate));
        controllers.add(new AnimationController<>(this, "action_controller", 6, this::actionPredicate));
        controllers.add(new AnimationController<>(this, "grab_arm_controller", 4, this::grabArmPredicate));
    }

    private PlayState grabArmPredicate(AnimationState<SaldiriTitan> state) {
        if (isTitanClimbing()) return PlayState.STOP;
        if (grabPhase() == 1) return state.setAndContinue(HOLD);
        return PlayState.STOP;
    }

    private PlayState movementPredicate(AnimationState<SaldiriTitan> state) {
        state.getController().transitionLength(crouchTransition > 0 ? 4 : 7);
        state.getController().setAnimationSpeed(1.0);
        if (isDefeated() || isTransforming() || isDismounting() || isFullyDismounted() || busyPose() || isKnocked()) return PlayState.STOP;
        if (isTitanJumping() && !onGround()) return state.setAndContinue(JUMP);
        if (isTitanFalling()) return state.setAndContinue(FALLING);
        if (isLanding()) return state.setAndContinue(LAND);
        if (isTitanClimbing()) return state.setAndContinue(CLIMB);
        if (isTitanCrouching()) return state.setAndContinue(isMoving() ? CROUCH_WALK : CROUCH_IDLE);
        int num = attackNumber();
        if (isTitanAttacking() && fullBodyAttack(num)) return state.setAndContinue(IDLE);
        if (isThrowCharging() || isThrowing() || isEating()) return state.setAndContinue(IDLE);
        if (crossShielded()) return state.setAndContinue(IDLE);
        if (crossCharging()) return state.setAndContinue(CROSS_CHARGE_ANIM);
        if (isMoving()) return state.setAndContinue(isRunning() && !isArmed() ? RUN : WALK);
        return state.setAndContinue(IDLE);
    }

    private PlayState actionPredicate(AnimationState<SaldiriTitan> state) {
        state.getController().transitionLength(crouchTransition > 0 ? 4 : 7);
        state.getController().setAnimationSpeed(1.0);
        if (isDefeated()) return state.setAndContinue(DEATH);
        if (isTransforming()) return state.setAndContinue(SHIFT);
        if (isKnocked()) return state.setAndContinue(KNOCKED_ANIM);
        if (isRoaring()) return state.setAndContinue(ROAR);
        RawAnimation extra = abilityAnimation();
        if (extra != null) {
            state.getController().setAnimationSpeed(abilityAnimationSpeed());
            return state.setAndContinue(extra);
        }
        // Başka gücün yetenekleri bu bedenin animasyonlarıyla
        if (crossShielded()) return state.setAndContinue(CROSS_CT_ANIM);
        int cross = crossAnim();
        if (cross != 0) return state.setAndContinue(cross == CROSS_KICK ? KICK_IDLE : cross == CROSS_ROAR ? ROAR : GROUNDSMASH_IDLE);
        if (crossCharging() && !isTitanAttacking()) return state.setAndContinue(CROSS_CHARGE_UPPER);
        if (isWalling()) return state.setAndContinue(GROUNDSMASH_IDLE);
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
            return state.setAndContinue(FALLING);
        }
        if (isThrowCharging()) return state.setAndContinue(THROW_CHARGE);
        if (isThrowing()) return state.setAndContinue(THROW);
        if (isEating()) return state.setAndContinue(EAT);
        if (isTitanAttacking()) {
            boolean wasMoving = entityData.get(WAS_MOVING);
            return switch (attackNumber()) {
                case 2 -> state.setAndContinue(ATTACK2);
                case GROUNDSMASH_NUM -> state.setAndContinue(wasMoving ? GROUNDSMASH : GROUNDSMASH_IDLE);
                case KICK_NUM -> state.setAndContinue(wasMoving ? KICK : KICK_IDLE);
                case PROTECT_NUM -> state.setAndContinue(PROTECT);
                case PUNCH_NUM -> state.setAndContinue(PUNCH);
                case JAB_L_NUM -> state.setAndContinue(JAB_L);
                case JAB_R_NUM -> state.setAndContinue(JAB_R);
                default -> state.setAndContinue(ATTACK1);
            };
        }
        if (isFullyDismounted()) return state.setAndContinue(DISMOUNT_CROUCH);
        if (isDismounting()) return state.setAndContinue(isTitanCrouching() ? DISMOUNT_CROUCH : DISMOUNT);
        if (isArmed()) return state.setAndContinue(isTitanCrouching() ? CROUCH_ARMED : ARMED_IDLE);
        if (isTitanCrouching()) return state.setAndContinue(isMoving() ? CROUCH_WALK_UPPER : CROUCH_IDLE_UPPER);
        if (isMoving()) return state.setAndContinue(isRunning() ? RUN_UPPER : WALK_UPPER);
        return state.setAndContinue(IDLE_UPPER);
    }
}
