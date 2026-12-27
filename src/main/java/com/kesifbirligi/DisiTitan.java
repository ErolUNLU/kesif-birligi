package com.kesifbirligi;

import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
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

/**
 * Dişi Titan (DAoT 2.4.1 FemaleTitanEntity). Can 400 (DAoT 267), ense 3 vuruş, 14 boyunda (eğilince 9,5), çok hızlı koşar.
 * Sol tık: sol yumruk, sol aparkat, sağ yumruk, sağ aparkat; sağ tık silahlı duruş (sol-sağ direk).
 * Yetenekler: 1 yere vurma, 2 tekme (saf titanın ensesini koparır), 3 çağrı kükremesi (saf titanları çağırır, yakındakileri
 * dondurur, dayanıklılığın %90'ı), 4 tel koparma (kanca atanların Manevrası 5 saniye bozulur), 5 korunma,
 * 6 sertleşme modu (kapalı, ense, ayak, kol; Zırh İksiri ister), 7 tutma, 9 Kristal Uyku (genel yetenek).
 * Saldırı Titanı'nın tutma, fırlatma, yeme, tırmanma ve korunma düzenini kullanır.
 */
public class DisiTitan extends SaldiriTitan {
    private static final RawAnimation IDLE = RawAnimation.begin().thenLoop("idle");
    private static final RawAnimation WALK = RawAnimation.begin().thenLoop("walk");
    private static final RawAnimation RUN = RawAnimation.begin().thenLoop("run");
    private static final RawAnimation IDLE_UPPER = RawAnimation.begin().thenLoop("idle_upper");
    private static final RawAnimation WALK_UPPER = RawAnimation.begin().thenLoop("walk_upper");
    private static final RawAnimation RUN_UPPER = RawAnimation.begin().thenLoop("run_upper");
    private static final RawAnimation ATTACK1 = RawAnimation.begin().thenPlayAndHold("attack1");
    private static final RawAnimation ATTACK2 = RawAnimation.begin().thenPlayAndHold("attack2");
    private static final RawAnimation UPPERCUT_L = RawAnimation.begin().thenPlayAndHold("uppercut_l");
    private static final RawAnimation UPPERCUT_R = RawAnimation.begin().thenPlayAndHold("uppercut_r");
    private static final RawAnimation JAB_L = RawAnimation.begin().thenPlayAndHold("jab_l");
    private static final RawAnimation JAB_R = RawAnimation.begin().thenPlayAndHold("jab_r");
    private static final RawAnimation WIRE_YANK_ANIM = RawAnimation.begin().thenPlayAndHold("wire_yank");
    private static final RawAnimation GROUNDSMASH = RawAnimation.begin().thenPlayAndHold("graundsmash");
    private static final RawAnimation GROUNDSMASH_IDLE = RawAnimation.begin().thenPlayAndHold("idlegraundsmash");
    private static final RawAnimation KICK = RawAnimation.begin().thenPlayAndHold("kick");
    private static final RawAnimation SHIFT = RawAnimation.begin().thenPlayAndHold("shift");
    private static final RawAnimation DISMOUNT = RawAnimation.begin().thenLoop("dismount");
    private static final RawAnimation ARMED_IDLE = RawAnimation.begin().thenLoop("armedidle");
    private static final RawAnimation CROUCH_IDLE = RawAnimation.begin().thenLoop("crouchidle");
    private static final RawAnimation CROUCH_WALK = RawAnimation.begin().thenLoop("crouchwalk");
    private static final RawAnimation CROUCH_WALK_UPPER = RawAnimation.begin().thenLoop("crouchwalk_upper");
    private static final RawAnimation CROUCH_IDLE_UPPER = RawAnimation.begin().thenLoop("crouchidle_upper");
    private static final RawAnimation CROUCH_ARMED = RawAnimation.begin().thenLoop("croucharmed");
    private static final RawAnimation IMPALED_ANIM = RawAnimation.begin().thenLoop("impaled");
    private static final RawAnimation KNOCKED_ANIM = RawAnimation.begin().thenPlayAndHold("knocked");
    private static final RawAnimation PROTECT = RawAnimation.begin().thenPlayAndHold("protect");
    private static final RawAnimation ROAR = RawAnimation.begin().thenPlayAndHold("roar");
    private static final RawAnimation DEATH = RawAnimation.begin().thenPlayAndHold("death");
    private static final RawAnimation JUMP = RawAnimation.begin().thenPlayAndHold("jump");
    private static final RawAnimation FALLING = RawAnimation.begin().thenLoop("falling");
    private static final RawAnimation LAND = RawAnimation.begin().thenPlayAndHold("land");
    private static final RawAnimation CLIMB = RawAnimation.begin().thenLoop("climb");
    private static final RawAnimation HOLD = RawAnimation.begin().thenLoop("hold");
    private static final RawAnimation THROW_CHARGE = RawAnimation.begin().thenLoop("throw_charge");
    private static final RawAnimation THROW = RawAnimation.begin().thenPlayAndHold("throw");
    private static final RawAnimation EAT = RawAnimation.begin().thenPlayAndHold("eat");

    /** Sertleşme modu (DAoT sırası): 0 yok, 1 ense, 2 ayaklar, 3 kollar. */
    private static final EntityDataAccessor<Integer> HARD_MODE = SynchedEntityData.defineId(DisiTitan.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> WIRE_YANKING = SynchedEntityData.defineId(DisiTitan.class, EntityDataSerializers.BOOLEAN);

    public static final int MODE_NONE = 0, MODE_NAPE = 1, MODE_FEET = 2, MODE_ARMS = 3;
    public static final String[] MODE_NAMES = {"Kapalı", "Ense", "Ayaklar", "Kollar"};
    public static final int UPPERCUT_L_NUM = 12, UPPERCUT_R_NUM = 13;
    /** DAoT triggerRoar: 254 tick kükreme (ses 10. tickte), 200 blok çağrı. */
    public static final int ROAR_TICKS = 254;
    /** DAoT tel koparma: 30 tick animasyon, 40 tick bekleme, teller 5 saniye bozulur. */
    public static final int WIRE_TICKS = 30, WIRE_JAM_TICKS = 100;
    private static final int ABILITY_TICKS = 35;
    private static final EntityDimensions STANDING = EntityDimensions.scalable(3.0F, 14.0F);
    private static final EntityDimensions CROUCHING_DIMS = EntityDimensions.scalable(3.0F, 9.5F);

    private int lastUnarmed, wireTicks, wireCooldown, stepCount;
    private int roarSoundAt = -1;
    private double rideSpeed = 0.3, rideForward = 0.5;
    // İstemci: eğilme ve sertleşme geçişi
    private boolean lastCrouch;
    private int crouchTransition;
    private int displayedMode, previousMode;
    private long modeStart = -1L;
    private boolean modeSynced;

    public DisiTitan(EntityType<? extends Monster> type, Level level) {
        super(type, level);
        setMaxUpStep(4.0F);
    }

    /** DAoT FemaleTitanEntity.createAttributes: saldırı 20, yerçekimi 0,5. */
    public static AttributeSupplier.Builder createFemaleAttributes() {
        return Monster.createMonsterAttributes().add(Attributes.MAX_HEALTH, 400.0).add(Attributes.MOVEMENT_SPEED, 0.85)
                .add(Attributes.ATTACK_DAMAGE, 20.0).add(Attributes.FOLLOW_RANGE, 48.0).add(Attributes.KNOCKBACK_RESISTANCE, 1.0)
                .add(ForgeMod.ENTITY_GRAVITY.get(), 0.5);
    }

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        entityData.define(HARD_MODE, 0);
        entityData.define(WIRE_YANKING, false);
    }

    @Override
    public void addAdditionalSaveData(net.minecraft.nbt.CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("HardeningMode", hardMode());
    }

    @Override
    public void readAdditionalSaveData(net.minecraft.nbt.CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        entityData.set(HARD_MODE, Math.max(0, Math.min(3, tag.getInt("HardeningMode"))));
    }

    // ---------- Tür ayarları ----------

    @Override
    public String titanName() {
        return "Dişi Titan";
    }

    @Override
    public String modelName() {
        return "femaletitan";
    }

    @Override
    public String animationName() {
        return "femaletitan";
    }

    /** DAoT FemaleTitanModel.textureFor: sert ense, ayaklar ya da kollar. */
    @Override
    public String textureName() {
        return textureFor(displayedMode());
    }

    public static String textureFor(int mode) {
        return switch (mode) {
            case MODE_NAPE -> "femaletitan_hardened_nape";
            case MODE_FEET -> "femaletitan_hardened_feet";
            case MODE_ARMS -> "femaletitan_hardened_arms";
            default -> "femaletitan";
        };
    }

    @Override
    public float visualHeight() {
        return 14.0F;
    }

    @Override
    protected double configHealth() {
        return KbConfig.d(KbConfig.HP_DISI);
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
        return 1.4025;
    }

    @Override
    protected double speedLerp() {
        return 0.18375;
    }

    @Override
    protected int attackTicks(int attack) {
        return switch (attack) {
            case 1 -> 20;
            case 2 -> 18;
            case GROUNDSMASH_NUM, KICK_NUM -> ABILITY_TICKS;
            case UPPERCUT_L_NUM, UPPERCUT_R_NUM -> 16;
            case JAB_L_NUM, JAB_R_NUM -> 20;
            case PROTECT_NUM -> Integer.MAX_VALUE;
            default -> 16;
        };
    }

    @Override
    protected int attackEffectTick(int attack) {
        return switch (attack) {
            case 1 -> 14;
            case 2 -> 12;
            case GROUNDSMASH_NUM -> 14;
            case KICK_NUM -> 18;
            case UPPERCUT_L_NUM, UPPERCUT_R_NUM -> 8;
            case JAB_L_NUM, JAB_R_NUM -> 10;
            case PROTECT_NUM -> Integer.MAX_VALUE;
            default -> 10;
        };
    }

    /** DAoT: Dişi'nin vuruşu 20 (Saldırı 15). */
    @Override
    protected float damageMultiplier() {
        return 20.0F / 15.0F;
    }

    @Override
    protected float titanMultiplier() {
        return damageMultiplier();
    }

    /** DAoT getRidePosition: binici 11 blok yükseklikte, 0,5 blok önde (tırmanırken 3 geride). */
    @Override
    protected double riderHeight(boolean dismounting) {
        if (dismounting) return CROUCHING_DIMS.height - 1.2;
        return isTitanCrouching() ? 11.0 * CROUCHING_DIMS.height / STANDING.height : 11.0;
    }

    @Override
    protected double riderForward(boolean dismounting) {
        double target = isTitanClimbing() ? -3.0 : dismounting ? 0.0 : 0.5;
        rideForward += (target - rideForward) * 0.15;
        if (Math.abs(rideForward - target) < 0.01) rideForward = target;
        return rideForward;
    }

    @Override
    protected Vec3 napeModel() {
        return new Vec3(0.0, 194.86832 / 16.0, 11.30737 / 16.0);
    }

    @Override
    protected Vec3 eyeModel() {
        return new Vec3(0.0, 208.86832 / 16.0, -12.69263 / 16.0);
    }

    @Override
    protected Vec3 mouthModel() {
        return new Vec3(15.19736 / 16.0, 115.35957 / 16.0, -0.77753 / 16.0);
    }

    /** DAoT stomp anahtar kareleri: yürürken 0,46 ve 1,33 sn (29 tickte iki adım), koşarken 5 tickte bir. */
    @Override
    protected int stompInterval(boolean running) {
        if (running) return 5;
        stepCount++;
        return stepCount == 1 ? 9 : stepCount % 2 == 0 ? 17 : 12;
    }

    @Override
    protected boolean fullBodyAttack(int num) {
        return num == GROUNDSMASH_NUM || num == KICK_NUM || num == PROTECT_NUM;
    }

    @Override
    protected boolean heavyHit(int num) {
        return num == GROUNDSMASH_NUM;
    }

    /** DAoT: yetenek 15, vuruş 5; sertken iki katı. */
    @Override
    protected float attackStamina(int num) {
        float base = num == GROUNDSMASH_NUM || num == KICK_NUM ? KbConfig.f(KbConfig.ST_ABILITY) : KbConfig.f(KbConfig.ST_HIT);
        return hardMode() != MODE_NONE ? base * 2.0F : base;
    }

    @Override
    public String markType() {
        return "female";
    }

    @Override
    public EntityDimensions getDimensions(Pose pose) {
        if (entityData == null) return STANDING;
        return isTitanCrouching() || isDismounting() ? CROUCHING_DIMS : STANDING;
    }

    /** DAoT: Dişi diz çökmez; boş beden ayakta kalır. */
    @Override
    protected void onFullDismount() {
        setFlag(DISMOUNTING, false);
    }

    @Override
    public int protectSlot() {
        return 5;
    }

    // ---------- Durumlar ----------

    public int hardMode() {
        return entityData.get(HARD_MODE);
    }

    public boolean isWireYanking() {
        return entityData.get(WIRE_YANKING);
    }

    public int wireCooldown() {
        return wireCooldown;
    }

    /** Sert kollarla duvara tırmanır, yumrukları iki kat vurur. */
    @Override
    public boolean isArmsHardened() {
        return hardMode() == MODE_ARMS;
    }

    /** Sert ense: bıçak kesemez. */
    @Override
    public boolean napeHardened() {
        return hardMode() == MODE_NAPE;
    }

    /** R tuşu Dişi'de boş (kükreme 3. yuvada). */
    @Override
    protected void roarInput() {
    }

    // ---------- Sol tık (DAoT triggerAttack: 1, sol aparkat, 2, sağ aparkat) ----------

    @Override
    public void triggerAttack() {
        if (isWireYanking() || wireCooldown > 0) {
            if (!isGrabbing()) return;
        }
        super.triggerAttack();
    }

    @Override
    protected int nextUnarmedAttack() {
        lastUnarmed = switch (lastUnarmed) {
            case 1 -> UPPERCUT_L_NUM;
            case UPPERCUT_L_NUM -> 2;
            case 2 -> UPPERCUT_R_NUM;
            default -> 1;
        };
        return lastUnarmed;
    }

    // ---------- Yetenekler (DAoT triggerAbility) ----------

    @Override
    public void ability(ServerPlayer player, int slot, int target) {
        if (level().isClientSide() || knockedInput() || isDefeated()) return;
        // DAoT: kükrerken sadece sertleşme ve tutma çalışır
        if (busyPose() && slot != 6 && slot != 7) return;
        // DAoT: 6 (sertleşme) ve 9 (kristal) Zırh İksiri ister
        if ((slot == 6 || slot == 9) && !(player != null ? Titans.hasHardening(player) : villagerHardening())) {
            if (player != null) player.sendSystemMessage(Component.literal("§cBu yetenek için önce Zırh İksiri içmelisin."));
            return;
        }
        if (isTransforming() || isDismounting()) return;
        if (slot == 6) {
            cycleHardening();
            return;
        }
        if (isTitanClimbing()) return;
        if (slot == 7) {
            if (isThrowing() || isEating()) return;
            if (isGrabbing()) releaseGrabbed();
            else tryGrabNearest();
            return;
        }
        if (slot == 9) {
            if (player != null) KristalUyku.seal(player, this);
            return;
        }
        if (slot == 5 && isProtecting()) {
            cancelProtect();
            return;
        }
        if (slot == 3) {
            roar(player);
            return;
        }
        if (isWireYanking()) return;
        if (isProtecting()) cancelProtect();
        if (attackOnCooldown() || wireCooldown > 0) return;
        setWasMovingOnAttack(isMoving());
        switch (slot) {
            case 1 -> beginAttack(GROUNDSMASH_NUM, ABILITY_TICKS);
            case 2 -> beginAttack(KICK_NUM, ABILITY_TICKS);
            case 4 -> wireYank();
            case 5 -> startProtect();
            default -> {
            }
        }
    }

    /** DAoT cycleHardeningMode: kapalı → ense → ayaklar → kollar, 10 dayanıklılık. */
    private void cycleHardening() {
        entityData.set(HARD_MODE, (hardMode() + 1) % 4);
        level().playSound(null, getX(), getY() + 5.0, getZ(), SoundEvents.TURTLE_EGG_BREAK, SoundSource.HOSTILE, 4.0F, 0.5F);
        drainStamina(10.0F);
    }

    /**
     * Çağrı kükremesi (DAoT triggerRoar + applyFemaleTitanRoar): 200 blok içindeki sahipsiz ve serbest saf titanlar koşup
     * gelir; yakındaki insanlar donar; dayanıklılığın %90'ı gider.
     */
    private void roar(@javax.annotation.Nullable ServerPlayer player) {
        if (isRoaring() || isGrabbing() || isThrowing() || isEating() || !(level() instanceof ServerLevel sl)) return;
        if (isProtecting()) cancelProtect();
        if (isTitanAttacking()) stopAttack();
        beginRoar(ROAR_TICKS);
        roarSoundAt = tickCount + 10;
        roarFreeze();
        AABB area = getBoundingBox().inflate(KbConfig.d(KbConfig.DISI_ROAR_RANGE));
        for (PureTitan pure : sl.getEntitiesOfClass(PureTitan.class, area, e -> e.distanceTo(this) <= KbConfig.d(KbConfig.DISI_ROAR_RANGE))) {
            pure.answerRoar(this);
        }
        if (getControllingPassenger() instanceof ServerPlayer sp && !isVillagerTitan()) drainStamina(ShifterStamina.get(sp) * 0.9F);
        else if (isVillagerTitan()) drainStamina(villagerStamina() * 0.9F);
    }

    /** DAoT performShifterWireYank: kanca atmış oyuncuların telleri kopar, 5 saniye Manevra kullanamazlar. */
    private void wireYank() {
        entityData.set(WIRE_YANKING, true);
        wireTicks = WIRE_TICKS;
        wireCooldown = cdWire();
        for (ServerPlayer p : Odm.hookedOn(this)) {
            if (Dokunulmaz.blocks(p, this)) continue;
            Odm.jam(p, WIRE_JAM_TICKS);
        }
        level().playSound(null, getX(), getY() + 8.0, getZ(), SoundEvents.LEASH_KNOT_BREAK, SoundSource.HOSTILE, 4.0F, 0.6F);
    }

    // ---------- Vuruş anı ----------

    @Override
    protected void attackImpact(int num) {
        if (num == KICK_NUM) {
            performFemaleKick();
            return;
        }
        super.attackImpact(num);
    }

    /** DAoT performKick: önündeki 10 bloktakiler; saf titanın ensesini tek tekmede koparır, titan kullanıcılarına 1,5 kat. */
    private void performFemaleKick() {
        double yaw = Math.toRadians(getYRot());
        Vec3 forward = new Vec3(-Math.sin(yaw), 0.0, Math.cos(yaw));
        AABB box = getBoundingBox().inflate(KbConfig.d(KbConfig.DISI_KICK_RANGE), 8.0, KbConfig.d(KbConfig.DISI_KICK_RANGE));
        for (LivingEntity target : level().getEntitiesOfClass(LivingEntity.class, box)) {
            if (target == this || target.getVehicle() == this || isShifter(target)) continue;
            if (target instanceof Player p && p.getVehicle() instanceof ShifterTitan) continue;
            if (!inReach(target, forward, KbConfig.d(KbConfig.DISI_KICK_RANGE), 0.5)) continue;
            if (!clearPath(target)) continue; // arada blok varsa değmez
            if (target instanceof PureTitan pure) {
                pure.napeKill(this);
                continue;
            }
            boolean titan = target instanceof ShifterTitan;
            float dmg = titan ? KbConfig.f(KbConfig.KICK_DISI) / 2.0F * 3.0F : KbConfig.f(KbConfig.KICK_DISI);
            boolean blocked = armedBlock(target);
            if (blocked) dmg *= 0.5F;
            target.hurt(damageSources().mobAttack(this), dmg);
            level().playSound(null, target.getX(), target.getY(), target.getZ(), Titans.sound("shifter.flesh_hit"), SoundSource.HOSTILE,
                    8.0F, 0.8F + random.nextFloat() * 0.1F);
            Vec3 to = target.position().subtract(position());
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

    // ---------- Sürüş (DAoT getRiddenSpeed) ----------

    /** Yürüme 0,3, koşma 1,4025, eğilme 0,225; sert ayaklarla 1,2 kat hızlı. */
    @Override
    protected float getRiddenSpeed(Player player) {
        int num = attackNumber();
        boolean kick = isTitanAttacking() && num == KICK_NUM, smash = isTitanAttacking() && num == GROUNDSMASH_NUM;
        if (isLanding() || kick || smash || isRoaring() || isDefeated() || isKnocked() || isThrowCharging() || isThrowing() || isEating()
                || isProtecting()) {
            rideSpeed = 0.0;
            return 0.0F;
        }
        boolean canRun = isRunning() && !isArmed() && !isTitanCrouching() && !isWireYanking();
        double target = isTitanCrouching() ? 0.225 : canRun ? 1.4025 : 0.3;
        double step = speedLerp();
        rideSpeed = rideSpeed < target ? Math.min(rideSpeed + step, target) : Math.max(rideSpeed - step, target);
        double speed = rideSpeed;
        if (isBlinded()) speed *= 2.0 / 3.0;
        if (isHitSlowed()) speed *= 0.5;
        if (hardMode() == MODE_FEET) speed *= 1.2;
        return (float) speed;
    }

    // ---------- Tik ----------

    @Override
    public void tick() {
        super.tick();
        if (!level().isClientSide()) {
            if (roarSoundAt >= 0 && tickCount >= roarSoundAt) {
                roarSoundAt = -1;
                if (isRoaring()) level().playSound(null, getX(), getY(), getZ(), Titans.sound("shifter.female_roar"), SoundSource.HOSTILE, 10.0F, 1.0F);
            }
            if (wireCooldown > 0) wireCooldown--;
            if (wireTicks > 0 && --wireTicks == 0) entityData.set(WIRE_YANKING, false);
            if (isDefeated() && isWireYanking()) entityData.set(WIRE_YANKING, false);
        } else {
            boolean crouch = isTitanCrouching();
            if (crouch != lastCrouch) {
                lastCrouch = crouch;
                crouchTransition = 6;
            } else if (crouchTransition > 0) {
                crouchTransition--;
            }
        }
    }

    // ---------- Sertleşme geçişi (istemci) ----------

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (level().isClientSide() && key.equals(HARD_MODE)) {
            int mode = entityData.get(HARD_MODE);
            if (!modeSynced) {
                modeSynced = true;
                displayedMode = previousMode = mode;
                modeStart = -1L;
                return;
            }
            previousMode = displayedMode;
            displayedMode = mode;
            modeStart = level().getGameTime();
        }
    }

    public int displayedMode() {
        return level().isClientSide() && modeSynced ? displayedMode : hardMode();
    }

    public int previousMode() {
        return previousMode;
    }

    public long modeStart() {
        return modeStart;
    }

    // ---------- Animasyon (DAoT FemaleTitanEntity) ----------

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "movement_controller", 6, this::femaleMovement));
        controllers.add(new AnimationController<>(this, "action_controller", 6, this::femaleAction));
        controllers.add(new AnimationController<>(this, "grab_arm_controller", 4, this::femaleGrabArm));
    }

    private PlayState femaleGrabArm(AnimationState<DisiTitan> state) {
        if (isTitanClimbing()) return PlayState.STOP;
        if (grabPhase() == 1) return state.setAndContinue(HOLD);
        return PlayState.STOP;
    }

    private PlayState femaleMovement(AnimationState<DisiTitan> state) {
        state.getController().transitionLength(crouchTransition > 0 ? 4 : 7);
        state.getController().setAnimationSpeed(1.0);
        if (isDefeated() || isTransforming() || isDismounting() || isRoaring() || isKnocked()) return PlayState.STOP;
        if (isTitanJumping() && !onGround()) return state.setAndContinue(JUMP);
        if (isTitanFalling()) return state.setAndContinue(FALLING);
        if (isLanding()) return state.setAndContinue(LAND);
        if (isTitanClimbing()) return state.setAndContinue(CLIMB);
        if (isTitanCrouching()) return state.setAndContinue(isMoving() ? CROUCH_WALK : CROUCH_IDLE);
        if (isTitanAttacking() && fullBodyAttack(attackNumber())) return state.setAndContinue(IDLE);
        if (isThrowCharging() || isThrowing() || isEating()) return state.setAndContinue(IDLE);
        if (crossShielded()) return state.setAndContinue(IDLE);
        if (crossCharging()) return state.setAndContinue(RUN);
        if (isMoving()) return state.setAndContinue(isRunning() && !isArmed() ? RUN : WALK);
        return state.setAndContinue(IDLE);
    }

    private PlayState femaleAction(AnimationState<DisiTitan> state) {
        state.getController().transitionLength(crouchTransition > 0 ? 4 : 7);
        state.getController().setAnimationSpeed(1.0);
        if (isDefeated()) return state.setAndContinue(DEATH);
        if (isTransforming()) return state.setAndContinue(SHIFT);
        if (isKnocked()) return state.setAndContinue(KNOCKED_ANIM);
        if (isRoaring()) return state.setAndContinue(ROAR);
        if (isWireYanking()) return state.setAndContinue(WIRE_YANK_ANIM);
        // Başka gücün yetenekleri bu bedenin animasyonlarıyla
        if (crossShielded()) return state.setAndContinue(PROTECT);
        int cross = crossAnim();
        if (cross != 0) return state.setAndContinue(cross == CROSS_KICK ? KICK : cross == CROSS_ROAR ? ROAR : GROUNDSMASH_IDLE);
        if (crossCharging() && !isTitanAttacking()) return state.setAndContinue(RUN_UPPER);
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
            return switch (attackNumber()) {
                case 2 -> state.setAndContinue(ATTACK2);
                case GROUNDSMASH_NUM -> state.setAndContinue(wasMovingOnAttack() ? GROUNDSMASH : GROUNDSMASH_IDLE);
                case KICK_NUM -> state.setAndContinue(KICK);
                case PROTECT_NUM -> state.setAndContinue(PROTECT);
                case UPPERCUT_L_NUM -> state.setAndContinue(UPPERCUT_L);
                case UPPERCUT_R_NUM -> state.setAndContinue(UPPERCUT_R);
                case JAB_L_NUM -> state.setAndContinue(JAB_L);
                case JAB_R_NUM -> state.setAndContinue(JAB_R);
                default -> state.setAndContinue(ATTACK1);
            };
        }
        if (isDismounting()) return state.setAndContinue(DISMOUNT);
        if (isArmed()) return state.setAndContinue(isTitanCrouching() ? CROUCH_ARMED : ARMED_IDLE);
        if (isTitanCrouching()) return state.setAndContinue(isMoving() ? CROUCH_WALK_UPPER : CROUCH_IDLE_UPPER);
        if (isMoving()) return state.setAndContinue(isRunning() ? RUN_UPPER : WALK_UPPER);
        return state.setAndContinue(IDLE_UPPER);
    }

    public static int cdWire() {
        return KbConfig.ticks(KbConfig.CD_WIRE);
    }
}
