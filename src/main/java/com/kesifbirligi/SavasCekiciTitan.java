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
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.ForgeMod;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.core.animation.AnimationController;
import software.bernie.geckolib.core.animation.AnimationState;
import software.bernie.geckolib.core.animation.RawAnimation;
import software.bernie.geckolib.core.object.PlayState;

import javax.annotation.Nullable;
import java.util.UUID;

/**
 * Savaş Çekici Titanı (DAoT WarhammerTitanEntity). Can 400, 13 boyunda (eğilince 7). Titan kullanıcısı dönüştüğü yerde
 * kristalin içinde kalır, titanı uzaktan yönetir; titan kristalden en fazla 150 blok uzaklaşabilir. Ense, kristalden
 * titanın ayağına giden ipin ortasıdır. Çıkış tuşu titan kullanıcısını kristalin yanına çıkarır.
 * Sol tık: çekiçle iki vuruş, çekiçsiz sol-sağ yumruk (sağ tık basılıyken direk). Çekiç varken sağ tık basılı tutulup
 * bırakılınca güçlü çekiç darbesi. Yetenekler: 1 çekiçle yere vurma, 2 yere basma, 3 çekiç döndürme, 4 delici dikenler,
 * 5 diken tarlası, 8 dev diken, 9 çekiç çağırma/bırakma (6 ve 7 DAoT'ta da boş).
 */
public class SavasCekiciTitan extends ShifterTitan {
    private static final RawAnimation SPIN_UPPER = RawAnimation.begin().thenLoop("spin_upper");
    private static final RawAnimation IDLE = RawAnimation.begin().thenLoop("idle");
    private static final RawAnimation IDLE_UPPER = RawAnimation.begin().thenLoop("idle_upper");
    private static final RawAnimation IDLE_NOHAMMER = RawAnimation.begin().thenLoop("idlenohammer");
    private static final RawAnimation IDLE_NOHAMMER_UPPER = RawAnimation.begin().thenLoop("idlenohammer_upper");
    private static final RawAnimation SUMMON_HAMMER = RawAnimation.begin().thenPlayAndHold("summonhammer");
    private static final RawAnimation UNSUMMON_HAMMER = RawAnimation.begin().thenPlayAndHold("unsummonhammer");
    private static final RawAnimation WALK = RawAnimation.begin().thenLoop("walk");
    private static final RawAnimation WALK_UPPER = RawAnimation.begin().thenLoop("walk_upper");
    private static final RawAnimation WALK_NOHAMMER = RawAnimation.begin().thenLoop("walknohammer");
    private static final RawAnimation WALK_NOHAMMER_UPPER = RawAnimation.begin().thenLoop("walknohammer_upper");
    private static final RawAnimation RUN = RawAnimation.begin().thenLoop("run");
    private static final RawAnimation RUN_UPPER = RawAnimation.begin().thenLoop("run_upper");
    private static final RawAnimation RUN_HAMMER = RawAnimation.begin().thenLoop("runhammer");
    private static final RawAnimation RUN_HAMMER_UPPER = RawAnimation.begin().thenLoop("runhammer_upper");
    private static final RawAnimation GROUND_SLAM = RawAnimation.begin().thenPlayAndHold("ground_slam");
    private static final RawAnimation CHARGE_KRON = RawAnimation.begin().thenPlayAndHold("chargekron");
    private static final RawAnimation CHARGE_KRON3 = RawAnimation.begin().thenPlayAndHold("chargekron3");
    private static final RawAnimation SHIFT = RawAnimation.begin().thenPlayAndHold("shift");
    private static final RawAnimation CROUCH_HAMMER = RawAnimation.begin().thenLoop("crouch_hammer");
    private static final RawAnimation CROUCH_HAMMER_UPPER = RawAnimation.begin().thenLoop("crouch_hammer_upper");
    private static final RawAnimation CROUCH = RawAnimation.begin().thenLoop("crouch");
    private static final RawAnimation CROUCH_UPPER = RawAnimation.begin().thenLoop("crouch_upper");
    private static final RawAnimation PUNCH_RIGHT = RawAnimation.begin().thenPlayAndHold("punch_right");
    private static final RawAnimation PUNCH_LEFT = RawAnimation.begin().thenPlayAndHold("punch_left");
    private static final RawAnimation ATTACK1 = RawAnimation.begin().thenPlayAndHold("attack1");
    private static final RawAnimation ATTACK2 = RawAnimation.begin().thenPlayAndHold("attack2");
    private static final RawAnimation DISMOUNT = RawAnimation.begin().thenLoop("dismount");
    private static final RawAnimation STOMP = RawAnimation.begin().thenPlayAndHold("stomp");
    private static final RawAnimation FALLING_ANIM = RawAnimation.begin().thenLoop("falling");
    private static final RawAnimation LAND = RawAnimation.begin().thenPlayAndHold("land");
    private static final RawAnimation JUMP = RawAnimation.begin().thenPlayAndHold("jump");
    private static final RawAnimation JAB_R = RawAnimation.begin().thenPlayAndHold("jab_r");
    private static final RawAnimation JAB_L = RawAnimation.begin().thenPlayAndHold("jab_l");
    private static final RawAnimation ARMED_IDLE = RawAnimation.begin().thenLoop("armedidle");
    private static final RawAnimation CROUCH_ARMED = RawAnimation.begin().thenLoop("croucharmed");
    private static final RawAnimation KNOCKED_ANIM = RawAnimation.begin().thenPlayAndHold("knocked");

    private static final EntityDataAccessor<Boolean> HAS_HAMMER = SynchedEntityData.defineId(SavasCekiciTitan.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> ARMED = SynchedEntityData.defineId(SavasCekiciTitan.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> WAS_MOVING = SynchedEntityData.defineId(SavasCekiciTitan.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Integer> CRYSTAL_ID = SynchedEntityData.defineId(SavasCekiciTitan.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> VARIANT = SynchedEntityData.defineId(SavasCekiciTitan.class, EntityDataSerializers.INT);

    /**
     * Spring DAoT Savaş Çekici varyantları: 0 normal, 1 II (rastgele, komut, panel), 2 III (sadece Kurucu gücü olan biri
     * Savaş Çekici bedenine dönüşünce). Normal ve II oyuncu etiketiyle tutulur.
     */
    public static final String[] VARIANT_IDS = {"normal", "ii"};
    /** Panelde ve mesajlarda görünen adlar. */
    public static final String[] VARIANT_NAMES = {"Normal", "Antik"};
    private static final String[] VARIANT_MODELS = {"warhammertitan", "warhammer2titan", "warhammer3titan"};
    public static final String VARIANT_TAG = "warhammer_variant_2";

    public int variant() {
        return Mth.clamp(entityData.get(VARIANT), 0, VARIANT_MODELS.length - 1);
    }

    public void setVariant(int variant) {
        entityData.set(VARIANT, Mth.clamp(variant, 0, VARIANT_MODELS.length - 1));
    }

    /** Oyuncunun etiketindeki varyant: 0 normal, 1 II. */
    public static int variantOf(Entity e) {
        return e.getTags().contains(VARIANT_TAG) ? 1 : 0;
    }

    public static void setVariantTag(Entity e, int variant) {
        if (variant == 1) e.addTag(VARIANT_TAG);
        else e.removeTag(VARIANT_TAG);
    }

    /** Savaş Çekici gücü geçince normal ya da II rastgele. */
    public static String assignRandomVariant(Entity e) {
        int v = e.level().random.nextInt(2);
        setVariantTag(e, v);
        return VARIANT_NAMES[v];
    }

    /** Uyanmış Kurucu gücü olan. */
    public static boolean awakenedFounder(ServerPlayer p) {
        return Titans.powersOf(p.server, p.getUUID()).contains(TitanPowers.Power.KURUCU) && KurucuEmir.isRoyal(p);
    }

    /** Dönüşürken kullanılacak model: uyanmış Kurucu hep III, diğerleri etiketindeki. */
    public static int bodyVariant(ServerPlayer p) {
        if (awakenedFounder(p)) return 2;
        return variantOf(p);
    }

    /** Panelden Kurucu sahibine seçilen ense/koza (seçilmemişse uyanmışlığa göre). */
    public static final String NAPE_TAG = "kb_wh_ense", COCOON_TAG = "kb_wh_koza";

    /** Savaş Çekici bedeninde ense bedende mi (koza yok)? */
    /** Savaş Çekici bedeninde ense bedende mi: uyanmış Kurucu'da her zaman, diğerlerinde panelden seçilirse (varsayılan koza). */
    public static boolean napeInBody(ServerPlayer p) {
        if (awakenedFounder(p)) return true;
        return p.getTags().contains(NAPE_TAG);
    }

    /** Panel için: 0 koza (varsayılan), 1 ense (uyanmış Kurucu, kilitli), 3 ense (seçili). */
    public static int napeState(Entity e) {
        if (e instanceof ServerPlayer sp && awakenedFounder(sp)) return 1;
        return e.getTags().contains(NAPE_TAG) ? 3 : 0;
    }
    private static final EntityDataAccessor<Integer> THORNS_CD = SynchedEntityData.defineId(SavasCekiciTitan.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> FIELD_CD = SynchedEntityData.defineId(SavasCekiciTitan.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> IMPALE_CD = SynchedEntityData.defineId(SavasCekiciTitan.class, EntityDataSerializers.INT);

    public static final int HAMMER_ATTACK_NUM = 1, HAMMER_SLAM_NUM = 3, SPIN_NUM = 4, CHARGED_SLAM_NUM = 5, PUNCH_L_NUM = 6,
            PUNCH_R_NUM = 7, THORNS_NUM = 8, FIELD_NUM = 9, IMPALE_NUM = 10, SUMMON_NUM = 11, STOMP_NUM = 12, UNSUMMON_NUM = 13,
            JAB_L_NUM = 14, JAB_R_NUM = 15, HAMMER_ATTACK2_NUM = 16;
    /** DAoT enforceCrystalTether: titan kristalden en fazla 150 blok uzaklaşabilir. */
    public static final double TETHER = 150.0;
    private static final EntityDimensions STANDING = EntityDimensions.scalable(3.0F, 13.0F);
    private static final EntityDimensions CROUCHING_DIMS = EntityDimensions.scalable(3.0F, 7.0F);

    private boolean nextJabRight, nextHammer2, spinActive;
    private int punchCycle, spinTimer, summonTicks;
    private double speed = 0.3;
    private int dimsKey = -1;
    @Nullable
    private Vec3 crystalPos;
    @Nullable
    private UUID crystalUuid;
    @Nullable
    private ChunkPos forcedChunk;
    @Nullable
    private Vec3 hammerPos;
    private long hammerSyncTime = -100L;
    // İstemci
    private boolean lastCrouch;
    private int crouchTransition;
    private boolean wasPlayingSpin;
    /** İstemci: sağ ayağın dünyadaki yeri (ip buraya bağlanır, DAoT TitanBoneCache "rightfeet"). */
    @Nullable
    public Vec3 clientRightFoot;

    public SavasCekiciTitan(EntityType<? extends Monster> type, Level level) {
        super(type, level);
        setMaxUpStep(4.0F);
    }

    /** DAoT WarhammerTitanEntity.createAttributes: can 400, yerçekimi 0,5. */
    public static AttributeSupplier.Builder createWarhammerAttributes() {
        return Monster.createMonsterAttributes().add(Attributes.MAX_HEALTH, 400.0).add(Attributes.MOVEMENT_SPEED, 1.02)
                .add(Attributes.ATTACK_DAMAGE, 15.0).add(Attributes.FOLLOW_RANGE, 48.0).add(Attributes.KNOCKBACK_RESISTANCE, 1.0)
                .add(ForgeMod.ENTITY_GRAVITY.get(), 0.5);
    }

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        entityData.define(HAS_HAMMER, false);
        entityData.define(ARMED, false);
        entityData.define(WAS_MOVING, false);
        entityData.define(CRYSTAL_ID, -1);
        entityData.define(VARIANT, 0);
        entityData.define(THORNS_CD, 0);
        entityData.define(FIELD_CD, 0);
        entityData.define(IMPALE_CD, 0);
    }

    // ---------- Tür ayarları ----------

    @Override
    public String titanName() {
        return "Savaş Çekici Titanı";
    }

    @Override
    public String modelName() {
        return VARIANT_MODELS[variant()];
    }

    @Override
    public void addAdditionalSaveData(net.minecraft.nbt.CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("WarhammerVariant", variant());
    }

    @Override
    public void readAdditionalSaveData(net.minecraft.nbt.CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        setVariant(tag.getInt("WarhammerVariant"));
    }

    @Override
    public float visualHeight() {
        return 13.0F;
    }

    @Override
    public float cameraHeight() {
        return getBbHeight();
    }

    @Override
    protected double configHealth() {
        return KbConfig.d(KbConfig.HP_SAVAS);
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
        return 1.02;
    }

    @Override
    protected double speedLerp() {
        return 0.12;
    }

    @Override
    protected int comboCount() {
        return 2;
    }

    @Override
    protected int attackTicks(int attack) {
        return switch (attack) {
            case HAMMER_ATTACK_NUM, HAMMER_ATTACK2_NUM, JAB_L_NUM, JAB_R_NUM -> 20;
            case PUNCH_L_NUM, PUNCH_R_NUM -> 16;
            case HAMMER_SLAM_NUM -> 35;
            case STOMP_NUM, THORNS_NUM, FIELD_NUM, IMPALE_NUM -> 25;
            case CHARGED_SLAM_NUM -> 56;
            case SUMMON_NUM -> 100;
            case UNSUMMON_NUM -> 60;
            case SPIN_NUM -> Integer.MAX_VALUE;
            default -> 20;
        };
    }

    @Override
    protected int attackEffectTick(int attack) {
        return switch (attack) {
            case PUNCH_L_NUM, PUNCH_R_NUM -> 8;
            case HAMMER_ATTACK_NUM -> 12;
            case HAMMER_SLAM_NUM -> 14;
            case CHARGED_SLAM_NUM -> 26;
            case STOMP_NUM, THORNS_NUM, FIELD_NUM, IMPALE_NUM -> 7;
            case SPIN_NUM, SUMMON_NUM, UNSUMMON_NUM -> Integer.MAX_VALUE;
            default -> 10;
        };
    }

    /** DAoT: çekiç varken yakın dövüş 1,5 kat; çekiçle ilk vuruş 1,5, güçlü darbe 2,5 kat. */
    @Override
    protected float damageMultiplier() {
        float m = hasHammer() ? 1.5F : 1.0F;
        int num = attackNumber();
        if (num == HAMMER_ATTACK_NUM) m *= 1.5F;
        if (num == CHARGED_SLAM_NUM) m *= 2.5F;
        return m;
    }

    @Override
    protected double reachScale() {
        return 1.0;
    }

    @Override
    protected boolean canCrouch() {
        return true;
    }

    /** DAoT getRidePosition: binici 10 blok yükseklikte. */
    @Override
    protected double riderHeight(boolean dismounting) {
        if (dismounting) return 10.0 - 3.5;
        return isTitanCrouching() ? 10.0 - (STANDING.height - CROUCHING_DIMS.height) : 10.0;
    }

    @Override
    protected double riderForward(boolean dismounting) {
        return dismounting ? 2.5 : 1.0;
    }

    @Override
    protected Vec3 napeModel() {
        return new Vec3(0.0, 10.5, 1.5);
    }

    @Override
    protected Vec3 eyeModel() {
        return new Vec3(0.0, 225.74155 / 16.0, -16.72012 / 16.0);
    }

    @Override
    public String grabBoneName() {
        return "hammer_hitbox";
    }

    @Override
    protected int stompInterval(boolean running) {
        return running ? 10 : 15;
    }

    @Override
    protected boolean fullBodyAttack(int num) {
        return num == HAMMER_SLAM_NUM || num == CHARGED_SLAM_NUM || num == THORNS_NUM || num == FIELD_NUM || num == IMPALE_NUM
                || num == STOMP_NUM;
    }

    @Override
    protected boolean heavyHit(int num) {
        return num == HAMMER_SLAM_NUM || num == CHARGED_SLAM_NUM;
    }

    @Override
    protected float attackStamina(int num) {
        return num == HAMMER_SLAM_NUM || num == CHARGED_SLAM_NUM || num == STOMP_NUM || num == IMPALE_NUM ? KbConfig.f(KbConfig.ST_ABILITY) : KbConfig.f(KbConfig.ST_HIT);
    }

    @Override
    public String markType() {
        return "warhammer";
    }

    @Override
    public EntityDimensions getDimensions(Pose pose) {
        if (entityData == null) return STANDING;
        return isTitanCrouching() ? CROUCHING_DIMS : STANDING;
    }

    // ---------- Durumlar ----------

    public boolean hasHammer() {
        return entityData.get(HAS_HAMMER);
    }

    @Override
    public boolean isArmed() {
        return entityData.get(ARMED);
    }

    public int thornsCooldown() {
        return entityData.get(THORNS_CD);
    }

    public int fieldCooldown() {
        return entityData.get(FIELD_CD);
    }

    public int impaleCooldown() {
        return entityData.get(IMPALE_CD);
    }

    public int crystalId() {
        return entityData.get(CRYSTAL_ID);
    }

    public boolean isSpinning() {
        return isTitanAttacking() && attackNumber() == SPIN_NUM;
    }

    /** DAoT: büyük saldırılarda yürüyemez. */
    @Override
    protected boolean riddenInputBlocked() {
        return isTitanAttacking() && fullBodyAttack(attackNumber());
    }

    @Override
    protected boolean crouchBlocked() {
        return isTitanAttacking() && attackNumber() != SPIN_NUM;
    }

    // ---------- Kristal (DAoT CrystalShellWarhammerEntity) ----------

    /** Titan kullanıcısını dönüştüğü yerde kristale gömer; o bölge yüklü tutulur. */
    public void spawnCrystal(ServerLevel sl, Vec3 pos, UUID shifter) {
        removeCrystal();
        // Havada dönüşülse de koza altındaki ilk sağlam bloğun üstüne iner
        BlockPos.MutableBlockPos cursor = BlockPos.containing(pos).mutable();
        while (cursor.getY() > sl.getMinBuildHeight() && !sl.getBlockState(cursor.below()).isSolid()) cursor.move(0, -1, 0);
        if (cursor.getY() > sl.getMinBuildHeight()) pos = new Vec3(pos.x, cursor.getY(), pos.z);
        KristalKabuk crystal = KesifBirligi.CRYSTAL_SHELL.get().create(sl);
        if (crystal == null) return;
        crystal.moveTo(pos.x, pos.y, pos.z, getYRot(), 0.0F);
        crystal.setShifter(shifter);
        crystal.setParentId(getId());
        sl.addFreshEntity(crystal);
        crystalPos = pos;
        crystalUuid = crystal.getUUID();
        entityData.set(CRYSTAL_ID, crystal.getId());
        ChunkPos chunk = new ChunkPos(BlockPos.containing(pos));
        sl.setChunkForced(chunk.x, chunk.z, true);
        forcedChunk = chunk;
    }

    private void removeCrystal() {
        if (!(level() instanceof ServerLevel sl)) return;
        if (forcedChunk != null) {
            sl.setChunkForced(forcedChunk.x, forcedChunk.z, false);
            forcedChunk = null;
        }
        if (crystalUuid != null && sl.getEntity(crystalUuid) instanceof KristalKabuk crystal) crystal.discard();
        crystalUuid = null;
        entityData.set(CRYSTAL_ID, -1);
    }

    /** Kristalin yeri (sunucuda kayıtlı, istemcide varlıktan). Kristal kalktıktan sonra da son yer saklanır. */
    @Nullable
    public Vec3 crystalPos() {
        if (level().isClientSide()) {
            int id = crystalId();
            Entity e = id == -1 ? null : level().getEntity(id);
            return e != null ? e.position() : null;
        }
        return crystalPos;
    }

    @Nullable
    private Vec3 liveCrystalPos() {
        return crystalId() == -1 ? null : crystalPos();
    }

    /** DAoT: ense, kristalden titanın sağ ayağına giden ipin ortası. */
    @Override
    protected Vec3 fallbackNapePos() {
        Vec3 c = liveCrystalPos();
        if (c == null) return world(foundingBody() ? (isCrouching() ? FOUNDING_NAPE_CROUCH : FOUNDING_NAPE) : napeModel());
        return c.add(position()).scale(0.5);
    }

    /** Kurucu'nun Savaş Çekici bedeni (koza yok): ense başın arkasında. */
    private static final Vec3 FOUNDING_NAPE = new Vec3(0.0, 12.5, 1.1), FOUNDING_NAPE_CROUCH = new Vec3(0.0, 6.6, 1.6);

    /** Kozadaki titan kullanıcısına kamera kaymadan geçer; Kurucu'nun bedeninde normal titanlar gibi enseden çıkar. */
    @Override
    public boolean instantEject() {
        return !foundingBody();
    }

    /** İpin ortası her yönden kesilebilir; Kurucu'nun bedeninde ense diğer titanlar gibi önden kesilemez. */
    @Override
    protected boolean napeFrontGuard() {
        return foundingBody();
    }

    @Override
    public double partSyncRange() {
        return foundingBody() ? super.partSyncRange() : TETHER + 10.0;
    }

    /** Çıkış duruşunda titan kullanıcısı kristalin içinde durur (DAoT crystal peeking). */
    @Override
    protected Vec3 dismountRiderPos(Entity rider) {
        if (!isShifter(rider)) return null;
        Vec3 c = liveCrystalPos();
        return c == null ? null : new Vec3(c.x, c.y - 0.5, c.z);
    }

    @Override
    protected Vec3 defeatedRiderPos() {
        Vec3 c = liveCrystalPos();
        return c == null ? super.defeatedRiderPos() : new Vec3(c.x, c.y - 0.5, c.z);
    }

    @Override
    public Vec3 getDismountLocationForPassenger(LivingEntity passenger) {
        if (isShifter(passenger) && crystalPos != null) return new Vec3(crystalPos.x, crystalPos.y + 0.5, crystalPos.z);
        return super.getDismountLocationForPassenger(passenger);
    }

    @Override
    protected void onDismountToggle(boolean out) {
        if (out) cancelSpin();
        if (!(level() instanceof ServerLevel sl)) return;
        // DAoT startDismounting: ayak sesi ve yerden toz
        sl.playSound(null, getX(), getY(), getZ(), Titans.sound("titan.stomp"), SoundSource.HOSTILE, 4.0F, 0.8F);
        BlockState ground = sl.getBlockState(blockPosition().below());
        if (!ground.isAir()) sl.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, ground), getX(), getY(), getZ(), 30, 1.5, 0.3, 1.5, 0.1);
    }

    @Override
    protected void onFullDismount() {
        removeCrystal();
    }

    @Override
    public void remove(RemovalReason reason) {
        if (!level().isClientSide()) removeCrystal();
        super.remove(reason);
    }

    /** DAoT enforceCrystalTether: kristalden 150 bloktan fazla uzaklaşınca geri çekilir. */
    @Override
    public void travel(Vec3 travel) {
        super.travel(travel);
        Vec3 c = liveCrystalPos();
        if (c == null) return;
        double dx = getX() - c.x, dz = getZ() - c.z, distSq = dx * dx + dz * dz;
        if (distSq <= TETHER * TETHER) return;
        double scale = TETHER / Math.sqrt(distSq);
        setPos(c.x + dx * scale, getY(), c.z + dz * scale);
        Vec3 v = getDeltaMovement();
        double dot = v.x * dx + v.z * dz;
        if (dot > 0.0) setDeltaMovement(v.x - dot / distSq * dx, v.y, v.z - dot / distSq * dz);
    }

    // ---------- Çekiç kemiği (DAoT HammerBoneSyncPayload) ----------

    public void syncHammer(Vec3 pos) {
        if (pos.distanceToSqr(position()) > (visualHeight() + 12.0) * (visualHeight() + 12.0)) return;
        hammerPos = pos;
        hammerSyncTime = level().getGameTime();
    }

    private boolean hasHammerSync() {
        return hammerPos != null && level().getGameTime() - hammerSyncTime < 10L;
    }

    // ---------- Sağ tık (DAoT setArmed: çekiçle güçlü darbe) ----------

    @Override
    protected void useInput(boolean down) {
        if (isDefeated()) down = false;
        boolean was = isArmed();
        entityData.set(ARMED, down);
        if (was && !down && hasHammer() && !attackOnCooldown() && !isTransforming() && !isDismounting() && !isKnocked()) {
            entityData.set(WAS_MOVING, isMoving());
            beginAttack(CHARGED_SLAM_NUM, attackTicks(CHARGED_SLAM_NUM));
        }
    }

    // ---------- Sol tık (DAoT triggerAttack) ----------

    @Override
    public void triggerAttack() {
        if (knockedInput()) return;
        if (isDefeated() || isIncapacitated() || isImpaled()) return;
        // Kristal pençede biri varken: Shift + sol tık yer, sol tık bir şey yapmaz
        if (isGrabbing()) {
            if (crouchHeld()) eatHeld();
            return;
        }
        if (spinActive) {
            cancelSpin();
            return;
        }
        if (attackOnCooldown() || isTransforming() || isDismounting() || !onGround()) return;
        entityData.set(WAS_MOVING, isMoving());
        int num;
        if (isArmed() && !hasHammer()) {
            num = nextJabRight ? JAB_R_NUM : JAB_L_NUM;
            nextJabRight = !nextJabRight;
        } else if (hasHammer()) {
            num = nextHammer2 ? HAMMER_ATTACK2_NUM : HAMMER_ATTACK_NUM;
            nextHammer2 = !nextHammer2;
        } else {
            num = punchCycle == 0 ? PUNCH_L_NUM : PUNCH_R_NUM;
            punchCycle = (punchCycle + 1) % 2;
        }
        beginAttack(num, attackTicks(num));
    }

    private void cancelSpin() {
        if (!spinActive) return;
        spinActive = false;
        spinTimer = 0;
        stopAttack();
    }

    // ---------- Yetenekler (DAoT triggerAbility) ----------

    @Override
    public void ability(ServerPlayer player, int slot, int target) {
        if (level().isClientSide() || knockedInput() || isDefeated() || isIncapacitated() || isImpaled()) return;
        if (isTransforming() || isDismounting() || !onGround()) return;
        if (slot == 7) {
            crystalClaw();
            return;
        }
        if (slot == 3 && spinActive) {
            cancelSpin();
            return;
        }
        if (spinActive) cancelSpin();
        if (attackOnCooldown()) return;
        entityData.set(WAS_MOVING, isMoving());
        switch (slot) {
            case 1 -> {
                if (hasHammer()) beginAttack(HAMMER_SLAM_NUM, attackTicks(HAMMER_SLAM_NUM));
            }
            case 2 -> beginAttack(STOMP_NUM, attackTicks(STOMP_NUM));
            case 3 -> {
                if (!hasHammer()) return;
                spinActive = true;
                spinTimer = 0;
                beginAttack(SPIN_NUM, Integer.MAX_VALUE);
            }
            case 4 -> {
                if (thornsCooldown() > 0) return;
                beginAttack(THORNS_NUM, attackTicks(THORNS_NUM));
                if (!CrossAbilities.noCooldown(player)) entityData.set(THORNS_CD, cdThorns());
            }
            case 5 -> {
                if (fieldCooldown() > 0) return;
                beginAttack(FIELD_NUM, attackTicks(FIELD_NUM));
                if (!CrossAbilities.noCooldown(player)) entityData.set(FIELD_CD, cdField());
            }
            case 8 -> {
                if (impaleCooldown() > 0) return;
                beginAttack(IMPALE_NUM, attackTicks(IMPALE_NUM));
                if (!CrossAbilities.noCooldown(player)) entityData.set(IMPALE_CD, cdImpale());
            }
            case 9 -> {
                summonTicks = 0;
                beginAttack(hasHammer() ? UNSUMMON_NUM : SUMMON_NUM, attackTicks(hasHammer() ? UNSUMMON_NUM : SUMMON_NUM));
            }
            default -> {
            }
        }
    }

    // ---------- Vuruş anı ----------

    @Override
    protected void attackImpact(int num) {
        switch (num) {
            case THORNS_NUM -> {
                performPiercingThorns();
                return;
            }
            case FIELD_NUM -> {
                performSpikeField();
                return;
            }
            case IMPALE_NUM -> {
                performImpale();
                drainStamina(attackStamina(num));
                return;
            }
            default -> {
            }
        }
        super.attackImpact(num);
        if (num == STOMP_NUM || num == CHARGED_SLAM_NUM) groundSlam(num == CHARGED_SLAM_NUM);
    }

    /** DAoT performGroundSlam: yere basma (önünde 4 blokta 3 genişlik) ya da güçlü darbe (14 blokta 7 genişlik, 4 derinlik). */
    private void groundSlam(boolean charged) {
        if (!(level() instanceof ServerLevel sl)) return;
        double yaw = Math.toRadians(getYRot());
        double fx = -Math.sin(yaw), fz = Math.cos(yaw);
        int radius = charged ? 7 : 3, depth = charged ? 4 : 2, distance = charged ? 14 : 4;
        float fling = charged ? 0.6F : 0.3F;
        double cx = getX() + fx * distance, cz = getZ() + fz * distance;
        int groundY = Mth.floor(getY());
        if (griefing()) {
            for (int dx = -radius; dx <= radius; dx++) {
                for (int dz = -radius; dz <= radius; dz++) {
                    if (dx * fx + dz * fz < -1.0 || dx * dx + dz * dz > radius * radius) continue;
                    for (int dy = 0; dy >= -depth; dy--) {
                        BlockPos pos = BlockPos.containing(cx + dx, groundY + dy, cz + dz);
                        BlockState st = sl.getBlockState(pos);
                        if (skipDebris(pos, st)) continue;
                        if (random.nextFloat() < fling) {
                            sl.removeBlock(pos, false);
                            double m = charged ? 2.5 : 1.0;
                            double vx = (fx * (1.0 + random.nextDouble() * 0.5) + (random.nextDouble() - 0.5) * 0.5) * m;
                            double vy = (0.5 + random.nextDouble() * 0.8) * m;
                            double vz = (fz * (1.0 + random.nextDouble() * 0.5) + (random.nextDouble() - 0.5) * 0.5) * m;
                            CosmeticDebris.fling(sl, pos, st, vx, vy, vz, 1, false);
                            continue;
                        }
                        sl.removeBlock(pos, false);
                    }
                }
            }
        }
        if (charged) {
            sl.playSound(null, cx, groundY, cz, SoundEvents.GENERIC_EXPLODE, SoundSource.HOSTILE, 5.0F, 0.3F);
            sl.playSound(null, cx, groundY, cz, SoundEvents.GENERIC_EXPLODE, SoundSource.HOSTILE, 4.0F, 0.6F);
            sl.sendParticles(ParticleTypes.EXPLOSION_EMITTER, cx, groundY + 1, cz, 3, 2.0, 1.0, 2.0, 0.0);
            sl.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, cx, groundY + 1, cz, 40, 4.0, 2.0, 4.0, 0.05);
            impactShake(0.8F);
        } else {
            sl.playSound(null, cx, groundY, cz, SoundEvents.GENERIC_EXPLODE, SoundSource.HOSTILE, 2.0F, 0.5F);
        }
    }

    /** 7: Kristal Pençe. Önündeki en yakını (önce yorgun düşmüş titan kullanıcısı, sonra gücü olan köylü) kristalle kavrar; tekrar basınca bırakır. */
    private void crystalClaw() {
        if (isGrabbing()) {
            releaseGrab();
            return;
        }
        LivingEntity controller = getControllingPassenger();
        double yaw = Math.toRadians(controller != null ? controller.getYRot() : getYRot());
        double fx = -Math.sin(yaw), fz = Math.cos(yaw);
        AABB box = getBoundingBox().inflate(10.0, 6.0, 10.0).move(fx * 4.0, 0.0, fz * 4.0);
        Entity best = null;
        int bestPrio = -1;
        double bestDist = Double.MAX_VALUE;
        for (Entity e : level().getEntities(this, box)) {
            if (!canBeGrabbed(e) || e == controller || protectsCommander(e)) continue;
            double dx = e.getX() - getX(), dz = e.getZ() - getZ();
            double horiz = Math.sqrt(dx * dx + dz * dz);
            if (horiz < 0.001 || horiz > 15.0 || (dx * fx + dz * fz) / horiz < 0.5) continue;
            if (!clearPath(e)) continue; // arada blok varsa değmez
            int prio = grabPriority(e);
            if (prio < bestPrio || prio == bestPrio && horiz >= bestDist) continue;
            best = e;
            bestPrio = prio;
            bestDist = horiz;
        }
        if (best == null || !grab(best)) return;
        level().playSound(null, best.getX(), best.getY(), best.getZ(), SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.HOSTILE, 4.0F, 0.6F);
        level().playSound(null, best.getX(), best.getY(), best.getZ(), SoundEvents.GLASS_PLACE, SoundSource.HOSTILE, 4.0F, 0.5F);
    }

    /** Köylü titanı: çekici geri çekip korunur (bırakınca güçlü vuruş olmaz, onu yapay zekâ ayrıca yapar). */
    @Override
    protected void aiGuard(boolean on) {
        entityData.set(ARMED, on && !isGuardBroken());
    }

    @Override
    protected void aiGrab() {
        if (!isGrabbing()) crystalClaw();
    }

    /** Kristal pençedekini yer (Shift + sol tık). */
    @Override
    protected void eatHeld() {
        if (!(grabbed() instanceof LivingEntity held) || isTitanAttacking()) return;
        level().playSound(null, getX(), getY() + 8.0, getZ(), SoundEvents.PLAYER_ATTACK_CRIT, SoundSource.HOSTILE, 4.0F, 0.4F);
        level().playSound(null, held.getX(), held.getY(), held.getZ(), SoundEvents.AMETHYST_CLUSTER_BREAK, SoundSource.HOSTILE, 4.0F, 0.6F);
        Titans.eat(this, held, 30.0F);
        if (!held.isAlive()) releaseGrab();
    }

    /** Saf titanın ensesi kutudaysa tek vuruşta ölür (DAoT TitanNapeEntity). */
    private boolean killPureNape(LivingEntity target, AABB box) {
        if (!(target instanceof PureTitan pure)) return false;
        if (pure.napeWithin(box)) pure.hitByShifter(this, true);
        return true;
    }

    private boolean skipTarget(LivingEntity target) {
        if (target == this || target.getVehicle() == this || isShifter(target)) return true;
        return target instanceof Player p && p.getVehicle() instanceof ShifterTitan;
    }

    /** DAoT performHammerBoneDamage: çekiç başının 3 blok çevresine vuruş (her hedefe sarsılma süresi boyunca bir kez). */
    private void performHammerBoneDamage() {
        if (!hasHammerSync()) return;
        Vec3 h = hammerPos;
        AABB box = new AABB(h.x - 3.0, h.y - 3.0, h.z - 3.0, h.x + 3.0, h.y + 3.0, h.z + 3.0);
        float base = KbConfig.f(KbConfig.SAVAS_DAMAGE) * (hasHammer() ? 1.5F : 1.0F);
        int num = attackNumber();
        if (num == HAMMER_ATTACK_NUM || num == HAMMER_ATTACK2_NUM) base *= 1.5F;
        for (LivingEntity target : level().getEntitiesOfClass(LivingEntity.class, box)) {
            if (skipTarget(target) || target.position().distanceTo(h) > 3.0 || target.hurtTime > 0) continue;
            if (!clearPath(target)) continue; // arada blok varsa değmez
            if (killPureNape(target, box)) continue;
            float dmg = target instanceof ShifterTitan ? base / 3.0F : base;
            if (target instanceof Player) dmg = Math.min(dmg, 8.0F);
            target.hurt(damageSources().mobAttack(this), dmg);
            level().playSound(null, target.getX(), target.getY(), target.getZ(), Titans.sound("shifter.flesh_hit"), SoundSource.HOSTILE,
                    8.0F, 0.8F + random.nextFloat() * 0.1F);
            Vec3 dir = new Vec3(target.getX() - getX(), 0.0, target.getZ() - getZ()).normalize();
            if (target instanceof ShifterTitan other) {
                other.setPendingKnockback(dir.scale(2.0).add(0.0, 0.5, 0.0));
            } else {
                target.setDeltaMovement(target.getDeltaMovement().add(dir.scale(1.5).add(0.0, 0.3, 0.0)));
                target.hurtMarked = true;
            }
        }
    }

    /** DAoT performSpinDamage: çekiç dönerken 8 blok çevresine yarım hasar; saf titanları biçer. */
    private void performSpinDamage() {
        AABB box = getBoundingBox().inflate(8.0, 6.0, 8.0);
        float base = KbConfig.f(KbConfig.SAVAS_DAMAGE) * 0.5F * (hasHammer() ? 1.5F : 1.0F);
        for (LivingEntity target : level().getEntitiesOfClass(LivingEntity.class, box)) {
            if (skipTarget(target) || target.distanceTo(this) > 8.0F) continue;
            if (!clearPath(target)) continue; // arada blok varsa değmez
            if (killPureNape(target, box)) continue;
            float dmg = target instanceof ShifterTitan ? base / 3.0F : base;
            target.hurt(damageSources().mobAttack(this), dmg);
            level().playSound(null, target.getX(), target.getY(), target.getZ(), Titans.sound("shifter.flesh_hit"), SoundSource.HOSTILE,
                    8.0F, 0.8F + random.nextFloat() * 0.1F);
            Vec3 dir = new Vec3(target.getX() - getX(), 0.0, target.getZ() - getZ()).normalize();
            if (target instanceof ShifterTitan other) {
                other.setPendingKnockback(dir.scale(2.0).add(0.0, 0.5, 0.0));
            } else {
                target.setDeltaMovement(target.getDeltaMovement().add(dir.scale(1.5).add(0.0, 0.3, 0.0)));
                target.hurtMarked = true;
            }
        }
    }

    private int surfaceY(double x, double z, int groundY) {
        for (int dy = 10; dy >= -10; dy--) {
            BlockPos check = BlockPos.containing(x, groundY + dy, z);
            if (level().getBlockState(check).isSolid() && !level().getBlockState(check.above()).isSolid()) return groundY + dy + 1;
        }
        return Integer.MIN_VALUE;
    }

    /** DAoT performPiercingThorns: 5-25 blok çevreye 10 dev diken; 25 blok içindekilere 15 hasar (titan kullanıcılarına 10). */
    private void performPiercingThorns() {
        if (!(level() instanceof ServerLevel sl)) return;
        int groundY = Mth.floor(getY());
        for (int i = 0; i < 10; i++) {
            double angle = Math.PI * 2.0 * i / 10.0 + (random.nextDouble() - 0.5) * 0.6;
            double radius = 5.0 + random.nextDouble() * 20.0;
            double x = getX() + Math.cos(angle) * radius, z = getZ() + Math.sin(angle) * radius;
            int y = surfaceY(x, z, groundY);
            if (y == Integer.MIN_VALUE) continue;
            SavasDiken spike = KesifBirligi.WARHAMMER_SPIKE.get().create(sl);
            if (spike == null) continue;
            spike.moveTo(x, y, z, 0.0F, 0.0F);
            spike.setProperties((random.nextFloat() - 0.5F) * 30.0F, (random.nextFloat() - 0.5F) * 30.0F,
                    9.0F + random.nextFloat() * 12.0F, 1.8F + random.nextFloat() * 2.4F);
            spike.setDelay((int) ((radius - 5.0) / 20.0 * 15.0) + random.nextInt(4));
            spike.setOwner(getShifter());
            sl.addFreshEntity(spike);
        }
        AABB box = getBoundingBox().inflate(25.0, 6.0, 25.0);
        for (LivingEntity target : level().getEntitiesOfClass(LivingEntity.class, box)) {
            if (skipTarget(target) || target.distanceTo(this) > 25.0F) continue;
            if (killPureNape(target, box)) continue;
            float dmg = KbConfig.f(KbConfig.SAVAS_DAMAGE); // titanlara da 15
            target.hurt(damageSources().mobAttack(this), dmg);
            level().playSound(null, target.getX(), target.getY(), target.getZ(), Titans.sound("shifter.flesh_hit"), SoundSource.HOSTILE,
                    8.0F, 0.8F + random.nextFloat() * 0.1F);
            Vec3 dir = new Vec3(target.getX() - getX(), 0.0, target.getZ() - getZ()).normalize();
            if (target instanceof ShifterTitan other) {
                other.setPendingKnockback(dir.scale(1.5).add(0.0, 2.0, 0.0));
            } else {
                target.setDeltaMovement(target.getDeltaMovement().add(dir.add(0.0, 0.8, 0.0)));
                target.hurtMarked = true;
            }
        }
        drainStamina(350.0F);
    }

    /** DAoT performSpikeField: 4-30 blok arasında halkalar halinde 90 küçük diken (48 saniye kalır). */
    private void performSpikeField() {
        if (!(level() instanceof ServerLevel sl)) return;
        int groundY = Mth.floor(getY());
        for (int i = 0; i < 90; i++) {
            double angle = Math.PI * 2.0 * i / 90.0;
            double ring = (i % 5 + 1) / 5.0;
            double radius = 4.0 + ring * 26.0;
            double x = getX() + Math.cos(angle) * radius, z = getZ() + Math.sin(angle) * radius;
            int y = surfaceY(x, z, groundY);
            if (y == Integer.MIN_VALUE) continue;
            SavasDiken spike = KesifBirligi.WARHAMMER_SPIKE.get().create(sl);
            if (spike == null) continue;
            spike.moveTo(x, y + 1, z, 0.0F, 0.0F);
            spike.setProperties(0.0F, 0.0F, 1.0F, 0.32F);
            spike.setDelay((int) ((radius - 4.0) / 26.0 * 15.0) + random.nextInt(3));
            spike.setOwner(getShifter());
            spike.setKind(SavasDiken.FIELD);
            spike.setLifetime(960);
            sl.addFreshEntity(spike);
        }
        drainStamina(300.0F);
    }

    /** DAoT performImpale: 10 blok önüne 53 blok boyunda dev diken; oradaki en yakın canlıyı tepesine saplar. */
    private void performImpale() {
        if (!(level() instanceof ServerLevel sl)) return;
        double yaw = Math.toRadians(getYRot());
        double fx = -Math.sin(yaw), fz = Math.cos(yaw);
        double x = getX() + fx * 10.0, z = getZ() + fz * 10.0;
        int y = Mth.floor(getY()) - 1;
        AABB box = new AABB(x - 6.0, y, z - 6.0, x + 6.0, y + 53, z + 6.0);
        LivingEntity victim = null;
        double best = Double.MAX_VALUE;
        for (LivingEntity target : level().getEntitiesOfClass(LivingEntity.class, box)) {
            if (skipTarget(target)) continue;
            if (target instanceof ZirhliTitan armored && armored.isConsciousnessTransferActive()) continue;
            double d = target.distanceToSqr(x, y, z);
            if (d < best) {
                best = d;
                victim = target;
            }
        }
        SavasDiken spike = KesifBirligi.WARHAMMER_SPIKE.get().create(sl);
        if (spike != null) {
            spike.moveTo(x, y, z, 0.0F, 0.0F);
            spike.setProperties(0.0F, 0.0F, 53.0F, 12.0F);
            spike.setOwner(getShifter());
            spike.setKind(SavasDiken.IMPALE);
            if (victim != null) {
                spike.setImpaleTarget(victim.getId());
                if (victim instanceof ShifterTitan t) t.setImpaled(true);
                victim.setDeltaMovement(Vec3.ZERO);
                victim.hurtMarked = true;
            }
            sl.addFreshEntity(spike);
        }
        if (griefing()) {
            for (int dx = -7; dx <= 7; dx++) {
                for (int dz = -7; dz <= 7; dz++) {
                    if (dx * dx + dz * dz > 49) continue;
                    for (int dy = 0; dy >= -3; dy--) {
                        BlockPos pos = new BlockPos(Mth.floor(x) + dx, y + dy, Mth.floor(z) + dz);
                        BlockState st = sl.getBlockState(pos);
                        if (skipDebris(pos, st)) continue;
                        sl.removeBlock(pos, false);
                        if (random.nextFloat() >= 0.4F) continue;
                        double dirX = dx == 0 ? (random.nextDouble() - 0.5) * 2.0 : dx;
                        double dirZ = dz == 0 ? (random.nextDouble() - 0.5) * 2.0 : dz;
                        CosmeticDebris.fling(sl, pos, st, dirX * 0.8 + (random.nextDouble() - 0.5) * 0.3, 0.8 + random.nextDouble() * 1.2,
                                dirZ * 0.8 + (random.nextDouble() - 0.5) * 0.3, 1, false);
                    }
                }
            }
        }
        sl.playSound(null, x, y, z, SoundEvents.GENERIC_EXPLODE, SoundSource.HOSTILE, 8.0F, 0.4F);
        sl.playSound(null, x, y, z, SoundEvents.STONE_BREAK, SoundSource.HOSTILE, 10.0F, 0.5F);
        sl.playSound(null, x, y, z, SoundEvents.POINTED_DRIPSTONE_LAND, SoundSource.HOSTILE, 10.0F, 0.3F);
        sl.playSound(null, x, y, z, Titans.sound("shifter.flesh_impact"), SoundSource.HOSTILE, 10.0F, 0.4F);
        sl.playSound(null, x, y, z, Titans.sound("shifter.flesh_impact"), SoundSource.HOSTILE, 10.0F, 0.5F);
        impactShake(0.8F);
    }

    // ---------- Sürüş (DAoT getRiddenSpeed) ----------

    /** Yürüme 0,3, koşma 1,02 (çekiçle 0,91), eğilme 0,15. */
    @Override
    protected float getRiddenSpeed(Player player) {
        if (isLanding() || isDefeated() || isKnocked()) {
            speed = 0.0;
            return 0.0F;
        }
        int num = attackNumber();
        boolean heavy = isTitanAttacking() && (fullBodyAttack(num) || num == SPIN_NUM || num == SUMMON_NUM);
        boolean canRun = isRunning() && !heavy && !isArmed() && !isTitanCrouching();
        double target = isTitanCrouching() ? 0.15 : canRun ? (hasHammer() ? 0.9107142857142857 : 1.02) : 0.3;
        double step = speedLerp();
        speed = speed < target ? Math.min(speed + step, target) : Math.max(speed - step, target);
        double s = speed;
        if (isBlinded()) s *= 2.0 / 3.0;
        if (isHitSlowed()) s *= 0.5;
        return (float) s;
    }

    // ---------- Tik ----------

    @Override
    public void tick() {
        if (!level().isClientSide() && isGrabbing() && tickCount % 4 == 0 && level() instanceof ServerLevel sl && grabbed() != null) {
            // Kristal pençedeki: etrafında kristal parçacıkları
            Entity g = grabbed();
            sl.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, KesifBirligi.HARDENED_CRYSTAL_BLOCK.get().defaultBlockState()),
                    g.getX(), g.getY() + g.getBbHeight() / 2.0, g.getZ(), 6, g.getBbWidth() * 0.6, g.getBbHeight() * 0.5, g.getBbWidth() * 0.6, 0.02);
        }
        super.tick();
        int key = isTitanCrouching() ? 1 : 0;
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
    }

    @Override
    protected void tickAbilities() {
        if (!(level() instanceof ServerLevel)) return;
        countDown(THORNS_CD);
        countDown(FIELD_CD);
        countDown(IMPALE_CD);
        LivingEntity rider = getControllingPassenger();
        if (isDefeated() || rider == null && !isVillagerTitan()) {
            if (isArmed()) entityData.set(ARMED, false);
            cancelSpin();
        }
        if (spinActive && (!isTitanAttacking() || attackNumber() != SPIN_NUM || isImpaled())) {
            spinActive = false;
            spinTimer = 0;
        }
        if (!isTitanAttacking()) return;
        int num = attackNumber();
        if (num == SPIN_NUM) {
            spinTimer++;
            if (spinTimer >= 8) performHammerBoneDamage();
            if (spinTimer >= 8 && (spinTimer - 8) % 5 == 0) performSpinDamage();
            if (spinTimer % 5 == 0) {
                level().playSound(null, getX(), getY(), getZ(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.HOSTILE, 10.0F, 2.0F);
            }
            return;
        }
        if ((num == HAMMER_ATTACK_NUM || num == HAMMER_SLAM_NUM) && attackElapsed() >= 4) performHammerBoneDamage();
        if (num == SUMMON_NUM || num == UNSUMMON_NUM) {
            summonTicks++;
            if (summonTicks >= attackTicks(num) - 1) {
                entityData.set(HAS_HAMMER, num == SUMMON_NUM);
                summonTicks = 0;
                stopAttack();
            }
        }
    }

    private void countDown(EntityDataAccessor<Integer> key) {
        int v = entityData.get(key);
        if (v > 0) entityData.set(key, v - 1);
    }

    // ---------- Animasyon (DAoT WarhammerTitanEntity) ----------

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "movement_controller", 6, this::movementPredicate));
        controllers.add(new AnimationController<>(this, "action_controller", 6, this::actionPredicate));
    }

    private PlayState movementPredicate(AnimationState<SavasCekiciTitan> state) {
        state.getController().setAnimationSpeed(1.0);
        if (isTransforming() || isDismounting() || isDefeated() || isKnocked()) return PlayState.STOP;
        if (isTitanJumping() && !onGround()) return state.setAndContinue(JUMP);
        if (isTitanFalling()) return state.setAndContinue(FALLING_ANIM);
        if (isLanding()) return state.setAndContinue(LAND);
        boolean hammer = hasHammer();
        if (isTitanCrouching() || crossShielded()) return state.setAndContinue(hammer ? CROUCH_HAMMER : CROUCH);
        if (crossAnim() != 0) return state.setAndContinue(hammer ? IDLE : IDLE_NOHAMMER);
        int num = attackNumber();
        if (isTitanAttacking() && (num == HAMMER_SLAM_NUM || num == THORNS_NUM || num == FIELD_NUM || num == IMPALE_NUM || num == STOMP_NUM)) {
            return state.setAndContinue(hammer ? IDLE : IDLE_NOHAMMER);
        }
        if (isMoving()) {
            if (isRunning() && !isArmed()) return state.setAndContinue(hammer ? RUN_HAMMER : RUN);
            return state.setAndContinue(hammer ? WALK : WALK_NOHAMMER);
        }
        return state.setAndContinue(hammer ? IDLE : IDLE_NOHAMMER);
    }

    private PlayState actionPredicate(AnimationState<SavasCekiciTitan> state) {
        state.getController().transitionLength(6);
        boolean hammer = hasHammer();
        if (isDefeated()) return PlayState.STOP;
        if (isTransforming()) return state.setAndContinue(SHIFT);
        if (isKnocked()) return state.setAndContinue(KNOCKED_ANIM);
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
        // Başka gücün yetenekleri bu bedenin animasyonlarıyla
        int cross = crossAnim();
        if (cross != 0 && !isTitanAttacking()) return state.setAndContinue(cross == CROSS_SLAM ? GROUND_SLAM : STOMP);
        if (isTitanAttacking()) {
            int num = attackNumber();
            boolean spin = num == SPIN_NUM;
            boolean stomp = num == THORNS_NUM || num == FIELD_NUM || num == IMPALE_NUM || num == STOMP_NUM;
            if (spin || wasPlayingSpin || stomp || num == CHARGED_SLAM_NUM) state.getController().transitionLength(0);
            wasPlayingSpin = spin;
            return switch (num) {
                case PUNCH_L_NUM -> state.setAndContinue(PUNCH_LEFT);
                case PUNCH_R_NUM -> state.setAndContinue(PUNCH_RIGHT);
                case JAB_L_NUM -> state.setAndContinue(JAB_L);
                case JAB_R_NUM -> state.setAndContinue(JAB_R);
                case HAMMER_ATTACK2_NUM -> state.setAndContinue(ATTACK2);
                case HAMMER_SLAM_NUM -> state.setAndContinue(GROUND_SLAM);
                case SPIN_NUM -> state.setAndContinue(SPIN_UPPER);
                case CHARGED_SLAM_NUM -> state.setAndContinue(CHARGE_KRON3);
                case THORNS_NUM, FIELD_NUM, IMPALE_NUM, STOMP_NUM -> state.setAndContinue(STOMP);
                case SUMMON_NUM -> state.setAndContinue(SUMMON_HAMMER);
                case UNSUMMON_NUM -> state.setAndContinue(UNSUMMON_HAMMER);
                default -> state.setAndContinue(ATTACK1);
            };
        }
        if (wasPlayingSpin) {
            state.getController().transitionLength(0);
            wasPlayingSpin = false;
        }
        if (isDismounting()) return state.setAndContinue(DISMOUNT);
        if (isArmed()) {
            if (hammer) return state.setAndContinue(CHARGE_KRON);
            return state.setAndContinue(isTitanCrouching() ? CROUCH_ARMED : ARMED_IDLE);
        }
        if (isTitanCrouching()) return state.setAndContinue(hammer ? CROUCH_HAMMER_UPPER : CROUCH_UPPER);
        if (isMoving()) {
            if (isRunning() && !isArmed()) return state.setAndContinue(hammer ? RUN_HAMMER_UPPER : RUN_UPPER);
            return state.setAndContinue(hammer ? WALK_UPPER : WALK_NOHAMMER_UPPER);
        }
        return state.setAndContinue(hammer ? IDLE_UPPER : IDLE_NOHAMMER_UPPER);
    }

    public static int cdThorns() {
        return KbConfig.ticks(KbConfig.CD_THORNS);
    }

    public static int cdField() {
        return KbConfig.ticks(KbConfig.CD_FIELD);
    }

    public static int cdImpale() {
        return KbConfig.ticks(KbConfig.CD_IMPALE);
    }
}
