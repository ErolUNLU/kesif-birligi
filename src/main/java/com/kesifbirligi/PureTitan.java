package com.kesifbirligi;

import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.entity.PartEntity;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.core.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.core.animation.AnimationController;
import software.bernie.geckolib.core.animation.AnimationState;
import software.bernie.geckolib.core.animation.RawAnimation;
import software.bernie.geckolib.core.object.PlayState;
import software.bernie.geckolib.util.GeckoLibUtil;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Saf titan. Sadece ensesi kılıç veya baltayla kesilince ölür, gözüne vurulursa bir süre kör kalır.
 * Yakaladığı oyuncuyu veya köylüyü ağzına götürüp yer.
 * Sahibi (kraliyet kanlı titan kullanıcısı) varsa ona saldırmaz ve onun emirlerini dinler.
 */
public class PureTitan extends PathfinderMob implements GeoEntity {
    private static final EntityDataAccessor<Integer> KIND = SynchedEntityData.defineId(PureTitan.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> VARIANT = SynchedEntityData.defineId(PureTitan.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> HELD = SynchedEntityData.defineId(PureTitan.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> EYE_HURT = SynchedEntityData.defineId(PureTitan.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Optional<UUID>> HUMAN = SynchedEntityData.defineId(PureTitan.class, EntityDataSerializers.OPTIONAL_UUID);

    /** Sahibi olan titanların modları. */
    public static final int FOLLOW = 0, STAY = 1, FREE = 2;
    /** Yakaladıktan sonra 4 sn bekler, sonra saniyede 1 kalp çiğner. */
    private static final int HOLD_TICKS = 80, CHEW_INTERVAL = 20, EYE_HURT_TICKS = 240;
    private static final Map<String, RawAnimation> LOOPS = new HashMap<>();

    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
    private final TitanPart nape, eye;
    private final TitanPart[] parts;

    @Nullable private UUID owner;
    /** Yeni doğan her titan serbest başlar; takip için emir verilir. */
    private int mode = FREE;
    private int heldTicks, eyeTicks, grabCooldown, hintCooldown, punchCooldown, reachTicks;
    /** Hedefin bir önceki tickteki konumu (hızını ölçmek için). */
    @Nullable private Vec3 lastTargetPos, prevTargetPos;
    /** Başka titanlardan yediği yumruk sayısı. */
    private int titanHits;
    /** Sahibinin saldırı emri sürüyor mu (Dur modunda bile saldırır ve yer). */
    private boolean ordered;
    /** Bırakılan canlılar: Minecraft'ın otomatik yerleştirmesini ezmek için birkaç tick yere konur. */
    private final Map<Integer, Integer> drops = new HashMap<>();
    /** Saldırısı iptal edilen hedefler: bu süre dolana kadar kendiliğinden avlanmaz. */
    private final Map<UUID, Long> ignored = new HashMap<>();
    /** Yolcuyu bilerek indirirken true olur, yoksa yakalananlar ve içerideki insan inemez. */
    boolean allowDismount;

    public PureTitan(EntityType<? extends PureTitan> type, Level level) {
        super(type, level);
        nape = new TitanPart(this, true, 1.0F);
        eye = new TitanPart(this, false, 1.0F);
        parts = new TitanPart[]{nape, eye};
        setId(getId());
        setPersistenceRequired();
        applyKind();
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 200.0)
                .add(Attributes.MOVEMENT_SPEED, 0.3)
                .add(Attributes.FOLLOW_RANGE, 64.0)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1.0)
                .add(Attributes.ATTACK_DAMAGE, 10.0);
    }

    // ---------- Veri ----------

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        entityData.define(KIND, TitanKind.TITAN.ordinal());
        entityData.define(VARIANT, 0);
        entityData.define(HELD, -1);
        entityData.define(EYE_HURT, false);
        entityData.define(HUMAN, Optional.empty());
    }

    public TitanKind kind() {
        return TitanKind.byId(entityData.get(KIND));
    }

    public void setKind(TitanKind kind) {
        entityData.set(KIND, kind.ordinal());
        applyKind();
    }

    public int variant() {
        return entityData.get(VARIANT);
    }

    public void setVariant(int v) {
        entityData.set(VARIANT, v);
    }

    public int getHeld() {
        return entityData.get(HELD);
    }

    private void setHeld(int id) {
        entityData.set(HELD, id);
    }

    public boolean isEyeHurt() {
        return entityData.get(EYE_HURT);
    }

    @Nullable
    public UUID getHuman() {
        return entityData.get(HUMAN).orElse(null);
    }

    public void setHuman(@Nullable UUID id) {
        entityData.set(HUMAN, Optional.ofNullable(id));
    }

    public boolean isHuman(Entity e) {
        return e.getUUID().equals(getHuman());
    }

    @Nullable
    public UUID getOwner() {
        return owner;
    }

    public void setOwner(@Nullable UUID owner) {
        this.owner = owner;
    }

    public int getMode() {
        return mode;
    }

    public void setMode(int mode) {
        this.mode = mode;
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (KIND.equals(key)) applyKind();
    }

    private void applyKind() {
        if (parts == null) return;
        TitanKind k = kind();
        refreshDimensions();
        nape.resize(Math.max(1.6F, k.height * 0.2F));
        eye.resize(Math.max(1.1F, k.height * 0.14F));
        setMaxUpStep(Math.max(1.0F, k.height * 0.2F));
        if (!level().isClientSide()) {
            double speed = 0.2 + k.height * 0.008;
            if (k == TitanKind.ABNORMAL) speed *= 1.6; // Anormal titanlar koşar
            getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(speed);
        }
    }

    @Override
    public EntityDimensions getDimensions(Pose pose) {
        TitanKind k = kind();
        return EntityDimensions.scalable(k.width, k.height);
    }

    @Override
    protected Component getTypeName() {
        return Component.literal(kind().display);
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("Kind", entityData.get(KIND));
        tag.putInt("Variant", variant());
        tag.putInt("Mode", mode);
        if (owner != null) tag.putUUID("Owner", owner);
        if (getHuman() != null) tag.putUUID("Human", getHuman());
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.contains("Kind")) setKind(TitanKind.byId(tag.getInt("Kind")));
        setVariant(tag.getInt("Variant"));
        mode = tag.getInt("Mode");
        owner = tag.hasUUID("Owner") ? tag.getUUID("Owner") : null;
        setHuman(tag.hasUUID("Human") ? tag.getUUID("Human") : null);
    }

    @Nullable
    @Override
    public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty, MobSpawnType reason,
                                        @Nullable SpawnGroupData data, @Nullable CompoundTag tag) {
        TitanKind k = Titans.randomKind(random);
        setKind(k);
        setVariant(random.nextInt(k.textures.length));
        return super.finalizeSpawn(level, difficulty, reason, data, tag);
    }

    // ---------- Ense ve göz ----------

    @Override
    public boolean isMultipartEntity() {
        return true;
    }

    @Override
    public PartEntity<?>[] getParts() {
        return parts;
    }

    @Override
    public void setId(int id) {
        super.setId(id);
        if (parts != null) {
            for (int i = 0; i < parts.length; i++) parts[i].setId(id + i + 1);
        }
    }

    private void placeParts() {
        TitanKind k = kind();
        double yaw = Math.toRadians(yBodyRot);
        double fx = -Math.sin(yaw), fz = Math.cos(yaw);
        place(nape, -k.napeZ / 16.0, k.napeY / 16.0, fx, fz);
        place(eye, k.eyeZ / 16.0 + 0.2, k.eyeY / 16.0, fx, fz);
    }

    private void place(TitanPart part, double forward, double up, double fx, double fz) {
        double half = part.getBbHeight() / 2.0;
        part.xo = part.getX();
        part.yo = part.getY();
        part.zo = part.getZ();
        part.xOld = part.getX();
        part.yOld = part.getY();
        part.zOld = part.getZ();
        part.setPos(getX() + fx * forward, getY() + up - half, getZ() + fz * forward);
    }

    /** Parçalardan gelen hasar (DAoT mantığı): ense arkadan ya da yandan kesilir, sadece bıçaklı kabza keser. */
    public boolean hurtPart(TitanPart part, DamageSource source, float amount) {
        if (level().isClientSide() || isDeadOrDying()) return false;
        boolean explosion = source.is(DamageTypeTags.IS_EXPLOSION);
        Entity attacker = source.getEntity();
        if (attacker != null && hasPassenger(attacker)) return false;

        if (part.nape) {
            if (explosion) return cutNape(part, source);
            if (!(attacker instanceof LivingEntity living) || source.getDirectEntity() != attacker) return false;
            if (inFront(living)) return false;
            if (BladeItem.isLoaded(living.getMainHandItem())) return cutNape(part, source);
            if (attacker instanceof ServerPlayer p) {
                p.displayClientMessage(Component.literal("§c✖ Enseyi kesmek için bıçaklı bir Manevra Kabzası gerekir."), true);
            }
            return false;
        }

        if (isEyeHurt()) return false;
        if (!explosion) {
            if (!(attacker instanceof LivingEntity living) || source.getDirectEntity() != attacker) return false;
            if (!BladeItem.isLoaded(living.getMainHandItem())) {
                if (attacker instanceof ServerPlayer p) {
                    p.displayClientMessage(Component.literal("§c✖ Gözlere vurmak için bıçaklı bir Manevra Kabzası gerekir."), true);
                }
                return false;
            }
        }
        eyeTicks = EYE_HURT_TICKS;
        entityData.set(EYE_HURT, true);
        getNavigation().stop();
        blood(part.getX(), part.getY() + 0.3, part.getZ(), 30);
        level().playSound(null, part.getX(), part.getY(), part.getZ(), Titans.sound("titan.slash"), SoundSource.HOSTILE, 3.0F, 1.1F);
        if (attacker instanceof ServerPlayer p) p.displayClientMessage(Component.literal("§e👁 Titanın gözleri kör oldu!"), true);
        return true;
    }

    /** Saldıran titanın önündeyse ense kesilemez. */
    private boolean inFront(LivingEntity attacker) {
        double yaw = Math.toRadians(yBodyRot);
        double fx = -Math.sin(yaw), fz = Math.cos(yaw);
        double dx = attacker.getX() - getX(), dz = attacker.getZ() - getZ();
        double len = Math.sqrt(dx * dx + dz * dz);
        return len > 0.01 && (fx * dx + fz * dz) / len > 0.5;
    }

    private boolean cutNape(TitanPart part, DamageSource source) {
        level().playSound(null, part.getX(), part.getY(), part.getZ(), Titans.sound("titan.slash"), SoundSource.HOSTILE, 4.0F,
                0.9F + random.nextFloat() * 0.1F);
        blood(part.getX(), part.getY() + 0.5, part.getZ(), 50);
        return lethal(source);
    }

    private void blood(double x, double y, double z, int count) {
        ((ServerLevel) level()).sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.REDSTONE_BLOCK.defaultBlockState()),
                x, y, z, count, 0.4, 0.4, 0.4, 0.15);
    }

    /** Titanı kesin olarak öldürür. */
    boolean lethal(DamageSource source) {
        return super.hurt(source, 100000.0F);
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return super.hurt(source, amount);
        if (!level().isClientSide() && source.getDirectEntity() instanceof ServerPlayer p && hintCooldown <= 0) {
            hintCooldown = 40;
            String where = inFront(p) ? "Ense arkada! Titanın arkasına geç." : p.getY() + 1.0 < nape.getY() ? "Ense yukarıda!" : "Enseye nişan al!";
            p.displayClientMessage(Component.literal("§7Titanlar sadece §censeden§7 ölür. §e" + where), true);
        }
        return false;
    }

    // ---------- Yapay zekâ ----------

    @Override
    protected void registerGoals() {
        // Doğal bakış: arada bir yakındaki oyuncuya döner, çoğunlukla etrafa bakınır. Dur'dayken hiç kıpırdamaz.
        goalSelector.addGoal(8, new LookAtPlayerGoal(this, Player.class, 10.0F, 0.015F) {
            @Override
            public boolean canUse() {
                return !frozen() && super.canUse();
            }

            @Override
            public boolean canContinueToUse() {
                return !frozen() && super.canContinueToUse();
            }
        });
        goalSelector.addGoal(9, new net.minecraft.world.entity.ai.goal.RandomLookAroundGoal(this) {
            @Override
            public boolean canUse() {
                return !frozen() && super.canUse();
            }

            @Override
            public boolean canContinueToUse() {
                return !frozen() && super.canContinueToUse();
            }
        });
        targetSelector.addGoal(1, new NearestAttackableTargetGoal<>(this, LivingEntity.class, 10, true, false, this::canHunt));
    }

    /** Dur emri: hedefi yoksa tamamen donar. */
    private boolean frozen() {
        return isEyeHurt() || (owner != null && mode == STAY && getTarget() == null);
    }

    private boolean canHunt(LivingEntity e) {
        if ((owner != null && mode != FREE) || e instanceof PureTitan) return false;
        Long until = ignored.get(e.getUUID());
        if (until != null) {
            if (level().getGameTime() < until) return false;
            ignored.remove(e.getUUID());
        }
        if (!(e instanceof Player || e instanceof Villager)) return false;
        if (e instanceof Player p && (p.isCreative() || p.isSpectator())) return false;
        return validPrey(e);
    }

    private boolean validPrey(LivingEntity e) {
        return e.isAlive() && !(e.getVehicle() instanceof PureTitan) && !Titans.inTitanForm(e) && !isHuman(e)
                && !e.getUUID().equals(owner);
    }

    @Override
    public void aiStep() {
        super.aiStep();
        placeParts();
    }

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        if (hintCooldown > 0) hintCooldown--;
        if (punchCooldown > 0) punchCooldown--;
        if (grabCooldown > 0) grabCooldown--;

        if (eyeTicks > 0) {
            // Kör: elleri gözünde, hiç kıpırdamaz
            getNavigation().stop();
            reachTicks = 0;
            setXRot(0.0F);
            setYHeadRot(getYRot());
            yBodyRot = getYRot();
            if (--eyeTicks == 0) entityData.set(EYE_HURT, false);
            return;
        }

        tickDrops();
        dropStrayPassengers();

        if (Titans.isCondemned(this)) {
            releaseHeld();
            getNavigation().stop();
            setTarget(null);
            return;
        }

        if (getHeld() >= 0) {
            getNavigation().stop();
            Entity held = level().getEntity(getHeld());
            if (!(held instanceof LivingEntity victim) || !held.isAlive() || victim.isDeadOrDying() || held.getVehicle() != this) {
                setHeld(-1);
            } else if (owner != null && mode == STAY && !ordered) {
                // Dur emri: elinde tutar, çiğnemez
            } else if (heldTicks > 0) {
                heldTicks--;
            } else if (tickCount % CHEW_INTERVAL == 0) {
                chew(victim);
            }
            return;
        }

        LivingEntity target = getTarget();
        if (target == null) reachTicks = 0;
        if (target != null && (!target.isAlive() || target.level() != level() || distanceToSqr(target) > 160 * 160
                || !validPrey(target) || (target instanceof Player p && p.isSpectator()))) {
            setTarget(null);
            target = null;
        }
        setAggressive(target != null);
        prevTargetPos = lastTargetPos;
        lastTargetPos = target != null ? target.position() : null;

        if (frozen()) {
            // Dur: yerinden, gövdesinden ve başından hiç kıpırdamaz
            getNavigation().stop();
            setXRot(0.0F);
            setYHeadRot(getYRot());
            yBodyRot = getYRot();
        } else if (target != null) {
            chase(target);
        } else if (owner != null && mode != FREE) {
            followOwner();
        } else if (getNavigation().isDone() && random.nextInt(240) == 0) {
            // Ara ara kısa yürüyüşler, aralarda durup etrafa bakınır
            Vec3 pos = DefaultRandomPos.getPos(this, 12, 5);
            if (pos != null) getNavigation().moveTo(pos.x, pos.y, pos.z, 0.5);
        }

        if (getNavigation().isInProgress() && kind().height >= 9.0F && tickCount % 16 == 0) {
            level().playSound(null, getX(), getY(), getZ(), Titans.sound("titan.stomp"), SoundSource.HOSTILE,
                    kind().height / 6.0F, 0.8F + random.nextFloat() * 0.2F);
        }
    }

    private void chase(LivingEntity target) {
        TitanKind k = kind();
        getLookControl().setLookAt(target, 30.0F, 30.0F);
        if (target instanceof PureTitan other) {
            double reach = (getBbWidth() + other.getBbWidth()) * 0.5 + k.height * 0.3 + 1.0;
            if (distanceToSqr(other) <= reach * reach) {
                getNavigation().stop();
                if (punchCooldown <= 0) punch(other);
            } else if (tickCount % 10 == 0 || getNavigation().isDone()) {
                if (!getNavigation().moveTo(other, 1.0)) getMoveControl().setWantedPosition(other.getX(), other.getY(), other.getZ(), 1.0);
            }
            return;
        }
        if (reachTicks > 0) {
            // El uzanıyor: süre dolunca hâlâ yakalanabiliyorsa kapar, kaçtıysa ıskalar
            getNavigation().stop();
            if (--reachTicks == 0) {
                if (grabbable(target)) grab(target);
                else grabCooldown = 40;
            }
            return;
        }
        if (inGrabRange(target)) {
            getNavigation().stop();
            if (grabCooldown <= 0 && grabbable(target)) {
                reachTicks = 12;
                swing(net.minecraft.world.InteractionHand.MAIN_HAND);
            }
            return;
        }
        if (tickCount % 10 == 0 || getNavigation().isDone()) {
            if (!getNavigation().moveTo(target, 1.0)) {
                getMoveControl().setWantedPosition(target.getX(), target.getY(), target.getZ(), 1.0);
            }
        }
    }

    private boolean inGrabRange(LivingEntity target) {
        TitanKind k = kind();
        double reach = getBbWidth() * 0.5 + k.height * 0.3 + 1.0;
        double dx = target.getX() - getX(), dz = target.getZ() - getZ();
        double dy = target.getY() - getY();
        return dx * dx + dz * dz <= reach * reach && dy > -3.0 && dy < k.height;
    }

    /** Menzilde, önünde, arada blok yok ve ODM ile hızla uçmuyorsa yakalanabilir. */
    private boolean grabbable(LivingEntity target) {
        if (!target.isAlive() || !inGrabRange(target) || !canReach(target)) return false;
        double yaw = Math.toRadians(yBodyRot);
        double fx = -Math.sin(yaw), fz = Math.cos(yaw);
        double dx = target.getX() - getX(), dz = target.getZ() - getZ();
        double len = Math.sqrt(dx * dx + dz * dz);
        if (len > getBbWidth() * 0.5 && (fx * dx + fz * dz) / len < 0.0) return false; // arkasındaysa
        Vec3 last = prevTargetPos;
        if (last != null && !target.onGround() && target.position().distanceTo(last) > 0.45) return false; // hızlı uçuyor
        return true;
    }

    private void followOwner() {
        if (!(level() instanceof ServerLevel sl)) return;
        ServerPlayer o = sl.getServer().getPlayerList().getPlayer(owner);
        if (mode != FOLLOW || o == null || o.level() != level()) {
            getNavigation().stop();
            return;
        }
        double near = 5.0 + kind().height * 0.5;
        if (distanceToSqr(o) > near * near) {
            if (tickCount % 10 == 0) {
                if (!getNavigation().moveTo(o, 0.9)) getMoveControl().setWantedPosition(o.getX(), o.getY(), o.getZ(), 0.9);
            }
        } else {
            getNavigation().stop();
        }
    }

    private void grab(LivingEntity target) {
        if (target instanceof Player p && (p.isCreative() || p.isSpectator())) return;
        if (Cuffs.isCuffed(target)) Cuffs.uncuff(target, null);
        target.stopRiding();
        if (!target.startRiding(this, true)) return;
        setHeld(target.getId());
        heldTicks = HOLD_TICKS;
        getNavigation().stop();
        if (target instanceof ServerPlayer sp) {
            sp.displayClientMessage(Component.literal("§4§lBir titan seni yakaladı!"), true);
        }
    }

    /** Saniyede 1 kalp: zırh korumaz. Can bitince titan yutar. */
    private void chew(LivingEntity victim) {
        level().playSound(null, victim.getX(), victim.getY(), victim.getZ(), Titans.sound("titan.bite"), SoundSource.HOSTILE, 1.5F,
                0.9F + random.nextFloat() * 0.2F);
        blood(victim.getX(), victim.getY() + victim.getBbHeight() * 0.5, victim.getZ(), 25);
        // Hangi titan olursa olsun 7 ısırıkta yer (güç sıralaması sadece titanlar arasında)
        float bite = victim.getMaxHealth() / 7.0F + 0.01F;
        if (victim.getHealth() > bite) {
            victim.invulnerableTime = 0;
            victim.hurt(damageSources().generic(), bite);
            return;
        }
        // Son ısırık: yutar
        allowDismount = true;
        victim.stopRiding();
        allowDismount = false;
        setHeld(-1);
        grabCooldown = 60;
        setTarget(null);
        java.util.List<TitanPowers.Power> taken = Titans.powersOf(getServer(), victim.getUUID());
        victim.invulnerableTime = 0;
        victim.hurt(damageSources().mobAttack(this), 10000.0F);
        // Titan gücü taşıyan birini yedi: güç bu titana geçer (köylünün ölümüyle silinmeden önce ayrıldı)
        if (!taken.isEmpty() && !victim.isAlive()) Titans.inherit(this, taken, victim.getType());
    }

    /** Elinde tutması gerekmeyen (emirsiz kalmış) yolcuları yavaşça yere bırakır. */
    private void dropStrayPassengers() {
        for (Entity e : new java.util.ArrayList<>(getPassengers())) {
            if (isHuman(e)) continue;
            if (e.getId() == getHeld() && e.isAlive() && !(e instanceof LivingEntity l && l.isDeadOrDying())) continue;
            setDown(e);
        }
    }

    private void setDown(Entity e) {
        allowDismount = true;
        e.stopRiding();
        allowDismount = false;
        if (e.getVehicle() == this) return;
        drops.put(e.getId(), 4);
        placeOnGround(e);
        if (level() instanceof ServerLevel sl) {
            sl.getChunkSource().broadcast(this, new net.minecraft.network.protocol.game.ClientboundSetPassengersPacket(this));
        }
    }

    /** Minecraft canlıyı titanın tepesine koyar. Bunu ezip birkaç tick boyunca önündeki zemine yerleştirir. */
    private void tickDrops() {
        if (drops.isEmpty()) return;
        drops.entrySet().removeIf(entry -> {
            Entity e = level().getEntity(entry.getKey());
            if (e == null || !e.isAlive() || e.isPassenger()) return true;
            placeOnGround(e);
            entry.setValue(entry.getValue() - 1);
            return entry.getValue() <= 0;
        });
    }

    private void placeOnGround(Entity e) {
        double yaw = Math.toRadians(yBodyRot);
        double forward = getBbWidth() * 0.5 + e.getBbWidth() + 1.0;
        double x = getX() - Math.sin(yaw) * forward, z = getZ() + Math.cos(yaw) * forward;
        double y = getY();
        // Bloğun içine düşmesin: boş yer bulana kadar yukarı, sonra zemine kadar aşağı
        for (int i = 0; i < 8 && !level().noCollision(e, e.getDimensions(e.getPose()).makeBoundingBox(x, y, z)); i++) y += 1.0;
        for (int i = 0; i < 12 && level().noCollision(e, e.getDimensions(e.getPose()).makeBoundingBox(x, y - 1.0, z)); i++) y -= 1.0;
        e.fallDistance = 0.0F;
        e.setDeltaMovement(Vec3.ZERO);
        e.teleportTo(x, Math.floor(y), z);
        if (level() instanceof ServerLevel sl) {
            sl.getChunkSource().broadcast(e, new net.minecraft.network.protocol.game.ClientboundTeleportEntityPacket(e));
        }
    }

    /** Başka bir titana yumruk: 5 yumrukta ensesi parçalanır. */
    private void punch(PureTitan other) {
        punchCooldown = 20;
        swing(net.minecraft.world.InteractionHand.MAIN_HAND);
        level().playSound(null, other.getX(), other.getY() + other.getBbHeight() * 0.6, other.getZ(), Titans.sound("titan.punch"),
                SoundSource.HOSTILE, 4.0F, 0.8F + random.nextFloat() * 0.2F);
        other.blood(other.getX(), other.getY() + other.getBbHeight() * 0.7, other.getZ(), 40);
        other.titanHits += kind().punch();
        if (other.titanHits >= other.kind().toughness()) {
            other.lethal(damageSources().mobAttack(this));
            setTarget(null);
            return;
        }
        other.defendAgainst(this);
    }

    /** Başka bir titan vurunca karşılık verir (en son vuranla dövüşür). */
    private void defendAgainst(PureTitan attacker) {
        if (Titans.isCondemned(this) || !isAlive()) return;
        releaseHeld();
        setTarget(attacker);
    }

    /** Titanın gözünden ve ağız hizasından hedefe arada blok olmadan ulaşılabiliyor mu. */
    private boolean canReach(LivingEntity target) {
        if (!hasLineOfSight(target)) return false;
        TitanKind k = kind();
        Vec3 mouth = new Vec3(getX(), getY() + k.eyeY / 16.0 - 0.5, getZ());
        Vec3 to = target.position().add(0, target.getBbHeight() * 0.5, 0);
        return level().clip(new net.minecraft.world.level.ClipContext(mouth, to, net.minecraft.world.level.ClipContext.Block.COLLIDER,
                net.minecraft.world.level.ClipContext.Fluid.NONE, this)).getType() == net.minecraft.world.phys.HitResult.Type.MISS;
    }

    /** Sahibinin emri: hedefe saldır. */
    public void orderAttack(LivingEntity target) {
        setTarget(target);
    }

    /** Elindekini bırakır ve ona bir süre kendiliğinden dokunmaz. */
    public void releaseHeldAndIgnore(int ticks) {
        Entity held = getHeld() >= 0 ? level().getEntity(getHeld()) : null;
        if (held != null) ignore(held.getUUID(), ticks);
        releaseHeld();
    }

    /** Elindekini hasar vermeden yere bırakır. */
    public void releaseHeld() {
        int id = getHeld();
        setHeld(-1);
        heldTicks = 0;
        grabCooldown = 60;
        if (id < 0) return;
        Entity held = level().getEntity(id);
        if (held == null || held.getVehicle() != this) return;
        setDown(held);
        if (held instanceof ServerPlayer sp) {
            sp.displayClientMessage(Component.literal("§a✔ Titan seni yavaşça yere bıraktı."), true);
        }
    }

    public void setOrdered(boolean ordered) {
        this.ordered = ordered;
    }

    /** İptal edilen hedefe bir süre kendiliğinden saldırmaz. */
    public void ignore(UUID id, int ticks) {
        ignored.put(id, level().getGameTime() + ticks);
    }

    /** Yaratıcı modda tıklayınca/vurunca titan yumurtası verme. */
    @Nullable
    @Override
    public net.minecraft.world.item.ItemStack getPickResult() {
        return null;
    }

    // ---------- Sesler ----------

    @Nullable
    @Override
    protected net.minecraft.sounds.SoundEvent getAmbientSound() {
        return kind() == TitanKind.SAD ? Titans.sound("titan.sad") : null;
    }

    @Override
    public int getAmbientSoundInterval() {
        return 240;
    }

    @Override
    protected float getSoundVolume() {
        return 2.0F;
    }

    /** Yakalanan kişi titanın elinde ayakta durur. */
    @Override
    public boolean shouldRiderSit() {
        return false;
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    protected void doPush(Entity entity) {
    }

    @Override
    public boolean isPushedByFluid() {
        return false;
    }

    @Override
    public boolean removeWhenFarAway(double distance) {
        return false;
    }

    // ---------- Ölüm ----------

    @Override
    public void die(DamageSource source) {
        super.die(source);
        if (level() instanceof ServerLevel sl) {
            sl.playSound(null, getX(), getY(), getZ(), Titans.sound("titan.steam"), SoundSource.HOSTILE, 3.0F, 1.0F);
            allowDismount = true;
            Titans.titanDied(this);
            ejectPassengers();
            setHeld(-1);
        }
    }

    @Override
    protected void tickDeath() {
        ++deathTime;
        if (level() instanceof ServerLevel sl && deathTime % 4 == 0) {
            sl.sendParticles(ParticleTypes.CLOUD, getX(), getY() + getBbHeight() * 0.5, getZ(),
                    12, getBbWidth(), getBbHeight() * 0.4, getBbWidth(), 0.05);
        }
        if (deathTime >= 60 && !level().isClientSide() && !isRemoved()) {
            level().broadcastEntityEvent(this, (byte) 60);
            remove(Entity.RemovalReason.KILLED);
        }
    }

    // ---------- Animasyon ----------

    private static RawAnimation loop(String name) {
        return LOOPS.computeIfAbsent(name, n -> RawAnimation.begin().thenLoop(n));
    }

    private PlayState animate(AnimationState<PureTitan> state) {
        TitanKind k = kind();
        if (isDeadOrDying()) {
            if (k.death == null) return PlayState.STOP;
            return state.setAndContinue(RawAnimation.begin().thenPlayAndHold(k.death));
        }
        if (getHeld() >= 0) return state.setAndContinue(loop(k.eat));
        if (isEyeHurt()) return state.setAndContinue(loop(k.hasEyeHurt() ? "eyehurt" : k.idle));
        if (state.isMoving()) return state.setAndContinue(loop(isAggressive() ? k.run : k.walk));
        return state.setAndContinue(loop(k.idle));
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "main", 5, this::animate));
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return cache;
    }
}
