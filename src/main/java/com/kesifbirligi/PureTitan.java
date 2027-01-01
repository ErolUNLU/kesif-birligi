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
import net.minecraft.world.phys.AABB;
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
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * Saf titan. Sadece ensesi kılıç veya baltayla kesilince ölür, gözüne vurulursa bir süre kör kalır.
 * Yakaladığı oyuncuyu veya köylüyü ağzına götürüp yer.
 * Sahibi (kraliyet kanlı titan kullanıcısı) varsa ona saldırmaz ve onun emirlerini dinler.
 */
public class PureTitan extends PathfinderMob implements GeoEntity {
    /** İstemci: "Seçililer hariç" modunda hariç tutulan titanlar kırmızı parlar (sunucuda hep boş). */
    public static final java.util.Set<Integer> RED_GLOW = java.util.concurrent.ConcurrentHashMap.newKeySet();

    @Override
    public int getTeamColor() {
        return RED_GLOW.contains(getId()) ? 0xFF4040 : super.getTeamColor();
    }

    private static final EntityDataAccessor<Integer> KIND = SynchedEntityData.defineId(PureTitan.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> VARIANT = SynchedEntityData.defineId(PureTitan.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> HELD = SynchedEntityData.defineId(PureTitan.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> EYE_HURT = SynchedEntityData.defineId(PureTitan.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Optional<UUID>> HUMAN = SynchedEntityData.defineId(PureTitan.class, EntityDataSerializers.OPTIONAL_UUID);
    /** Kolların uzandığı canlı ve kol durumu: 0 yok, 1 iki kol öne, 2 sol kolla kapma, 3 sağ kolla kapma, 4 avuçta tutma. */
    private static final EntityDataAccessor<Integer> REACH_TARGET = SynchedEntityData.defineId(PureTitan.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Byte> REACH_MODE = SynchedEntityData.defineId(PureTitan.class, EntityDataSerializers.BYTE);
    /** Bit 0: uyuyor, bit 1: anormal koşu. */
    private static final EntityDataAccessor<Byte> STATE = SynchedEntityData.defineId(PureTitan.class, EntityDataSerializers.BYTE);
    /** Sahibini taşıma: 0 yok, 1 avucunda (Beni Koru), 2 omzunda. */
    private static final EntityDataAccessor<Byte> CARRY = SynchedEntityData.defineId(PureTitan.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Integer> CARRIED = SynchedEntityData.defineId(PureTitan.class, EntityDataSerializers.INT);
    public static final int GUARD = 3;
    private static final double GESTURE_RADIUS = 30.0;

    /** Sahibi olan titanların modları. */
    public static final int FOLLOW = 0, STAY = 1, FREE = 2;
    /** Yakaladıktan sonra 4 sn bekler, sonra saniyede 1 kalp çiğner. */
    private static final int CHEW_INTERVAL = 20;
    private static final Map<String, RawAnimation> LOOPS = new HashMap<>();

    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
    private final TitanPart nape, eye;
    private final TitanPart[] parts;

    @Nullable private UUID owner;
    /** Kurucu emri: kontrolü alan Kurucu (null: yok); emir kalkınca önceki sahibi, modu ve nöbet yeri geri gelir. */
    @Nullable private UUID founder, prevOwner;
    /** Dur emrinin verildiği yer: biri Kurucu'ya saldırıp titan onu hallettikten sonra buraya döner. */
    @Nullable private Vec3 stayAnchor;
    private int prevMode = FREE;
    /** Kurucu'ya hasar veren: titan ne olursa olsun onu kovalar ve öldürür (sahibi, modu, mesafesi fark etmez). */
    @Nullable private UUID punishTarget;
    @Nullable private net.minecraft.core.BlockPos prevGuard;
    /** Yeni doğan her titan serbest başlar; takip için emir verilir. */
    private int mode = FREE;
    private int heldTicks, eyeTicks, grabCooldown, hintCooldown, punchCooldown, reachTicks;
    /** Hedefin bir önceki tickteki konumu (hızını ölçmek için). */
    @Nullable private Vec3 lastTargetPos, prevTargetPos;
    /** Başka titanlardan yediği yumruk sayısı. */
    private int titanHits;
    /** Saf titana dönüşen köylünün bütün kaydı (kimliği dahil): güç yiyince aynı köylü geri gelir. */
    @Nullable private CompoundTag origin;

    @Nullable
    public CompoundTag origin() {
        return origin;
    }

    public void setOrigin(@Nullable CompoundTag tag) {
        origin = tag;
    }
    /** Sahibinin saldırı emri sürüyor mu (Dur modunda bile saldırır ve yer). */
    @Nullable private UUID orderTarget;
    /** Dondurulduğu anda baktığı yön (kör, uyku, Dur). NaN: donmuş değil. */
    private float lockYaw = Float.NaN;
    /** Bırakılan canlılar: Minecraft'ın otomatik yerleştirmesini ezmek için birkaç tick yere konur. */
    private final Map<Integer, Integer> drops = new HashMap<>();
    /** Saldırısı iptal edilen hedefler: bu süre dolana kadar kendiliğinden avlanmaz. */
    private final Map<UUID, Long> ignored = new HashMap<>();
    /** Yolcuyu bilerek indirirken true olur, yoksa yakalananlar ve içerideki insan inemez. */
    boolean allowDismount;
    /** Nöbet tuttuğu yer. */
    @Nullable private net.minecraft.core.BlockPos guardPos;
    private int abnormalRunTicks, wakeTicks, carryWaitTicks;
    /** Taşımak için gidip alacağı oyuncu ve taşıma şekli. */
    @Nullable private UUID carryFor;
    private int carryWant;
    /** Taşınan oyuncu inmek istedi: sonraki tick yere bırakılır. */
    boolean releaseCarry;
    /** İstemci: kolların ağırlıkları (önceki ve şimdiki tick). */
    public float armL, armR, armLO, armRO;

    public PureTitan(EntityType<? extends PureTitan> type, Level level) {
        super(type, level);
        nape = new TitanPart(this, true, 1.0F);
        eye = new TitanPart(this, false, 1.0F);
        parts = new TitanPart[]{nape, eye};
        setId(getId());
        setPersistenceRequired();
        applyKind();
        // Yol bulurken sudan kaçınmaz (suda karadaki gibi yürür)
        setPathfindingMalus(net.minecraft.world.level.pathfinder.BlockPathTypes.WATER, 0.0F);
        setPathfindingMalus(net.minecraft.world.level.pathfinder.BlockPathTypes.WATER_BORDER, 0.0F);
    }

    /** Titanlar suda yavaşlamaz ve yüzmez: dibe basıp karadaki gibi yürür. */
    @Override
    public boolean isAffectedByFluids() {
        return false;
    }

    /** Suyun altında kalan titan boğulmaz. */
    @Override
    public boolean canBreatheUnderwater() {
        return true;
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
        entityData.define(REACH_TARGET, -1);
        entityData.define(REACH_MODE, (byte) 0);
        entityData.define(STATE, (byte) 0);
        entityData.define(CARRY, (byte) 0);
        entityData.define(CARRIED, -1);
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

    public int reachTarget() {
        return entityData.get(REACH_TARGET);
    }

    public int reachMode() {
        return entityData.get(REACH_MODE);
    }

    private void setReach(int target, int mode) {
        entityData.set(REACH_TARGET, target);
        entityData.set(REACH_MODE, (byte) mode);
    }

    private boolean stateBit(int bit) {
        return (entityData.get(STATE) & bit) != 0;
    }

    private void setStateBit(int bit, boolean on) {
        byte b = entityData.get(STATE);
        entityData.set(STATE, (byte) (on ? b | bit : b & ~bit));
    }

    public boolean isSleeping() {
        return stateBit(1);
    }

    public boolean isAbnormalRunning() {
        return stateBit(2);
    }

    public int carryMode() {
        return entityData.get(CARRY);
    }

    public int getCarried() {
        return entityData.get(CARRIED);
    }

    public boolean isCarrying(Entity e) {
        return carryMode() != 0 && getCarried() == e.getId();
    }

    /** Sahibini almaya git: 1 avucuna (Beni Koru), 2 omzuna. */
    public void requestCarry(ServerPlayer p, int how) {
        releaseHeld();
        setTarget(null);
        carryFor = p.getUUID();
        carryWant = how;
        carryWaitTicks = 600;
    }

    public boolean wantsToCarry() {
        return carryFor != null;
    }

    private boolean startCarry(ServerPlayer p, int how) {
        carryFor = null;
        if (p.isPassenger()) p.stopRiding();
        if (!p.startRiding(this, true)) return false;
        entityData.set(CARRY, (byte) how);
        entityData.set(CARRIED, p.getId());
        getNavigation().stop();
        p.displayClientMessage(Keys.line(how == 1 ? "§a✔ Titanın seni avucuna aldı. §7W/A/S/D ile yönet, inmek için: "
                : "§a✔ Titanın seni omzuna aldı. §7W/A/S/D ile yönet, inmek için: ", Keys.SNEAK, ""), true);
        return true;
    }

    /** Taşıdığı sahibini yere bırakır. */
    public void stopCarry() {
        carryFor = null;
        releaseCarry = false;
        int id = getCarried();
        entityData.set(CARRY, (byte) 0);
        entityData.set(CARRIED, -1);
        Entity e = id >= 0 ? level().getEntity(id) : null;
        if (e != null && e.getVehicle() == this) setDown(e);
    }

    @Nullable
    public net.minecraft.core.BlockPos getGuardPos() {
        return guardPos;
    }

    public void setGuard(@Nullable net.minecraft.core.BlockPos pos) {
        guardPos = pos;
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

    @Nullable
    public UUID getFounder() {
        return founder;
    }

    public boolean isFounderControlled() {
        return founder != null;
    }

    /** Kurucu'ya saldırana kilitlenir. */
    public void punish(LivingEntity target) {
        if (target == this || isHuman(target)) return;
        punishTarget = target.getUUID();
        wakeUp();
        setTarget(target);
    }

    /** Kurucu emri: titan geçici olarak Kurucu'nun olur (önceki sahibi ve modu saklanır). */
    public void applyFounder(UUID id) {
        if (founder == null) {
            prevOwner = owner;
            prevMode = mode;
            prevGuard = guardPos;
        }
        founder = id;
        owner = id;
        guardPos = null;
        if (carryMode() != 0 || wantsToCarry()) stopCarry();
    }

    /** Kurucu'nun Serbest emri: titan eski haline (sahibine ya da serbest avlanmaya) döner. */
    public void releaseFounder() {
        if (founder == null) return;
        owner = prevOwner;
        mode = prevOwner == null ? FREE : prevMode;
        guardPos = prevGuard;
        if (mode == GUARD && guardPos == null) mode = STAY;
        founder = null;
        prevOwner = null;
        prevGuard = null;
        orderTarget = null;
        setTarget(null);
        getNavigation().stop();
    }

    public void setMode(int mode) {
        if (mode == STAY) stayAnchor = position();
        this.mode = mode;
    }

    private boolean nearAnchor() {
        if (stayAnchor == null) return true;
        double r = 2.0 + getBbWidth() * 0.5;
        double dx = getX() - stayAnchor.x, dz = getZ() - stayAnchor.z;
        return dx * dx + dz * dz < r * r;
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
        if (origin != null) tag.put("Origin", origin);
        tag.putInt("Variant", variant());
        // Kurucu emri de kaydedilir (bölge boşalıp yeniden yüklenince emir kaybolmasın);
        // Kurucu yoksa ya da artık emretmiyorsa yüklenince eski haline döner
        if (founder != null) {
            tag.putUUID("Founder", founder);
            tag.putInt("FounderMode", mode);
            if (guardPos != null) tag.putLong("FounderGuard", guardPos.asLong());
        }
        UUID savedOwner = founder != null ? prevOwner : owner;
        net.minecraft.core.BlockPos savedGuard = founder != null ? prevGuard : guardPos;
        tag.putInt("Mode", founder != null ? prevMode : mode);
        if (savedOwner != null) tag.putUUID("Owner", savedOwner);
        if (getHuman() != null) tag.putUUID("Human", getHuman());
        if (savedGuard != null) tag.putLong("Guard", savedGuard.asLong());
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.contains("Kind")) setKind(TitanKind.byId(tag.getInt("Kind")));
        origin = tag.contains("Origin") ? tag.getCompound("Origin") : null;
        setVariant(tag.getInt("Variant"));
        mode = tag.getInt("Mode");
        owner = tag.hasUUID("Owner") ? tag.getUUID("Owner") : null;
        setHuman(tag.hasUUID("Human") ? tag.getUUID("Human") : null);
        guardPos = tag.contains("Guard") ? net.minecraft.core.BlockPos.of(tag.getLong("Guard")) : null;
        if (mode == GUARD && guardPos == null) mode = STAY;
        if (tag.hasUUID("Founder")) {
            prevOwner = owner;
            prevMode = mode;
            prevGuard = guardPos;
            founder = tag.getUUID("Founder");
            owner = founder;
            mode = tag.getInt("FounderMode");
            guardPos = tag.contains("FounderGuard") ? net.minecraft.core.BlockPos.of(tag.getLong("FounderGuard")) : null;
            if (mode == GUARD && guardPos == null) mode = STAY;
        }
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

    /** Dokunulmaz kişiye hiçbir şekilde (emirle bile) kilitlenmez. */
    @Override
    public void setTarget(@Nullable LivingEntity target) {
        if (target != null && Dokunulmaz.blocks(target, this)) target = null;
        super.setTarget(target);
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
        wakeUp();
        boolean explosion = source.is(DamageTypeTags.IS_EXPLOSION);
        Entity attacker = source.getEntity();
        // Dönüşüm patlaması: sadece 20 blok içindeki titanları öldürür (patlamanın kendisi 48 bloğa kadar uzanıyordu)
        if (explosion && attacker instanceof ShifterTitan shifter && shifter.distanceTo(this) > 20.0F) return false;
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
        eyeTicks = KbConfig.ticks(KbConfig.PT_BLIND);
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
        boolean killed = lethal(source);
        if (killed && source.getEntity() instanceof ServerPlayer p) NapeStats.add(p);
        return killed;
    }

    private void blood(double x, double y, double z, int count) {
        ((ServerLevel) level()).sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.REDSTONE_BLOCK.defaultBlockState()),
                x, y, z, count, 0.4, 0.4, 0.4, 0.15);
        // DAoT EffectPayload "blood": göz ve ense vuruşlarında kan efekti
        if (count >= 30) AaaFx.blood(level(), x, y, z, 1.0F);
    }

    /** Titanı kesin olarak öldürür. */
    boolean lethal(DamageSource source) {
        return super.hurt(source, 100000.0F);
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return super.hurt(source, amount);
        if (!level().isClientSide() && source.getEntity() != null && !hasPassenger(source.getEntity())) wakeUp();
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
        return isEyeHurt() || isSleeping() || carryMode() != 0 || (owner != null && mode == STAY && getTarget() == null && nearAnchor());
    }

    private boolean canHunt(LivingEntity e) {
        if ((owner != null && mode != FREE) || e instanceof PureTitan || isSleeping() || carryFor != null) return false;
        // Saf titanlar Kurucu'ya asla saldırmaz
        if (KurucuEmir.isFounder(e)) return false;
        if (Dokunulmaz.blocks(e, this)) return false;
        Long until = ignored.get(e.getUUID());
        if (until != null) {
            if (level().getGameTime() < until) return false;
            ignored.remove(e.getUUID());
        }
        if (e instanceof ShifterTitan st) {
            // Şifter titan: sahipsizler saldırır; sahibinin kendi bedenine Serbest'te bile saldırmaz
            return st.isAlive() && !st.isDefeated() && !st.isTransforming() && (owner == null || !owner.equals(st.getShifter()));
        }
        if (!(e instanceof Player || e instanceof Villager)) return false;
        if (e instanceof Player p && (p.isCreative() || p.isSpectator())) return false;
        return validPrey(e);
    }

    private boolean validPrey(LivingEntity e) {
        if (KurucuEmir.isFounder(e) || KristalUyku.sealed(e)) return false;
        if (e.getUUID().equals(punishTarget)) return e.isAlive();
        return e.isAlive() && !(e.getVehicle() instanceof PureTitan) && !(e.getVehicle() instanceof ShifterTitan) && !Titans.inTitanForm(e) && !isHuman(e)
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
        if (tickCount % 100 == 1) {
            var follow = getAttribute(Attributes.FOLLOW_RANGE);
            double sight = KbConfig.d(KbConfig.PT_SIGHT);
            if (follow != null && follow.getBaseValue() != sight) follow.setBaseValue(sight);
        }
        if (hintCooldown > 0) hintCooldown--;
        if (punchCooldown > 0) punchCooldown--;
        if (grabCooldown > 0) grabCooldown--;

        if (eyeTicks > 0) {
            // Kör: elleri gözünde, hiç kıpırdamaz
            reachTicks = 0;
            lockRotation();
            setReach(-1, 0);
            if (eyeTicks % 6 == 0 && level() instanceof ServerLevel sl) {
                // Gözler buhar çıkararak iyileşir
                sl.sendParticles(ParticleTypes.CLOUD, eye.getX(), eye.getY() + eye.getBbHeight() * 0.5, eye.getZ(),
                        3, eye.getBbWidth() * 0.3, 0.1, eye.getBbWidth() * 0.3, 0.02);
            }
            if (--eyeTicks == 0) entityData.set(EYE_HURT, false);
            return;
        }

        tickDrops();
        dropStrayPassengers();
        if (tickCarry()) return;
        if (wakeTicks > 0) wakeTicks--;

        if (Titans.isCondemned(this)) {
            setReach(-1, 0);
            releaseHeld();
            getNavigation().stop();
            setTarget(null);
            return;
        }

        if (getHeld() >= 0) {
            getNavigation().stop();
            setReach(-1, 0);
            Entity held = level().getEntity(getHeld());
            boolean dropForOrder = false;
            if (!(held instanceof LivingEntity victim) || !held.isAlive() || victim.isDeadOrDying() || held.getVehicle() != this) {
                setHeld(-1);
            } else if (orderTarget != null && !held.getUUID().equals(orderTarget)) {
                // Saldır emri: elindekini hemen bırakır (bir süre ona dokunmaz) ve hedefe gider
                releaseHeldAndIgnore(200);
                dropForOrder = true;
            } else if (owner != null && mode == STAY && orderTarget == null) {
                // Dur emri: elinde tutar, çiğnemez
            } else if (heldTicks > 0) {
                heldTicks--;
            } else if (tickCount % CHEW_INTERVAL == 0) {
                chew(victim);
            }
            if (!dropForOrder) return;
        }

        tickPunish();
        LivingEntity target = getTarget();
        if (target == null) reachTicks = 0;
        boolean punishing = target != null && target.getUUID().equals(punishTarget);
        if (target != null && (!target.isAlive() || target.level() != level() || (!punishing && distanceToSqr(target) > KbConfig.d(KbConfig.PT_LOSE) * KbConfig.d(KbConfig.PT_LOSE))
                || !validPrey(target) || (target instanceof Player p && p.isSpectator()))) {
            setTarget(null);
            target = null;
        }
        if (mode == GUARD && owner != null) target = tickGuard(target);
        if (roarCall != null && target != null && !punishing && position().distanceToSqr(roarCall) > 20.0 * 20.0) {
            // Dişi Titan'ın kükremesine koşarken yoldakilere takılmaz
            setTarget(null);
            target = null;
        }
        tickSleep(target);
        if (isSleeping()) {
            setTarget(null);
            target = null;
        }
        setAggressive(target != null);
        prevTargetPos = lastTargetPos;
        lastTargetPos = target != null ? target.position() : null;
        applySpeed(target);
        if (target == null || target instanceof PureTitan) setReach(-1, 0);

        if (frozen()) {
            // Dur ve uyku: yerinden, gövdesinden ve başından hiç kıpırdamaz
            lockRotation();
        } else if (target != null) {
            lockYaw = Float.NaN;
            chase(target);
        } else if (tickRoarCall(null)) {
            // Dişi Titan'ın kükremesine koşuyor
        } else if (owner != null && mode == STAY && stayAnchor != null) {
            // Dur: Kurucu'ya saldıranı hallettikten sonra yerine döner, orada yine donar
            lockYaw = Float.NaN;
            if (tickCount % 10 == 0 || getNavigation().isDone()) {
                if (!getNavigation().moveTo(stayAnchor.x, stayAnchor.y, stayAnchor.z, 1.0)) {
                    getMoveControl().setWantedPosition(stayAnchor.x, stayAnchor.y, stayAnchor.z, 1.0);
                }
            }
        } else if (mode == GUARD && guardPos != null) {
            lockYaw = Float.NaN;
            returnToGuard();
        } else if (owner != null && mode != FREE) {
            lockYaw = Float.NaN;
            followOwner();
        } else if (getNavigation().isDone() && random.nextInt(240) == 0) {
            // Ara ara kısa yürüyüşler, aralarda durup etrafa bakınır
            Vec3 pos = DefaultRandomPos.getPos(this, 12, 5);
            if (pos != null) getNavigation().moveTo(pos.x, pos.y, pos.z, 1.0);
        }

        if (getNavigation().isInProgress() && kind().height >= 9.0F && tickCount % 16 == 0) {
            level().playSound(null, getX(), getY(), getZ(), Titans.sound("titan.stomp"), SoundSource.HOSTILE,
                    kind().height / 6.0F, 0.8F + random.nextFloat() * 0.2F);
        }
    }

    /** Kurucu'ya saldıranı kovalama: ölene ya da başka boyuta gidene kadar. */
    private void tickPunish() {
        if (punishTarget == null || !(level() instanceof ServerLevel sl)) return;
        Entity e = sl.getEntity(punishTarget);
        if (!(e instanceof LivingEntity l) || !l.isAlive() || l.isDeadOrDying() || KurucuEmir.isFounder(l)) {
            punishTarget = null;
            return;
        }
        if (isSleeping()) wakeUp();
        if (getTarget() != l) setTarget(l);
        if (distanceToSqr(l) > 150.0 * 150.0 && tickCount % 20 == 0) getNavigation().moveTo(l, 1.3);
    }

    private void chase(LivingEntity target) {
        TitanKind k = kind();
        getLookControl().setLookAt(target, 30.0F, 30.0F);
        if (target instanceof ShifterTitan shifter) {
            // Şifter titana yumruk (DAoT: saf titan hasarı yarıya iner)
            double reach = (getBbWidth() + 2.0) * 0.5 + k.height * 0.3 + 2.0;
            if (distanceToSqr(shifter) <= reach * reach) {
                getNavigation().stop();
                if (punchCooldown <= 0) {
                    punchCooldown = 20;
                    swing(net.minecraft.world.InteractionHand.MAIN_HAND);
                    level().playSound(null, shifter.getX(), shifter.getY() + 4.0, shifter.getZ(), Titans.sound("titan.punch"),
                            SoundSource.HOSTILE, 4.0F, 0.8F + random.nextFloat() * 0.2F);
                    shifter.hurt(damageSources().mobAttack(this), KbConfig.f(KbConfig.PT_VS_SHIFTER) + k.height);
                }
            } else if (tickCount % 10 == 0 || getNavigation().isDone()) {
                if (!getNavigation().moveTo(shifter, 1.0)) getMoveControl().setWantedPosition(shifter.getX(), shifter.getY(), shifter.getZ(), 1.0);
            }
            return;
        }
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
        if (!(target instanceof Player || target instanceof Villager)) {
            // Oyuncu ve köylü dışındaki her canlı: eline almaz, tek vuruşta öldürür
            double reach = (getBbWidth() + target.getBbWidth()) * 0.5 + k.height * 0.3 + 1.0;
            if (distanceToSqr(target) <= reach * reach) {
                getNavigation().stop();
                if (punchCooldown <= 0) {
                    punchCooldown = 20;
                    swing(net.minecraft.world.InteractionHand.MAIN_HAND);
                    level().playSound(null, target.getX(), target.getY(), target.getZ(), Titans.sound("titan.punch"),
                            SoundSource.HOSTILE, 3.0F, 0.8F + random.nextFloat() * 0.2F);
                    blood(target.getX(), target.getY() + target.getBbHeight() * 0.5, target.getZ(), 20);
                    target.invulnerableTime = 0;
                    target.hurt(titanDamage(), Math.max(10000.0F, target.getMaxHealth() * 100.0F));
                    if (target.isAlive()) target.kill();
                    if (target.getUUID().equals(punishTarget)) punishTarget = null;
                    setTarget(null);
                }
            } else if (tickCount % 10 == 0 || getNavigation().isDone()) {
                if (!getNavigation().moveTo(target, 1.0)) getMoveControl().setWantedPosition(target.getX(), target.getY(), target.getZ(), 1.0);
            }
            return;
        }
        // Kollar: av 30 blok içinde görünüyorsa iki kol öne uzanır, yakalarken yakın taraftaki kol kapar
        if (reachTicks > 0) {
            setReach(target.getId(), leftSide(target) ? 2 : 3);
        } else if (distanceToSqr(target) < GESTURE_RADIUS * GESTURE_RADIUS && hasLineOfSight(target)) {
            setReach(target.getId(), 1);
        } else {
            setReach(-1, 0);
        }
        if (reachTicks > 0) {
            // El uzanıyor: titan yürümeye devam eder, süre dolunca el savrularak 1,5 blok daha uzağa yetişir
            if (tickCount % 5 == 0) getNavigation().moveTo(target, 1.0);
            if (--reachTicks == 0) {
                if (grabbable(target, 1.5)) grab(target);
                else grabCooldown = target.onGround() ? 10 : 40; // yerdekini hemen tekrar dener, havadakini 2 sn bekler
            }
            return;
        }
        if (inGrabRange(target, 0.0)) {
            if (grabCooldown <= 0 && grabbable(target, 0.0)) {
                reachTicks = 12;
                swing(net.minecraft.world.InteractionHand.MAIN_HAND);
            }
            if (tickCount % 5 == 0) getNavigation().moveTo(target, 1.0);
            return;
        }
        if (tickCount % 10 == 0 || getNavigation().isDone()) {
            if (!getNavigation().moveTo(target, 1.0)) {
                getMoveControl().setWantedPosition(target.getX(), target.getY(), target.getZ(), 1.0);
            }
        }
    }

    /** Hedef titanın sol tarafında mı. */
    private boolean leftSide(Entity target) {
        double yaw = Math.toRadians(yBodyRot);
        return (target.getX() - getX()) * Math.cos(yaw) + (target.getZ() - getZ()) * Math.sin(yaw) > 0.0;
    }

    /** Hız DAoT'taki gibi: dolaşırken yavaş, kovalarken hızlı; emirle saldırırken ve anormal koşuda 2 kat. */
    private void applySpeed(@Nullable LivingEntity target) {
        TitanKind k = kind();
        boolean running = false;
        if (target != null && k.canAbnormalRun()) {
            if (abnormalRunTicks > 0) {
                abnormalRunTicks--;
                running = true;
            } else if (random.nextInt(300) == 0) {
                abnormalRunTicks = 100 + random.nextInt(100);
            }
        } else {
            abnormalRunTicks = 0;
        }
        setStateBit(2, running);
        double speed;
        if (target != null) {
            speed = k.chaseSpeed();
            if (orderTarget != null) speed *= 1.3;
            if (running) speed *= 2.0;
        } else if (owner != null && mode == FOLLOW && ownerFarAway()) {
            speed = k.chaseSpeed();
        } else if (mode == GUARD && guardPos != null && guardPos.distToCenterSqr(position()) > 36) {
            speed = k.chaseSpeed();
        } else {
            speed = k.wanderSpeed();
        }
        getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(speed);
    }

    /** Takip ederken sahibi 16 bloktan uzaktaysa koşarak yetişir. */
    private boolean ownerFarAway() {
        if (!(level() instanceof ServerLevel sl)) return false;
        ServerPlayer o = sl.getServer().getPlayerList().getPlayer(owner);
        return o != null && o.level() == level() && distanceToSqr(o) > 16 * 16;
    }

    /** Gece uykusu: saf titanlar güneş batınca uyur (anormaller ve emir altındakiler hariç). Vurulunca uyanır. */
    private void tickSleep(@Nullable LivingEntity target) {
        boolean night = level().dimensionType().hasSkyLight() && level().isNight();
        // Gece bütün titanlar uyur (sahipliler de); emir uyandırmaz, sadece vurulunca uyanırlar
        boolean sleepy = night && kind() != TitanKind.ABNORMAL && wakeTicks <= 0 && getHeld() < 0 && getHuman() == null
                && carryMode() == 0 && (isSleeping() || target == null);
        if (sleepy != isSleeping()) setStateBit(1, sleepy);
    }

    /** Uyuyan titan saldırıya uğrayınca uyanır. */
    void wakeUp() {
        wakeTicks = 600;
        if (isSleeping()) setStateBit(1, false);
    }

    /** Nöbet: belli alana giren yabancılara saldırır (sahibi, onun titanları, köylüler ve hayvanlar hariç). */
    @Nullable
    private LivingEntity tickGuard(@Nullable LivingEntity target) {
        if (guardPos == null) return target;
        double r = 12.0 + kind().height;
        Vec3 center = net.minecraft.world.phys.Vec3.atBottomCenterOf(guardPos);
        if (target != null && target.position().distanceToSqr(center) > r * r * 2.25 && orderTarget == null) {
            setTarget(null);
            target = null;
        }
        if (target == null && tickCount % 10 == 0) {
            LivingEntity found = null;
            double best = Double.MAX_VALUE;
            for (LivingEntity e : level().getEntitiesOfClass(LivingEntity.class, new net.minecraft.world.phys.AABB(guardPos).inflate(r),
                    e -> e.isAlive() && e != this && intruder(e))) {
                double d = e.position().distanceToSqr(center);
                if (d < r * r && d < best) {
                    best = d;
                    found = e;
                }
            }
            if (found != null) {
                setTarget(found);
                target = found;
            }
        }
        return target;
    }

    private boolean intruder(LivingEntity e) {
        if (e instanceof Player p) return !p.isCreative() && !p.isSpectator() && validPrey(p);
        // Kurucu'nun muhafızları sonradan gelen saf titanlara saldırmaz (onlar da Kurucu'nun)
        // Nöbetteki titanlar sonradan gelen saf titanlara kendiliğinden saldırmaz; sadece sahibine ya da onun titanlarına
        // saldıran bir saf titana karşılık verir. Kurucu'nun muhafızları hiçbir saf titana saldırmaz.
        if (e instanceof PureTitan t) {
            if (founder != null || Objects.equals(t.getOwner(), owner) || Objects.equals(t.getHuman(), owner)) return false;
            LivingEntity victim = t.getTarget();
            return victim != null && (Objects.equals(victim.getUUID(), owner)
                    || victim instanceof PureTitan mine && Objects.equals(mine.getOwner(), owner));
        }
        return e instanceof net.minecraft.world.entity.monster.Enemy && validPrey(e);
    }

    /**
     * Donan titanı dondurulduğu yöne kilitler. Minecraft'ın bakış ve yürüme kontrolleri bu tick'ten sonra çalıştığı için
     * onların eski hedefleri de silinir, yoksa titanı yavaşça döndürürler.
     */
    private void lockRotation() {
        if (Float.isNaN(lockYaw)) lockYaw = getYRot();
        getNavigation().stop();
        getMoveControl().setWantedPosition(getX(), getY(), getZ(), 0.0);
        setYRot(lockYaw);
        yRotO = lockYaw;
        yBodyRot = lockYaw;
        setYHeadRot(lockYaw);
        setXRot(0.0F);
        double yaw = Math.toRadians(lockYaw);
        getLookControl().setLookAt(getX() - Math.sin(yaw) * 8.0, getEyeY(), getZ() + Math.cos(yaw) * 8.0, 360.0F, 360.0F);
    }

    private void returnToGuard() {
        Vec3 c = Vec3.atBottomCenterOf(guardPos);
        if (c.distanceToSqr(position()) > 9.0) {
            if (tickCount % 10 == 0 || getNavigation().isDone()) {
                if (!getNavigation().moveTo(c.x, c.y, c.z, 1.0)) getMoveControl().setWantedPosition(c.x, c.y, c.z, 1.0);
            }
        } else {
            getNavigation().stop();
        }
    }

    /** Sahibini almaya gitme ve taşıma. true dönerse bu tick başka bir şey yapmaz. */
    private boolean tickCarry() {
        if (carryMode() != 0) {
            Entity e = level().getEntity(getCarried());
            if (releaseCarry || e == null || !e.isAlive() || e.getVehicle() != this) {
                stopCarry();
                return false;
            }
            lockYaw = Float.NaN;
            LivingEntity target = getTarget();
            boolean hunting = orderTarget != null || mode == FREE;
            if (getHeld() >= 0 && hunting) {
                // Emirle ya da serbestken yakaladığını yer (Dur'da olsa bile emir varsa)
                setAggressive(true);
                getNavigation().stop();
                Entity held = level().getEntity(getHeld());
                if (!(held instanceof LivingEntity victim) || !held.isAlive() || held.getVehicle() != this) setHeld(-1);
                else if (heldTicks > 0) heldTicks--;
                else if (tickCount % CHEW_INTERVAL == 0) chew(victim);
                return true;
            }
            if (hunting && target != null && target.isAlive() && validPrey(target)) {
                // Taşırken saldırı: sahibini bırakmadan hedefe gider, diğer eliyle yakalar ya da yumruklar
                setAggressive(true);
                prevTargetPos = lastTargetPos;
                lastTargetPos = target.position();
                applySpeed(target);
                chase(target);
                return true;
            }
            if (getHeld() >= 0) {
                Entity held = level().getEntity(getHeld());
                if (held instanceof LivingEntity victim && held.isAlive() && held.getVehicle() == this) {
                    // Saldırı emri yokken: Dur'daysa elinde tutar (yemez), kontrol sahibine döner
                    setAggressive(false);
                    setReach(-1, 0);
                    if (owner != null && mode == STAY && orderTarget == null) return true;
                    if (heldTicks > 0) heldTicks--;
                    else if (tickCount % CHEW_INTERVAL == 0) chew(victim);
                    return true;
                }
                setHeld(-1);
            }
            setTarget(null);
            setAggressive(false);
            setReach(carryMode() == 1 ? e.getId() : -1, carryMode() == 1 ? 4 : 0);
            getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(kind().chaseSpeed());
            return true;
        }
        if (carryFor == null) return false;
        ServerPlayer p = level() instanceof ServerLevel sl ? sl.getServer().getPlayerList().getPlayer(carryFor) : null;
        if (p == null || p.level() != level() || !p.isAlive() || --carryWaitTicks <= 0 || distanceToSqr(p) > 128 * 128) {
            carryFor = null;
            return false;
        }
        setTarget(null);
        getLookControl().setLookAt(p, 30.0F, 30.0F);
        getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(kind().chaseSpeed());
        double reach = getBbWidth() * 0.5 + kind().height * 0.3 + 2.0;
        double dx = p.getX() - getX(), dz = p.getZ() - getZ();
        if (dx * dx + dz * dz <= reach * reach) {
            // Eli yetişmeli: çok yukarıda (kule, çatı) ya da arada duvar varsa alamaz, altında bekler
            double dy = p.getY() - getY();
            if (dy <= -3.0 || dy >= kind().height || !canReach(p)) {
                getNavigation().stop();
                setReach(p.getId(), 1);
                if (carryWaitTicks % 60 == 0) {
                    p.displayClientMessage(Component.literal("§c✖ Titanının eli sana yetişmiyor. Biraz aşağı in ya da açık bir yere çık."), true);
                }
                return true;
            }
            setReach(p.getId(), 4);
            if (!startCarry(p, carryWant)) carryFor = null;
        } else if (tickCount % 10 == 0 || getNavigation().isDone()) {
            setReach(p.getId(), 1);
            if (!getNavigation().moveTo(p, 1.0)) getMoveControl().setWantedPosition(p.getX(), p.getY(), p.getZ(), 1.0);
        }
        return true;
    }

    // ---------- Taşıma: sahibi W/A/S/D ile yönetir ----------

    @Nullable
    @Override
    public LivingEntity getControllingPassenger() {
        if (carryMode() != 0) {
            // Saldırı emri sürerken yönetim titanda, bitince (elinde tutsak olsa bile) sahibine döner
            if (isAggressive()) return null;
            Entity e = level().getEntity(getCarried());
            if (e instanceof Player p && p.getVehicle() == this) return p;
            return null;
        }
        return super.getControllingPassenger();
    }

    @Override
    protected void tickRidden(Player player, Vec3 input) {
        super.tickRidden(player, input);
        setYRot(player.getYRot());
        yRotO = getYRot();
        setXRot(0.0F);
        yBodyRot = getYRot();
        yHeadRot = getYRot();
    }

    @Override
    protected Vec3 getRiddenInput(Player player, Vec3 input) {
        float forward = player.zza;
        if (forward < 0.0F) forward *= 0.5F;
        return new Vec3(player.xxa * 0.5F, 0.0, forward);
    }

    @Override
    protected float getRiddenSpeed(Player player) {
        boolean sprint = level().isClientSide() && CarryClient.sprinting();
        return (float) (kind().chaseSpeed() * (sprint ? 1.5 : 1.0));
    }

    /**
     * Minecraft mobları yürürken hızı kendisiyle çarpar (0.27 hız gerçekte çok yavaş olur). Titan kendi yürürken
     * yön vektörü bire tamamlanır: hız değerleri DAoT'taki gibi doğrudan çalışır ve sürerkenki hızla aynı olur.
     */
    @Override
    public void travel(Vec3 input) {
        if (!level().isClientSide() && !(getControllingPassenger() instanceof Player) && onGround()) {
            double len = Math.sqrt(input.x * input.x + input.z * input.z);
            if (len > 1.0E-4 && len < 1.0) input = new Vec3(input.x / len, input.y, input.z / len);
        }
        super.travel(input);
    }

    /** Sahibini taşırken bir kişiyi de elinde tutabilir. */
    @Override
    protected boolean canAddPassenger(Entity passenger) {
        int others = 0;
        for (Entity e : getPassengers()) if (!isCarrying(e) && !isHuman(e)) others++;
        return others == 0;
    }

    @Override
    protected void positionRider(Entity passenger, Entity.MoveFunction move) {
        if (isCarrying(passenger)) {
            TitanKind k = kind();
            double yaw = Math.toRadians(yBodyRot);
            double fx = -Math.sin(yaw), fz = Math.cos(yaw);
            double lx = Math.cos(yaw), lz = Math.sin(yaw);
            double forward, side, up;
            if (carryMode() == 1) {
                // Avuçta, göğüs hizasında önünde (sağ el)
                forward = getBbWidth() * 0.5 + 0.9;
                side = -k.height * 0.08;
                up = k.height * 0.5;
            } else {
                // Sağ omzunda
                forward = 0.0;
                side = -(getBbWidth() * 0.5 + k.height * 0.05);
                up = k.height * 0.8;
            }
            move.accept(passenger, getX() + fx * forward + lx * side, getY() + up, getZ() + fz * forward + lz * side);
            return;
        }
        super.positionRider(passenger, move);
    }

    @Override
    public void tick() {
        super.tick();
        // Kurucu emrindeki titan yeniden yüklendiyse emre geri bağlanır; Kurucu artık emretmiyorsa serbest kalır
        if (!level().isClientSide() && founder != null && (tickCount == 1 || tickCount % 100 == 0) && !KurucuEmir.reclaim(this, founder)) {
            releaseFounder();
        }
        if (level().isClientSide()) {
            // Kolların ağırlığı yumuşakça değişir (DAoT: kalkarken hızlı, inerken yavaş)
            armLO = armL;
            armRO = armR;
            int m = reachMode();
            float tl = m == 1 ? 0.55F : m == 2 ? 1.0F : m == 3 ? 0.25F : 0.0F;
            float tr = m == 1 ? 0.55F : m == 3 || m == 4 ? 1.0F : m == 2 ? 0.25F : 0.0F;
            armL += (tl - armL) * (tl > armL ? 0.35F : 0.08F);
            armR += (tr - armR) * (tr > armR ? 0.35F : 0.08F);
        }
    }

    private boolean inGrabRange(LivingEntity target, double extra) {
        TitanKind k = kind();
        double reach = getBbWidth() * 0.5 + k.height * 0.3 + 1.0 + extra;
        double dx = target.getX() - getX(), dz = target.getZ() - getZ();
        double dy = target.getY() - getY();
        return dx * dx + dz * dz <= reach * reach && dy > -3.0 && dy < k.height;
    }

    /** Menzilde, önünde, arada blok yok ve ODM ile hızla uçmuyorsa yakalanabilir. */
    private boolean grabbable(LivingEntity target, double extra) {
        if (!target.isAlive() || !inGrabRange(target, extra) || !canReach(target)) return false;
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
                if (!getNavigation().moveTo(o, 1.0)) getMoveControl().setWantedPosition(o.getX(), o.getY(), o.getZ(), 1.0);
            }
        } else {
            getNavigation().stop();
        }
    }

    private void grab(LivingEntity target) {
        if (target instanceof Player p && (p.isCreative() || p.isSpectator())) return;
        if (Dokunulmaz.blocks(target, this)) return;
        if (Cuffs.isCuffed(target)) Cuffs.uncuff(target, null);
        target.stopRiding();
        if (!target.startRiding(this, true)) return;
        setHeld(target.getId());
        // Kurucu'ya saldıran yakalandı: kovalama biter; Dur'daysa elinde bekletir, Serbest deyince yer
        if (target.getUUID().equals(punishTarget)) punishTarget = null;
        // Canavarlar beklemeden ezilir, insanlar ve köylüler 4 saniye elde tutulur
        heldTicks = target instanceof net.minecraft.world.entity.monster.Enemy && !(target instanceof Player) ? 5 : KbConfig.ticks(KbConfig.PT_HOLD);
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
        // Hangi titan olursa olsun 7 ısırıkta yer (güç sıralaması sadece titanlar arasında); canavarları tek seferde ezer
        float bite = victim.getMaxHealth() / Math.max(1, KbConfig.i(KbConfig.PT_BITES)) + 0.01F;
        boolean crush = victim instanceof net.minecraft.world.entity.monster.Enemy && !(victim instanceof Player);
        if (!crush && victim.getHealth() > bite) {
            victim.invulnerableTime = 0;
            victim.hurt(titanDamage(), bite);
            return;
        }
        // Son ısırık: yutar
        allowDismount = true;
        victim.stopRiding();
        allowDismount = false;
        setHeld(-1);
        grabCooldown = KbConfig.ticks(KbConfig.PT_GRAB_CD);
        setTarget(null);
        java.util.List<TitanPowers.Power> taken = Titans.powersOf(getServer(), victim.getUUID());
        int jawVariant = victim instanceof Player && taken.contains(TitanPowers.Power.CENE) ? JawTitan.variantOf(victim) : -1;
        victim.invulnerableTime = 0;
        victim.hurt(titanDamage(), 10000.0F);
        // Titan gücü taşıyan birini yedi: güç bu titana geçer (köylünün ölümüyle silinmeden önce ayrıldı).
        // Son anda kendi titanına dönüşüp kurtulan köylü dünyadan kalkar (DISCARDED) ama ölmez: güç onda kalır.
        boolean escaped = victim.getRemovalReason() == Entity.RemovalReason.DISCARDED;
        if (!taken.isEmpty() && !victim.isAlive() && !escaped) {
            if (jawVariant >= 0) JawTitan.setVariantTag(victim, 0);
            Titans.inherit(this, taken, victim.getType(), jawVariant);
        }
    }

    /**
     * Titanın ısırığı: zırh korumaz, ölüm mesajı "bir titan tarafından yendi". Hasar her zaman titanın kendisine
     * yazılır, sahibine yazılmaz (yoksa MCA köylünün ölümünü ya da yaralanmasını sahibine sayar).
     */
    private DamageSource titanDamage() {
        var types = level().registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.DAMAGE_TYPE);
        return new DamageSource(types.getHolderOrThrow(KesifBirligi.TITAN_DAMAGE), this, this);
    }

    /** Elinde tutması gerekmeyen (emirsiz kalmış) yolcuları yavaşça yere bırakır. */
    private void dropStrayPassengers() {
        for (Entity e : new java.util.ArrayList<>(getPassengers())) {
            if (isHuman(e) || isCarrying(e)) continue;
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

    /** Tek vuruşta ense koparma: Çene'nin atılması, dönüşüm patlaması, Ymir'in vuruşları. */
    public void napeKill(ShifterTitan shifter) {
        if (level().isClientSide() || !isAlive()) return;
        blood(getX(), getY() + getBbHeight() * 0.7, getZ(), 40);
        level().playSound(null, this.nape.getX(), this.nape.getY(), this.nape.getZ(), Titans.sound("titan.slash"), SoundSource.HOSTILE, 8.0F, 0.8F);
        lethal(damageSources().mobAttack(shifter));
    }

    /** Titan kullanıcısının vuruşu: enseye 4, gövdeye 2 puan; puan titanın dayanıklılığına ulaşınca ölür. */
    public void hitByShifter(ShifterTitan shifter, boolean nape) {
        if (level().isClientSide() || !isAlive()) return;
        blood(getX(), getY() + getBbHeight() * 0.7, getZ(), 40);
        if (nape) level().playSound(null, this.nape.getX(), this.nape.getY(), this.nape.getZ(), Titans.sound("titan.slash"), SoundSource.HOSTILE, 8.0F, 0.8F);
        titanHits += nape ? 4 : 2;
        if (titanHits >= kind().toughness()) {
            lethal(damageSources().mobAttack(shifter));
            return;
        }
        Vec3 push = position().subtract(shifter.position()).normalize().multiply(1.5, 0.0, 1.5);
        setDeltaMovement(getDeltaMovement().add(push.x, 0.4, push.z));
        hurtMarked = true;
        wakeUp();
        if (canHunt(shifter)) setTarget(shifter);
    }

    /** Çene'nin geri tekmesi (DAoT applyKickbackKnockback): savrulur, bir vuruş sayılır, gözleri kararır. */
    public void kickedByShifter(ShifterTitan shifter, Vec3 knock) {
        if (level().isClientSide() || !isAlive()) return;
        hitByShifter(shifter, false);
        if (!isAlive()) return;
        setDeltaMovement(knock);
        hurtMarked = true;
        eyeTicks = KbConfig.ticks(KbConfig.PT_BLIND);
        entityData.set(EYE_HURT, true);
        getNavigation().stop();
    }

    public boolean napeWithin(AABB box) {
        return box.intersects(nape.getBoundingBox());
    }

    public Vec3 napePos() {
        return nape.position();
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
        wakeUp();
        if (carryMode() != 0) stopCarry();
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
        grabCooldown = KbConfig.ticks(KbConfig.PT_GRAB_CD);
        if (id < 0) return;
        Entity held = level().getEntity(id);
        if (held == null || held.getVehicle() != this) return;
        setDown(held);
        if (held instanceof ServerPlayer sp) {
            sp.displayClientMessage(Component.literal("§a✔ Titan seni yavaşça yere bıraktı."), true);
        }
    }

    public boolean isOrdered() {
        return orderTarget != null;
    }

    @Nullable
    public UUID getOrderTarget() {
        return orderTarget;
    }

    /** Sahibinin saldırı emri: bu titanın hedefi (null: emir yok). */
    public void setOrderTarget(@Nullable UUID id) {
        orderTarget = id;
    }

    /** Eski kullanım: emir kaldırılır. */
    public void setOrdered(boolean ordered) {
        if (!ordered) orderTarget = null;
    }

    /** İptal edilen hedefe bir süre kendiliğinden saldırmaz. */
    public void ignore(UUID id, int ticks) {
        ignored.put(id, level().getGameTime() + ticks);
    }

    // ---- Dişi Titan'ın çağrı kükremesi ----

    /** Kükremenin geldiği yer: titan oraya koşar, varınca oradakilere (Dişi Titan dahil) saldırır. */
    @Nullable private Vec3 roarCall;
    private int roarCallTicks;

    /**
     * Dişi Titan kükredi: sahipsizler ve sahibinin Serbest bıraktıkları gelir. Emir altındakiler (Kurucu emri, Dur, Takip,
     * Nöbet, saldırı emri), içinde oyuncu olan ve sahibini taşıyan gelmez.
     */
    public boolean answerRoar(LivingEntity caller) {
        if (!isAlive() || founder != null || orderTarget != null || punishTarget != null || getHuman() != null) return false;
        if (owner != null && mode != FREE) return false;
        if (carryMode() != 0 || carryFor != null || Titans.isCondemned(this)) return false;
        wakeUp();
        if (getHeld() >= 0) releaseHeld(); // DAoT: yemeyi bırakıp gelir
        roarCall = caller.position();
        roarCallTicks = 900;
        setTarget(null);
        return true;
    }

    /** Kükremeye koşuyor: hedefi yoksa kükreme yerine gider; yaklaşınca normal avına döner. */
    private boolean tickRoarCall(@Nullable LivingEntity target) {
        if (roarCall == null) return false;
        if (--roarCallTicks <= 0) {
            roarCall = null;
            return false;
        }
        if (target != null) return false;
        double dx = roarCall.x - getX(), dz = roarCall.z - getZ();
        if (dx * dx + dz * dz < 20.0 * 20.0) {
            // Vardı: etraftakilerden en yakınına saldırır (Dişi Titan da olabilir)
            roarCall = null;
            LivingEntity near = null;
            double best = Double.MAX_VALUE;
            for (LivingEntity e : level().getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(40.0, 20.0, 40.0), this::canHunt)) {
                double d = distanceToSqr(e);
                if (d < best) {
                    best = d;
                    near = e;
                }
            }
            if (near != null) setTarget(near);
            return true;
        }
        lockYaw = Float.NaN;
        if (tickCount % 10 == 0 || getNavigation().isDone()) {
            if (!getNavigation().moveTo(roarCall.x, roarCall.y, roarCall.z, 1.3)) {
                getMoveControl().setWantedPosition(roarCall.x, roarCall.y, roarCall.z, 1.3);
            }
        }
        return true;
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

    /** Titanlara hiçbir efekt işlemez (kraliyet çığlığı, iksirler vb.). */
    @Override
    public boolean canBeAffected(net.minecraft.world.effect.MobEffectInstance effect) {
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
            Titans.originDied(this); // içindeki köylü de ölür (MCA'da ölü, mezar taşı)
            ejectPassengers();
            setHeld(-1);
        }
    }

    @Override
    protected void tickDeath() {
        ++deathTime;
        // Buharlaşma: titan buhar çıkararak yavaş yavaş erir
        if (level() instanceof ServerLevel sl && deathTime % 3 == 0) {
            float t = Math.min(1.0F, deathTime / (float) STEAM_TICKS);
            sl.sendParticles(ParticleTypes.CLOUD, getX(), getY() + getBbHeight() * (0.6F - 0.4F * t), getZ(),
                    6 + (int) (14 * t), getBbWidth() * 0.6, getBbHeight() * 0.3 * (1.0F - t * 0.6F), getBbWidth() * 0.6, 0.04);
            sl.sendParticles(ParticleTypes.WHITE_ASH, getX(), getY() + getBbHeight() * 0.5, getZ(),
                    10, getBbWidth(), getBbHeight() * 0.4, getBbWidth(), 0.02);
            if (deathTime % 30 == 0) {
                sl.playSound(null, getX(), getY(), getZ(), net.minecraft.sounds.SoundEvents.FIRE_EXTINGUISH, SoundSource.HOSTILE, 2.0F, 0.6F);
            }
        }
        if (deathTime >= STEAM_TICKS && !level().isClientSide() && !isRemoved()) {
            level().broadcastEntityEvent(this, (byte) 60);
            remove(Entity.RemovalReason.KILLED);
        }
    }

    // ---------- Animasyon ----------

    /** Ölünce buharlaşarak kaybolma süresi (tick). */
    public static final int STEAM_TICKS = 120;

    private static RawAnimation loop(String name) {
        return LOOPS.computeIfAbsent(name, n -> RawAnimation.begin().thenLoop(n));
    }

    private PlayState animate(AnimationState<PureTitan> state) {
        TitanKind k = kind();
        if (isDeadOrDying()) {
            if (k.death == null) return PlayState.STOP;
            return state.setAndContinue(RawAnimation.begin().thenPlayAndHold(k.death));
        }
        state.getController().setAnimationSpeed(1.0);
        if (getHeld() >= 0) return state.setAndContinue(loop(k.eat));
        if (isEyeHurt()) return state.setAndContinue(loop(k.hasEyeHurt() ? "eyehurt" : k.idle));
        if (isSleeping()) {
            if (k.sleepAnim() != null) return state.setAndContinue(loop(k.sleepAnim()));
            state.getController().setAnimationSpeed(0.35);
            return state.setAndContinue(loop(k.idle));
        }
        if (state.isMoving()) {
            if (isAbnormalRunning()) return state.setAndContinue(loop("run_abnormal"));
            return state.setAndContinue(loop(isAggressive() || carryMode() != 0 && CarryClient.sprinting() ? k.run : k.walk));
        }
        if (carryMode() == 1 && k.holdAnim() != null) return state.setAndContinue(loop(k.holdAnim()));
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
