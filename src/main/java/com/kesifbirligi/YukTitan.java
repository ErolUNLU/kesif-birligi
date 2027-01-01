package com.kesifbirligi;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.entity.PartEntity;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.core.animation.AnimationController;
import software.bernie.geckolib.core.animation.AnimationState;
import software.bernie.geckolib.core.animation.RawAnimation;
import software.bernie.geckolib.core.object.PlayState;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/**
 * Yük Titanı (DAoT 2.4.1 CartShifterTitanEntity): dört ayak üstünde, hızlı ve dayanıklı. Sol tık vuruşu yok.
 * Yetenekler: 1 ısırma (ağzına alır; Shift + sol tık yer), 2 kaya toplama / bırakma, 3 enseden fırlayarak çıkma,
 * 4 duman perdesi (fırlayarak çıkar, beden dumanla örtülür, kısa süre görünmezlik), 7 yük sandığı (54 yuva, sırtında),
 * 8 yükü açma, 9 yükü kilitleme. DAoT'taki top ve taret (sırta takılan silahlar) yok.
 * Sağ tık basılıyken havada duvara tutunur (Çene gibi).
 */
public class YukTitan extends ShifterTitan {
    private static final RawAnimation IDLE = RawAnimation.begin().thenLoop("idle");
    private static final RawAnimation WALK = RawAnimation.begin().thenLoop("walk");
    private static final RawAnimation RUN = RawAnimation.begin().thenLoop("run");
    private static final RawAnimation DISMOUNT = RawAnimation.begin().thenLoop("dismount");
    private static final RawAnimation SHIFT = RawAnimation.begin().thenPlayAndHold("shift");
    private static final RawAnimation CHOMP = RawAnimation.begin().thenPlayAndHold("chomp");
    private static final RawAnimation CHOMP2 = RawAnimation.begin().thenPlayAndHold("chomp2");
    private static final RawAnimation HANG = RawAnimation.begin().thenLoop("hang");
    private static final RawAnimation LEFT_HANG = RawAnimation.begin().thenLoop("left_hang");
    private static final RawAnimation RIGHT_HANG = RawAnimation.begin().thenLoop("right_hang");
    private static final RawAnimation HANG_JUMP = RawAnimation.begin().thenPlayAndHold("hang_jump");
    private static final RawAnimation JUMP = RawAnimation.begin().thenPlayAndHold("jump");
    private static final RawAnimation FALL = RawAnimation.begin().thenLoop("fall");
    private static final RawAnimation DEATH = RawAnimation.begin().thenPlayAndHold("death");
    private static final RawAnimation IMPALED = RawAnimation.begin().thenLoop("impaled");
    private static final RawAnimation ROCK_COLLECT = RawAnimation.begin().thenPlayAndHold("rock_collect");
    private static final RawAnimation ROCK_WALK = RawAnimation.begin().thenLoop("rock_walk");
    private static final RawAnimation ROCK_IDLE = RawAnimation.begin().thenLoop("rock_idle");
    private static final RawAnimation CARGO_EQUIP = RawAnimation.begin().thenPlayAndHold("cargo_equip");

    private static final EntityDataAccessor<Boolean> CHOMPING = SynchedEntityData.defineId(YukTitan.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> CHOMP_SECOND = SynchedEntityData.defineId(YukTitan.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> CARGO = SynchedEntityData.defineId(YukTitan.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> EQUIPPING = SynchedEntityData.defineId(YukTitan.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> LOCKED = SynchedEntityData.defineId(YukTitan.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Integer> BOULDER = SynchedEntityData.defineId(YukTitan.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> BOULDER_ROLL = SynchedEntityData.defineId(YukTitan.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Integer> BOULDER_CD = SynchedEntityData.defineId(YukTitan.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> LATCHED = SynchedEntityData.defineId(YukTitan.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Float> LATCH_NX = SynchedEntityData.defineId(YukTitan.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> LATCH_NZ = SynchedEntityData.defineId(YukTitan.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Boolean> HANG_JUMPING = SynchedEntityData.defineId(YukTitan.class, EntityDataSerializers.BOOLEAN);

    public static final int BOULDER_NONE = 0, BOULDER_COLLECTING = 1, BOULDER_CARRYING = 2;
    /** DAoT: ısırma 20 tik, ağız 6-18. tikler arasında açık, ses 13. tikte. */
    private static final int CHOMP_TICKS = 20, CHOMP_WINDOW_START = 6, CHOMP_WINDOW_END = 18, CHOMP_SOUND_TICK = 13;
    private static final int EQUIP_TICKS = 50;
    public static final int BOULDER_COLLECT_TICKS = 25, BOULDER_COOLDOWN_TICKS = 300;
    private static final int[] BOULDER_DIG_TICKS = {9, 19, 22};
    public static final float BOULDER_SIZE = 3.0F, BOULDER_COLLECT_FORWARD = 4.3F, BOULDER_IDLE_FORWARD = 4.5F, BOULDER_WALK_FORWARD = 4.05F;
    /** DAoT: 400 tik duman (son 60 tikte azalır), 100 tik görünmezlik. Duman yoğunluğu performans için DAoT'un üçte biri. */
    private static final int SMOKE_TICKS = 400, SMOKE_FADE_TICKS = 60, SMOKE_INVISIBLE_TICKS = 100, SMOKE_PUFFS = 30;
    private static final double WALK_SPEED = 0.25875, RUN_SPEED = 1.173;

    private final SimpleContainer cargo = new SimpleContainer(54);
    private int chompTicks, chompElapsed;
    private boolean nextChompSecond, chompSoundPlayed, chompConnected;
    private int equipTicks;
    private int smokeTicks;
    private int boulderCollectTicks, boulderRollSoundTicks, boulderTrailTicks;
    private double boulderLastX = Double.NaN, boulderLastZ = Double.NaN;
    // İstemci: kaya çizimi
    private float boulderRollO, boulderRollClient;
    private int boulderCollectStartTick = -1, lastClientBoulderState;
    public float boulderRenderForward = BOULDER_COLLECT_FORWARD;
    // Duvara tutunma (DAoT latch, Çene'deki gibi)
    private double anchorX, anchorY, anchorZ;
    private boolean latchRequested, hangJumpBoost;
    private int hangJumpRelatchCooldown, hangJumpTicks;

    public YukTitan(EntityType<? extends Monster> type, Level level) {
        super(type, level);
    }

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        entityData.define(CHOMPING, false);
        entityData.define(CHOMP_SECOND, false);
        entityData.define(CARGO, false);
        entityData.define(EQUIPPING, false);
        entityData.define(LOCKED, false);
        entityData.define(BOULDER, BOULDER_NONE);
        entityData.define(BOULDER_ROLL, 0.0F);
        entityData.define(BOULDER_CD, 0);
        entityData.define(LATCHED, false);
        entityData.define(LATCH_NX, 0.0F);
        entityData.define(LATCH_NZ, 0.0F);
        entityData.define(HANG_JUMPING, false);
    }

    // ---------- Beden ----------

    @Override
    public String titanName() {
        return "Yük Titanı";
    }

    @Override
    public String modelName() {
        return isCargo() ? "cart_cargo" : "cart";
    }

    @Override
    public String animationName() {
        return "cart";
    }

    @Override
    public String grabBoneName() {
        return "mouth_grab";
    }

    @Override
    public float visualHeight() {
        return 11.0F;
    }

    @Override
    public float cameraHeight() {
        return 12.0F;
    }

    @Override
    protected double configHealth() {
        return KbConfig.d(KbConfig.HP_YUK);
    }

    @Override
    protected int napeHits() {
        return 3;
    }

    @Override
    protected double walkSpeed() {
        return WALK_SPEED;
    }

    /** Kaya taşırken koşamaz. */
    @Override
    protected double runSpeed() {
        return isCarryingBoulder() ? WALK_SPEED : RUN_SPEED;
    }

    @Override
    protected double speedLerp() {
        return 0.152375;
    }

    /** Sol tık vuruşu yok (DAoT: sol tık sadece topu ateşler, top da yok). */
    @Override
    protected int comboCount() {
        return 1;
    }

    @Override
    protected int attackTicks(int attack) {
        return 20;
    }

    @Override
    protected int attackEffectTick(int attack) {
        return 10;
    }

    @Override
    protected float damageMultiplier() {
        return 1.0F;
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
        return dismounting ? 2.4 : 4.4;
    }

    @Override
    protected double riderForward(boolean dismounting) {
        return dismounting ? 1.4 : 0.4;
    }

    /** Geo kemikleri (gövde 180 derece döndürülmüş): ense, göz, ağız. Çizimden gelen yerler bunların yerine geçer. */
    @Override
    protected Vec3 napeModel() {
        return new Vec3(0.0, 184.19156 / 16.0, 10.37567 / 16.0);
    }

    @Override
    protected Vec3 eyeModel() {
        return new Vec3(0.0, 197.19156 / 16.0, -14.62433 / 16.0);
    }

    @Override
    protected Vec3 mouthModel() {
        return new Vec3(0.0, 181.11113 / 16.0, -22.33735 / 16.0);
    }

    @Override
    protected int stompInterval(boolean running) {
        return running ? 10 : 15;
    }

    @Override
    protected float jumpVertical() {
        float base = super.jumpVertical() * 1.5F;
        return hangJumpBoost ? base * 1.5F : base;
    }

    @Override
    protected float jumpHorizontal() {
        return hangJumpBoost ? super.jumpHorizontal() * 1.5F : super.jumpHorizontal();
    }

    @Override
    protected boolean usesLandingImpact() {
        return false;
    }

    @Override
    public String markType() {
        return "jaw";
    }

    @Override
    public double napeSteamLift() {
        return 1.0;
    }

    @Override
    protected int commandAbilitySlot() {
        return 1;
    }

    @Override
    protected void aiGrab() {
        if (!isGrabbing()) chompOrRelease();
    }

    @Override
    protected boolean holdInPlace() {
        return isLatched();
    }

    @Override
    protected boolean riddenInputBlocked() {
        return isEquipping() || getBoulderState() == BOULDER_COLLECTING;
    }

    @Override
    protected boolean jumpBlocked() {
        return isEquipping() || getBoulderState() == BOULDER_COLLECTING;
    }

    // ---------- Durum ----------

    public boolean isChomping() {
        return entityData.get(CHOMPING);
    }

    public boolean isChompSecond() {
        return entityData.get(CHOMP_SECOND);
    }

    public boolean isCargo() {
        return entityData.get(CARGO);
    }

    public boolean isEquipping() {
        return entityData.get(EQUIPPING);
    }

    public boolean cargoLocked() {
        return entityData.get(LOCKED);
    }

    public int getBoulderState() {
        return entityData.get(BOULDER);
    }

    public boolean isCarryingBoulder() {
        return getBoulderState() == BOULDER_CARRYING;
    }

    public int boulderCooldown() {
        return entityData.get(BOULDER_CD);
    }

    public boolean isLatched() {
        return entityData.get(LATCHED);
    }

    public boolean isHangJumping() {
        return entityData.get(HANG_JUMPING);
    }

    public boolean isSmoking() {
        return smokeTicks > 0;
    }

    private boolean busy() {
        return isTransforming() || isDismounting() || isDefeated();
    }

    // ---------- Yetenekler (DAoT triggerAbility) ----------

    @Override
    public void ability(ServerPlayer player, int slot, int target) {
        if (level().isClientSide() || busy()) return;
        if (isEquipping() && slot != 3 && slot != 4 && slot != 9) return;
        switch (slot) {
            case 1 -> chompOrRelease();
            case 2 -> {
                if (getBoulderState() == BOULDER_CARRYING) dropBoulder();
                else if (getBoulderState() == BOULDER_NONE && boulderCooldown() == 0 && !isChomping() && !isGrabbing() && onGround() && !isLatched()) startBoulderCollect();
            }
            case 3 -> ejectPilot(false);
            case 4 -> startSmokeScreen();
            case 7 -> toggleCargo(player);
            case 8 -> {
                if (player != null && isCargo() && !isEquipping()) openCargo(player);
            }
            case 9 -> {
                entityData.set(LOCKED, !cargoLocked());
                if (player != null) player.displayClientMessage(Component.literal(cargoLocked() ? "§6🔒 Yük kilitlendi" : "§7🔓 Yükün kilidi açıldı"), true);
            }
            default -> {
            }
        }
    }

    /** Sol tık: ağzında biri varsa Shift + sol tık yer, yoksa hiçbir şey. */
    @Override
    public void triggerAttack() {
        if (knockedInput() || busy() || isIncapacitated()) return;
        if (isGrabbing() && crouchHeld()) eatHeld();
    }

    // ---- 1: Isırma ----

    private void chompOrRelease() {
        if (busy()) return;
        if (isGrabbing()) {
            releaseGrab();
            return;
        }
        if (isChomping() || getBoulderState() != BOULDER_NONE) return;
        boolean second = nextChompSecond;
        nextChompSecond = !nextChompSecond;
        entityData.set(CHOMP_SECOND, second);
        entityData.set(CHOMPING, true);
        chompTicks = CHOMP_TICKS;
        chompElapsed = 0;
        chompSoundPlayed = false;
        chompConnected = false;
    }

    /** DAoT chompBite: önündeki en yakını ısırır; titansa hasar (titan kullanıcısına 15, saf titana bir vuruş), değilse ağzına alır. */
    private boolean chompBite() {
        if (isGrabbing()) return false;
        float yawRad = getYRot() * Mth.DEG_TO_RAD;
        double fx = -Mth.sin(yawRad), fz = Mth.cos(yawRad);
        Entity best = null;
        double bestForward = Double.MAX_VALUE;
        for (Entity e : level().getEntities(this, getBoundingBox().inflate(6.0, 3.0, 6.0))) {
            if (isOwn(e) || e instanceof PartEntity<?> || !e.isAlive()) continue;
            boolean titan = e instanceof PureTitan || e instanceof ShifterTitan;
            if (!titan && !canBeGrabbed(e) || protectsCommander(e)) continue;
            double dx = e.getX() - getX(), dz = e.getZ() - getZ();
            double forward = dx * fx + dz * fz;
            if (forward < 0.0 || forward > 6.0 || Math.abs(dx * fz - dz * fx) > 1.5 || forward >= bestForward) continue;
            if (!clearPath(e)) continue;
            best = e;
            bestForward = forward;
        }
        if (best == null) return false;
        if (best instanceof ShifterTitan) best.hurt(damageSources().mobAttack(this), 15.0F);
        else if (best instanceof PureTitan pure) pure.hitByShifter(this, false);
        else grab(best);
        return true;
    }

    /** Ağzındakini yer (Shift + sol tık). */
    @Override
    protected void eatHeld() {
        if (busy() || isChomping() || !(grabbed() instanceof LivingEntity held)) return;
        entityData.set(CHOMP_SECOND, nextChompSecond);
        nextChompSecond = !nextChompSecond;
        entityData.set(CHOMPING, true);
        chompTicks = CHOMP_TICKS;
        chompElapsed = 0;
        chompSoundPlayed = false;
        chompConnected = true; // yeni hedef aramaz
        level().playSound(null, getX(), getY() + 3.0, getZ(), SoundEvents.PLAYER_ATTACK_CRIT, SoundSource.HOSTILE, 4.0F, 0.4F);
        Titans.eat(this, held, 30.0F);
        if (!held.isAlive()) releaseGrab();
    }

    private boolean isOwn(Entity e) {
        return isShifter(e) || e.getVehicle() == this || (e instanceof PartEntity<?> part && part.getParent() == this);
    }

    // ---- 2: Kaya ----

    private void startBoulderCollect() {
        Vec3 spot = boulderGroundSpot(BOULDER_COLLECT_FORWARD);
        YukKaya nearest = null;
        double nearestDist = 9.0;
        for (YukKaya rock : level().getEntitiesOfClass(YukKaya.class, new AABB(spot, spot).inflate(6.0))) {
            double d = rock.position().distanceToSqr(spot);
            if (d < nearestDist) {
                nearest = rock;
                nearestDist = d;
            }
        }
        if (nearest != null) {
            // Yerdeki kayayı geri alır
            entityData.set(BOULDER_ROLL, nearest.roll());
            nearest.discard();
            level().playSound(null, spot.x, spot.y, spot.z, SoundEvents.STONE_PLACE, SoundSource.HOSTILE, 4.0F, 0.5F);
            entityData.set(BOULDER, BOULDER_CARRYING);
            return;
        }
        entityData.set(BOULDER, BOULDER_COLLECTING);
        boulderCollectTicks = 0;
        level().playSound(null, getX(), getY(), getZ(), SoundEvents.ROOTED_DIRT_BREAK, SoundSource.HOSTILE, 4.0F, 0.5F);
    }

    private void dropBoulder() {
        entityData.set(BOULDER, BOULDER_NONE);
        entityData.set(BOULDER_CD, BOULDER_COOLDOWN_TICKS);
        Vec3 spot = boulderGroundSpot(isMoving() ? BOULDER_WALK_FORWARD : BOULDER_IDLE_FORWARD);
        level().addFreshEntity(new YukKaya(level(), spot.x, spot.y, spot.z, yBodyRot, entityData.get(BOULDER_ROLL)));
        level().playSound(null, spot.x, spot.y, spot.z, SoundEvents.STONE_PLACE, SoundSource.HOSTILE, 5.0F, 0.5F);
        boulderParticles(spot.add(0.0, 0.2, 0.0), groundStateAt(spot), 40, 1.5);
    }

    private Vec3 boulderGroundSpot(double forward) {
        double yawRad = Math.toRadians(yBodyRot);
        return new Vec3(getX() - Math.sin(yawRad) * forward, getY(), getZ() + Math.cos(yawRad) * forward);
    }

    private void boulderParticles(Vec3 at, BlockState state, int count, double spread) {
        if (level() instanceof ServerLevel sl) {
            sl.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, state), at.x, at.y, at.z, count, spread, spread * 0.5, spread, 0.15);
        }
    }

    private BlockState groundStateAt(Vec3 spot) {
        BlockState state = level().getBlockState(BlockPos.containing(spot.x, spot.y - 0.5, spot.z));
        return state.isAir() ? Blocks.DIRT.defaultBlockState() : state;
    }

    private void tickBoulderServer() {
        int cd = boulderCooldown();
        if (cd > 0) entityData.set(BOULDER_CD, cd - 1);
        int state = getBoulderState();
        if (state != BOULDER_CARRYING) {
            boulderLastX = Double.NaN;
            boulderLastZ = Double.NaN;
        }
        if (state == BOULDER_NONE) return;
        if (isDismounting() || isTransforming() || isDefeated() || isImpaled() || isLatched()) {
            if (state == BOULDER_CARRYING) dropBoulder();
            else entityData.set(BOULDER, BOULDER_NONE);
            return;
        }
        Vec3 spot = boulderGroundSpot(BOULDER_COLLECT_FORWARD);
        if (state == BOULDER_COLLECTING) {
            boulderCollectTicks++;
            for (int t : BOULDER_DIG_TICKS) {
                if (boulderCollectTicks != t) continue;
                level().playSound(null, spot.x, spot.y, spot.z, SoundEvents.GRAVEL_BREAK, SoundSource.HOSTILE, 4.0F, 0.6F);
                boulderParticles(spot.add(0.0, 0.3, 0.0), groundStateAt(spot), 50, 1.2);
            }
            if (boulderCollectTicks >= BOULDER_COLLECT_TICKS) {
                level().playSound(null, spot.x, spot.y, spot.z, SoundEvents.STONE_BREAK, SoundSource.HOSTILE, 5.0F, 0.5F);
                boulderParticles(spot.add(0.0, 0.5, 0.0), groundStateAt(spot), 90, 1.5);
                entityData.set(BOULDER, BOULDER_CARRYING);
            }
            return;
        }
        if (Double.isNaN(boulderLastX)) {
            boulderLastX = getX();
            boulderLastZ = getZ();
        }
        double yawRad = Math.toRadians(getYRot());
        double forward = (getX() - boulderLastX) * -Math.sin(yawRad) + (getZ() - boulderLastZ) * Math.cos(yawRad);
        boulderLastX = getX();
        boulderLastZ = getZ();
        if (Math.abs(forward) > 1.0E-4) entityData.set(BOULDER_ROLL, entityData.get(BOULDER_ROLL) + (float) (forward / 1.5) * 0.5F);
        if (isMoving() && onGround()) {
            if (++boulderTrailTicks >= 3) {
                boulderTrailTicks = 0;
                leaveBoulderTrail(boulderGroundSpot(BOULDER_WALK_FORWARD));
            }
            if (++boulderRollSoundTicks >= 12) {
                boulderRollSoundTicks = 0;
                level().playSound(null, spot.x, spot.y, spot.z, SoundEvents.STONE_STEP, SoundSource.HOSTILE, 3.0F, 0.5F);
                boulderParticles(spot.add(0.0, 0.2, 0.0), groundStateAt(spot), 12, 1.0);
            }
        }
    }

    /** DAoT leaveBoulderTrail: yuvarlanan kaya çimeni ezer, toprak yol bırakır. */
    private void leaveBoulderTrail(Vec3 center) {
        if (!(level() instanceof ServerLevel sl) || !griefing()) return;
        double yawRad = Math.toRadians(getYRot());
        double cos = Math.cos(-yawRad), sin = Math.sin(-yawRad);
        for (int dx = -1; dx <= 1; dx++) {
            column:
            for (int dz = -1; dz <= 1; dz++) {
                double bx = center.x + dx * cos - dz * sin;
                double bz = center.z + dx * sin + dz * cos;
                for (int dy = 2; dy >= -2; dy--) {
                    BlockPos pos = BlockPos.containing(bx, center.y + dy, bz);
                    BlockState state = sl.getBlockState(pos);
                    if (state.is(Blocks.GRASS_BLOCK)) {
                        sl.setBlock(pos, Blocks.DIRT_PATH.defaultBlockState(), 3);
                        sl.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, state), pos.getX() + 0.5, pos.getY() + 1.0, pos.getZ() + 0.5, 3, 0.3, 0.1, 0.3, 0.02);
                        continue column;
                    }
                    if (state.isSolidRender(sl, pos)) continue column;
                }
            }
        }
    }

    private void tickBoulderClient() {
        int state = getBoulderState();
        if (state == BOULDER_COLLECTING && lastClientBoulderState != BOULDER_COLLECTING) boulderCollectStartTick = tickCount;
        float roll = entityData.get(BOULDER_ROLL);
        boulderRollO = state == BOULDER_CARRYING && lastClientBoulderState != BOULDER_CARRYING ? roll : boulderRollClient;
        boulderRollClient = roll;
        lastClientBoulderState = state;
    }

    public float boulderRoll(float partialTick) {
        return Mth.lerp(partialTick, boulderRollO, boulderRollClient);
    }

    public float boulderCollectProgress(float partialTick) {
        if (getBoulderState() != BOULDER_COLLECTING || boulderCollectStartTick < 0) return 1.0F;
        return Mth.clamp((tickCount - boulderCollectStartTick + partialTick) / BOULDER_COLLECT_TICKS, 0.0F, 1.0F);
    }

    // ---- 3: Enseden fırlayarak çıkma / 4: Duman perdesi ----

    /** DAoT ejectPilot: titan kullanıcısı enseden geriye ve yukarı fırlar, beden boş kalır. */
    private boolean ejectPilot(boolean smoke) {
        if (isIncapacitated() || isDefeated() || isTransforming()) return false;
        if (!(getControllingPassenger() instanceof ServerPlayer pilot) || !isShifter(pilot)) return false;
        if (founderLocked()) {
            pilot.displayClientMessage(Component.literal("§6✦ Kurucu'nun emri altındasın, titandan çıkamazsın."), true);
            return false;
        }
        float yawRad = getYRot() * Mth.DEG_TO_RAD;
        Vec3 from = nape.isAlive() ? nape.position() : position().add(Mth.sin(yawRad) * 0.5, 4.4, -Mth.cos(yawRad) * 0.5);
        releaseGrab();
        setFlag(DISMOUNTING, true); // inmeye izin (çıkış duruşundaymış gibi)
        pilot.stopRiding();
        if (pilot.isPassenger()) {
            setFlag(DISMOUNTING, false);
            return false;
        }
        pilot.teleportTo(from.x, from.y + 0.5, from.z);
        Vec3 launch = new Vec3(Mth.sin(yawRad) * 3.2, 1.3, -Mth.cos(yawRad) * 3.2);
        pilot.setDeltaMovement(launch);
        pilot.hurtMarked = true;
        pilot.fallDistance = 0.0F;
        if (smoke) pilot.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, SMOKE_INVISIBLE_TICKS, 0, false, false, true));
        level().playSound(null, from.x, from.y, from.z, Titans.sound("shifter.steam_poof"), SoundSource.PLAYERS, 4.0F, 0.8F);
        return true;
    }

    private void startSmokeScreen() {
        if (!ejectPilot(true)) return;
        smokeTicks = SMOKE_TICKS;
        level().playSound(null, getX(), getY() + 5.0, getZ(), SoundEvents.FIRE_EXTINGUISH, SoundSource.PLAYERS, 6.0F, 0.3F);
    }

    private void tickSmokeScreen() {
        if (smokeTicks <= 0) return;
        if (isDefeated() || !(level() instanceof ServerLevel sl)) {
            smokeTicks = 0;
            return;
        }
        smokeTicks--;
        float strength = Math.min(1.0F, smokeTicks / (float) SMOKE_FADE_TICKS);
        int puffs = Math.round(SMOKE_PUFFS * strength);
        List<ServerPlayer> viewers = new ArrayList<>();
        for (ServerPlayer p : sl.players()) {
            if (p.distanceToSqr(this) < 160.0 * 160.0) viewers.add(p);
        }
        for (int i = 0; i < puffs && !viewers.isEmpty(); i++) {
            double angle = random.nextDouble() * Math.PI * 2.0;
            double dist = random.nextDouble() * 5.0;
            double x = getX() + Math.cos(angle) * dist, z = getZ() + Math.sin(angle) * dist;
            double y = getY() + random.nextDouble() * 10.0;
            double speed = 0.35 + random.nextDouble() * 0.85;
            double vx = Math.cos(angle) * speed, vz = Math.sin(angle) * speed, vy = 0.08 + random.nextDouble() * 0.12;
            for (ServerPlayer viewer : viewers) {
                sl.sendParticles(viewer, KesifBirligi.COLOSSAL_BODY_STEAM.get(), true, x, y, z, 0, vx, vy, vz, 1.0);
            }
        }
        if (smokeTicks % 6 == 0) {
            level().playSound(null, getX(), getY() + 5.0, getZ(), SoundEvents.FIRE_EXTINGUISH, SoundSource.PLAYERS,
                    3.0F * Math.max(0.3F, strength), 0.35F + random.nextFloat() * 0.15F);
        }
    }

    // ---- 7-9: Yük sandığı ----

    private void toggleCargo(@Nullable ServerPlayer player) {
        boolean on = !isCargo();
        entityData.set(CARGO, on);
        if (on) {
            equipTicks = EQUIP_TICKS;
            entityData.set(EQUIPPING, true);
            unlatch();
            latchRequested = false;
        } else {
            entityData.set(EQUIPPING, false);
            equipTicks = 0;
            dropCargo();
        }
        if (player != null) player.displayClientMessage(Component.literal(on ? "§6📦 Yük sandığı sırtında" : "§7Yük sandığı bırakıldı, içindekiler yere döküldü"), true);
    }

    private void tickEquip() {
        if (!isEquipping()) return;
        if (--equipTicks <= 0 || !isCargo()) {
            equipTicks = 0;
            entityData.set(EQUIPPING, false);
        }
    }

    private void openCargo(ServerPlayer player) {
        player.openMenu(new SimpleMenuProvider((id, inv, p) -> ChestMenu.sixRows(id, inv, cargo), Component.literal("Yük Titanı'nın Yükü")));
    }

    /** Başkası sağ tıklarsa yükü açar (kilitli değilse). */
    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (!isCargo()) return super.mobInteract(player, hand);
        if (level().isClientSide()) return InteractionResult.SUCCESS;
        if (isEquipping() || isDefeated()) return InteractionResult.SUCCESS;
        if (cargoLocked() && !isShifter(player)) {
            player.displayClientMessage(Component.literal("§cYük kilitli."), true);
            return InteractionResult.SUCCESS;
        }
        if (player instanceof ServerPlayer sp) openCargo(sp);
        return InteractionResult.SUCCESS;
    }

    private void dropCargo() {
        if (level().isClientSide()) return;
        for (int i = 0; i < cargo.getContainerSize(); i++) {
            ItemStack stack = cargo.getItem(i);
            if (stack.isEmpty()) continue;
            ItemEntity item = new ItemEntity(level(), getX(), getY() + 1.0, getZ(), stack.copy());
            item.setDefaultPickUpDelay();
            level().addFreshEntity(item);
            cargo.setItem(i, ItemStack.EMPTY);
        }
    }

    @Override
    public void remove(RemovalReason reason) {
        if (!level().isClientSide() && reason.shouldDestroy()) {
            dropCargo();
            if (isCarryingBoulder()) dropBoulder();
        }
        super.remove(reason);
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putBoolean("Cargo", isCargo());
        tag.putBoolean("CargoLocked", cargoLocked());
        tag.putBoolean("Boulder", isCarryingBoulder());
        tag.putFloat("BoulderRoll", entityData.get(BOULDER_ROLL));
        ListTag items = new ListTag();
        for (int i = 0; i < cargo.getContainerSize(); i++) {
            ItemStack stack = cargo.getItem(i);
            if (stack.isEmpty()) continue;
            CompoundTag t = new CompoundTag();
            t.putByte("Slot", (byte) i);
            stack.save(t);
            items.add(t);
        }
        tag.put("CargoItems", items);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        entityData.set(CARGO, tag.getBoolean("Cargo"));
        entityData.set(LOCKED, tag.getBoolean("CargoLocked"));
        entityData.set(BOULDER, tag.getBoolean("Boulder") ? BOULDER_CARRYING : BOULDER_NONE);
        entityData.set(BOULDER_ROLL, tag.getFloat("BoulderRoll"));
        ListTag items = tag.getList("CargoItems", Tag.TAG_COMPOUND);
        for (int i = 0; i < items.size(); i++) {
            CompoundTag t = items.getCompound(i);
            int slot = t.getByte("Slot") & 255;
            if (slot < cargo.getContainerSize()) cargo.setItem(slot, ItemStack.of(t));
        }
    }

    // ---------- Duvara tutunma (DAoT latch) ----------

    @Override
    protected void useInput(boolean down) {
        latchRequested = down && !isEquipping();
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
        tickBoulderServer();
        tickSmokeScreen();
        tickEquip();
        if (isChomping()) {
            chompElapsed++;
            if (!chompSoundPlayed && chompElapsed >= CHOMP_SOUND_TICK) {
                chompSoundPlayed = true;
                level().playSound(null, getX(), getY(), getZ(), Titans.sound("titan.bite"), SoundSource.HOSTILE, 4.0F, 1.0F);
            }
            if (!chompConnected && chompElapsed >= CHOMP_WINDOW_START && chompElapsed <= CHOMP_WINDOW_END && chompBite()) chompConnected = true;
            if (--chompTicks <= 0) {
                entityData.set(CHOMPING, false);
                chompElapsed = 0;
            }
        }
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
    }

    @Override
    protected void clientTickAbilities() {
        tickBoulderClient();
        if (!isHangJumping() && hangJumpTicks <= 0) hangJumpBoost = false;
        if (hangJumpTicks > 0) hangJumpTicks--;
    }

    // ---------- Animasyon (DAoT cartMovementPredicate) ----------

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "movement", 6, this::movement));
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

    private PlayState movement(AnimationState<YukTitan> state) {
        state.getController().setAnimationSpeed(1.0);
        state.getController().transitionLength(6);
        if (isDefeated()) return state.setAndContinue(DEATH);
        if (isTransforming()) return state.setAndContinue(SHIFT);
        if (isDismounting()) return state.setAndContinue(DISMOUNT);
        if (isEquipping() && isCargo()) return state.setAndContinue(CARGO_EQUIP);
        if (isHangJumping()) return state.setAndContinue(HANG_JUMP);
        RawAnimation hang = hangAnimation();
        if (hang != null) return state.setAndContinue(hang);
        if (isChomping()) return state.setAndContinue(isChompSecond() ? CHOMP2 : CHOMP);
        if (getBoulderState() == BOULDER_COLLECTING) return state.setAndContinue(ROCK_COLLECT);
        if (isImpaled()) return state.setAndContinue(IMPALED);
        if (isTitanJumping()) {
            state.getController().transitionLength(2);
            return state.setAndContinue(JUMP);
        }
        if (isTitanFalling()) {
            state.getController().transitionLength(4);
            return state.setAndContinue(FALL);
        }
        if (isCarryingBoulder()) {
            if (isMoving()) {
                state.getController().setAnimationSpeed(1.15);
                return state.setAndContinue(ROCK_WALK);
            }
            return state.setAndContinue(ROCK_IDLE);
        }
        if (isMoving()) {
            state.getController().setAnimationSpeed(1.15);
            return state.setAndContinue(isRunning() ? RUN : WALK);
        }
        return state.setAndContinue(IDLE);
    }
}
