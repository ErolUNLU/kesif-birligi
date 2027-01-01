package com.kesifbirligi;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.ForgeMod;
import net.minecraftforge.entity.PartEntity;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.core.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.util.GeckoLibUtil;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Dönüşülebilen (şifter) titanların ortak temeli, DAoT AttackTitanEntity'den: oyuncu içine girip WASD ile sürer,
 * sol tık kombo, zıplama, enseden çıkış duruşu (X), çıkışta Shift ile inme, ense (3 vuruş) ve göz vuruş kutuları,
 * yenik düşme ve etkisiz kalma, can barı, ayak sesleri. Hareket fiziği oyuncunun istemcisinde, kurallar sunucuda.
 */
public abstract class ShifterTitan extends Monster implements GeoEntity {
    private static final EntityDataAccessor<Optional<UUID>> SHIFTER = SynchedEntityData.defineId(ShifterTitan.class, EntityDataSerializers.OPTIONAL_UUID);
    /** Köylü titanını oynayan admin (kukla): titan kullanıcısı gibi sayılır ama güç ona geçmez. */
    private static final EntityDataAccessor<Optional<UUID>> PUPPET = SynchedEntityData.defineId(ShifterTitan.class, EntityDataSerializers.OPTIONAL_UUID);
    private static final EntityDataAccessor<Integer> TRANSFORM = SynchedEntityData.defineId(ShifterTitan.class, EntityDataSerializers.INT);
    /** Boş bedenin buharlaşması: 0 (yeni) - 1000 (kayboluyor). */
    private static final EntityDataAccessor<Integer> DECAY = SynchedEntityData.defineId(ShifterTitan.class, EntityDataSerializers.INT);
    /** Kükreme donmasının hazır olacağı oyun zamanı (HUD'daki geri sayım için istemciye gider). */
    private static final EntityDataAccessor<Integer> ROAR_READY = SynchedEntityData.defineId(ShifterTitan.class, EntityDataSerializers.INT);
    /** Kurucu'yu taşıma (Koru/Omuz emri): 0 yok, 1 elinde, 2 omzunda. */
    private static final EntityDataAccessor<Integer> CARRY_HOW = SynchedEntityData.defineId(ShifterTitan.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> FLAGS = SynchedEntityData.defineId(ShifterTitan.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> ATTACK_NUM = SynchedEntityData.defineId(ShifterTitan.class, EntityDataSerializers.INT);
    /** Ağızda tutulan varlık (DAoT grab), -1 yok. */
    private static final EntityDataAccessor<Integer> GRABBED = SynchedEntityData.defineId(ShifterTitan.class, EntityDataSerializers.INT);
    /** DAoT triggerHitReaction: 0 yok, 1 önden sol, 2 önden sağ, 3 arkadan sol, 4 arkadan sağ (10 tik). */
    private static final EntityDataAccessor<Integer> HIT_REACTION = SynchedEntityData.defineId(ShifterTitan.class, EntityDataSerializers.INT);
    /** DAoT applyHitSlow: vurulunca kalan yavaşlama tikleri (hız yarıya iner). */
    private static final EntityDataAccessor<Integer> HIT_SLOW = SynchedEntityData.defineId(ShifterTitan.class, EntityDataSerializers.INT);
    /** DAoT DATA_KNOCKED_YAW: yere serilen titanın kilitli yönü. */
    private static final EntityDataAccessor<Float> KNOCKED_YAW = SynchedEntityData.defineId(ShifterTitan.class, EntityDataSerializers.FLOAT);
    /** Kurucu emri: 0 yok, 1 Dur, 2 Gel, 3 Saldır. */
    private static final EntityDataAccessor<Integer> FOUNDER_CMD = SynchedEntityData.defineId(ShifterTitan.class, EntityDataSerializers.INT);
    /** Kurucu emrinin hedefinin yeri (Gel: Kurucu, Saldır: hedef). */
    private static final EntityDataAccessor<org.joml.Vector3f> FOUNDER_POS = SynchedEntityData.defineId(ShifterTitan.class, EntityDataSerializers.VECTOR3);
    /** Bedenin sahibine göre bonuslar (sunucu ilk tikte hesaplar, istemci hız için okur). */
    private static final EntityDataAccessor<Integer> BONUS = SynchedEntityData.defineId(ShifterTitan.class, EntityDataSerializers.INT);
    /** Uyanmış Kurucu ve ikinci güç bonusları: Saldırı +%20 vuruş, Zırhlı -%15 titan hasarı, Savaş -%25 kristal dayanıklılığı, Çene +%10 koşu, Kurucu -%25 dönüşüm bedeli. */
    public static final int B_AWAKE = 1, B_SALDIRI = 2, B_ZIRHLI = 4, B_SAVAS = 8, B_CENE = 16, B_KURUCU = 32;
    /** Başka bir gücün bu bedende kullanılan yetenekleri: 1 hücum (Zırhlı), 2 bilinç aktarımı (Zırhlı). */
    private static final EntityDataAccessor<Integer> CROSS_FLAGS = SynchedEntityData.defineId(ShifterTitan.class, EntityDataSerializers.INT);
    /** Hücumda koşulan tik (hız 200 tikte 1,5 kata çıkar). */
    private static final EntityDataAccessor<Integer> CROSS_CHARGE = SynchedEntityData.defineId(ShifterTitan.class, EntityDataSerializers.INT);
    /** Başka gücün yeteneğinin oynattığı animasyon (CROSS_SLAM / KICK / ROAR), 0 yok. */
    private static final EntityDataAccessor<Integer> CROSS_ANIM = SynchedEntityData.defineId(ShifterTitan.class, EntityDataSerializers.INT);
    public static final int CROSS_BREACH = 1, CROSS_SHIELD = 2;
    /** Uyanmış Kurucu'nun seçtiği başka bir titan bedeni (iz Kurucu izi, Savaş Çekici'nde koza yok). */
    public static final int FOUNDING_BODY = 4;
    /** Başka güç: Zırhlı'nın tırmanması (Saldırı/Kurucu bedenleri), Çene'nin ense sertleştirmesi. */
    public static final int CROSS_CLIMB = 8, CROSS_NAPE = 16;
    public static final int CROSS_SLAM = 1, CROSS_KICK = 2, CROSS_ROAR = 3;
    private int crossAnimTicks, crossCrashCooldown;
    private float crossHeadingYaw = Float.NaN;

    /** Başka gücün Zırhlı hücumu: önündeki blokları Zırhlı'nınki gibi yıkar (DAoT performChargeBlockBreaking). */
    public void crossChargeBreak(ServerLevel sl) {
        if (crossCrashCooldown > 0) crossCrashCooldown--;
        if (!griefing()) return;
        double yaw = Math.toRadians(getYRot());
        double fx = -Math.sin(yaw), fz = Math.cos(yaw);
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
                    if (st.isAir() || st.getDestroySpeed(sl, pos) < 0.0F || st.is(net.minecraft.tags.BlockTags.WITHER_IMMUNE)
                            || st.getBlock() instanceof net.minecraft.world.level.block.LiquidBlock && random.nextFloat() > 0.05F) continue;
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
        if (brokeAny && crossCrashCooldown <= 0) {
            impactCrashSound();
            crossCrashCooldown = 7;
        }
    }
    /** Gövdedeki titan kullanıcısının bedeni dışındaki güç sayısı (sunucu). */
    private int extraPowers;

    public int crossAnim() {
        return entityData.get(CROSS_ANIM);
    }

    /** Sunucu: başka gücün yeteneği için bedenin kendi animasyonu (bu kadar tik). */
    public void playCrossAnim(int kind, int ticks) {
        entityData.set(CROSS_ANIM, kind);
        crossAnimTicks = ticks;
    }

    /** Başka gücün hücumuyla koşuyor (kollar başın üstünde). */
    public boolean crossCharging() {
        return crossFlag(CROSS_BREACH) && isRunning() && isMoving();
    }

    public boolean crossShielded() {
        return crossFlag(CROSS_SHIELD);
    }
    protected static final int DISMOUNTING = 1, ATTACKING = 2, MOVING = 4, CROUCHING = 8, DEFEATED = 16, INCAPACITATED = 32,
            FALLING = 64, LANDING = 128, JUMPING = 256, LOW_STAMINA = 512, RUNNING = 1024, BLINDED = 2048, SLIDING = 4096,
            IMPALED = 8192, KNOCKED = 16384;
    /** DAoT varsayılanları (ModConfig): saldırı 15 hasar, 14 blok menzil; oyuncuya en fazla 8. */
    private static final float TITAN_LIGHT = 8.0F, TITAN_HEAVY = 15.0F;

    static float attackDamage() {
        return KbConfig.f(KbConfig.HIT_DAMAGE);
    }

    static float playerDamageCap() {
        return KbConfig.f(KbConfig.PLAYER_CAP);
    }

    /** Yumruğun erişimi: titanın gövdesinin kenarından hedefin vücuduna (bedenin boyuyla ölçeklenir). */
    static double attackRange() {
        return KbConfig.d(KbConfig.HIT_RANGE);
    }

    /** Boş kalan beden bu sürede buharlaşır (varsayılan 60 sn). */
    private static long despawnTicks() {
        return Math.max(1L, KbConfig.ticks(KbConfig.BODY_DESPAWN));
    }
    public static final String FALL_IMMUNE_TAG = "kb_shifter_dismount";
    /** Titan halinde saniyede yaklaşık 2,4 dayanıklılık gider (DAoT). */
    public static float staminaDrain() {
        return KbConfig.f(KbConfig.ST_DRAIN) / 20.0F;
    }

    /** İstemci: Kurucu'nun Yollar görüşünde altın renkte parlayan titanlar. */
    public static final Set<Integer> GOLD_GLOW = java.util.concurrent.ConcurrentHashMap.newKeySet();

    @Override
    public int getTeamColor() {
        return GOLD_GLOW.contains(getId()) ? 0xFFAA00 : super.getTeamColor();
    }

    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
    public final ShifterPart nape, eye;
    private final ShifterPart[] parts;
    @Nullable
    private ServerBossEvent bossBar;
    private final Map<UUID, Integer> napeCooldown = new HashMap<>();
    private final Set<UUID> hitThisSwing = new HashSet<>();
    private int hitReactionTicks, knockedTicks;
    private int attackAnimTicks, attackCooldown, attackEffectTimer, lastCombo, dismountToggleCooldown, deathAnimTicks;
    private int incapacitateTicks, blindTicks, stompCooldown, walkTicks, jumpAnimTicks, jumpToFallTicks, jumpCooldown,
            landingTicks, lastNapeTick = -1;
    private boolean attackEffectDone, jumpLaunched, jumpApplied, wasRunning;
    private double jumpDirX, jumpDirZ, jumpVelX, jumpVelY, jumpVelZ, currentSpeed;
    private long despawnAt = -1L;
    /** İstemcinin modelden bildirdiği ense/göz konumları. */
    @Nullable
    private Vec3 syncedNape, syncedEye;
    private long lastSync = -100L;
    /** İstemci: zıplama yayı (fizik oyuncunun istemcisinde). */
    protected boolean clientInJumpArc;
    /** İstemci: baş kemiğinin titanın ayağına göre yeri (kamera buna bağlanır, DAoT ShifterHeadCameraAnchor). */
    @Nullable
    public Vec3 clientHeadOffset;
    /** İstemci: ağız kemiğinin dünyadaki yeri (ağızda tutulan varlık buraya konur). */
    @Nullable
    private Vec3 clientMouth;
    private long clientMouthTime = -100L;
    /** Ağza alma sırasında binmeye izin, bırakırken inmeye izin. */
    private boolean grabMount, releasingGrab, grabbedHadNoAi, keepGrabOnDismount;
    /** Oyuncunun eğilme tuşu (paketle gelir; vanilla Shift binekte her tick sıfırlandığı için titriyordu). */
    private boolean crouchInput;
    /** DAoT setPendingKnockback: başka bir titanın vuruşuyla 8 tick kayma. */
    @Nullable
    private Vec3 slideVelocity;
    private int slideTicks;
    private float lockedYaw = Float.NaN;

    protected ShifterTitan(EntityType<? extends Monster> type, Level level) {
        super(type, level);
        noCulling = true;
        setPersistenceRequired();
        setMaxUpStep(5.0F);
        nape = new ShifterPart(this, true, partSize());
        eye = new ShifterPart(this, false, partSize());
        parts = new ShifterPart[]{nape, eye};
        setId(getId());
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes().add(Attributes.MAX_HEALTH, 400.0).add(Attributes.MOVEMENT_SPEED, 0.3)
                .add(Attributes.ATTACK_DAMAGE, 5.0).add(Attributes.FOLLOW_RANGE, 32.0).add(Attributes.KNOCKBACK_RESISTANCE, 1.0)
                .add(ForgeMod.ENTITY_GRAVITY.get(), 0.65);
    }

    // ---------- Titan türüne göre (Çene, Saldırı, ...) ----------

    /** Ekranda ve can barında görünen ad. */
    public abstract String titanName();

    /** Modelin dosya adı (geo/shifter/<ad>.geo.json, textures/entity/shifter/<ad>.png, animations/shifter/<ad>...). */
    public abstract String modelName();

    /** Modelin gerçek boyu (kamera sarsıntısı ve büyüme efekti için). */
    public abstract float visualHeight();

    protected abstract double configHealth();

    protected abstract int napeHits();

    protected abstract double walkSpeed();

    protected abstract double runSpeed();

    protected abstract double speedLerp();

    protected abstract int comboCount();

    protected abstract int attackTicks(int attack);

    protected abstract int attackEffectTick(int attack);

    protected abstract float damageMultiplier();

    /** Dayanıklılık %10'un altında: titan bedeni de kendini yenilemez. */
    boolean staminaTooLow() {
        if (isVillagerTitan()) return villagerStamina < KoyluTitan.maxStamina(bodyPowerOf()) * 0.1F;
        if (getControllingPassenger() instanceof ServerPlayer sp && !isPuppet(sp) && ShifterStamina.isShifter(sp) && !ShifterStamina.infinite(sp)) {
            return ShifterStamina.get(sp) < ShifterStamina.maxStamina(sp) * 0.1F;
        }
        return false;
    }

    /** Başka titanlara vuruşların çarpanı (Saldırı 1.5, Zırhlı 1.25, Çene 0.75). */
    protected float titanMultiplier() {
        return damageMultiplier();
    }

    public boolean bonus(int bit) {
        return (entityData.get(BONUS) & bit) != 0;
    }

    /** Bu bedenin ait olduğu titan gücü. */
    public TitanPowers.Power bodyPowerOf() {
        if (this instanceof YmirTitan || this instanceof KurucuTitan) return TitanPowers.Power.KURUCU;
        if (this instanceof DisiTitan) return TitanPowers.Power.DISI;
        if (this instanceof SavasCekiciTitan) return TitanPowers.Power.SAVAS_CEKICI;
        if (this instanceof JawTitan) return TitanPowers.Power.CENE;
        if (this instanceof YukTitan) return TitanPowers.Power.YUK;
        if (this instanceof ZirhliTitan) return TitanPowers.Power.ZIRHLI;
        return TitanPowers.Power.SALDIRI;
    }

    private int computeBonus() {
        if (getShifter() == null || getServer() == null) return 0;
        java.util.List<TitanPowers.Power> held = Titans.powersOf(getServer(), getShifter());
        TitanPowers.Power own = bodyPowerOf();
        int b = 0;
        if (held.contains(TitanPowers.Power.KURUCU) && KurucuEmir.awakened(getServer(), getShifter())) b |= B_AWAKE;
        if (own != TitanPowers.Power.SALDIRI && held.contains(TitanPowers.Power.SALDIRI)) b |= B_SALDIRI;
        if (own != TitanPowers.Power.ZIRHLI && held.contains(TitanPowers.Power.ZIRHLI)) b |= B_ZIRHLI;
        if (own != TitanPowers.Power.SAVAS_CEKICI && held.contains(TitanPowers.Power.SAVAS_CEKICI)) b |= B_SAVAS;
        if (own != TitanPowers.Power.CENE && held.contains(TitanPowers.Power.CENE)) b |= B_CENE;
        if (own != TitanPowers.Power.KURUCU && held.contains(TitanPowers.Power.KURUCU)) b |= B_KURUCU;
        return b;
    }

    protected abstract double reachScale();

    /** Eğilebilir mi (Saldırı titanı eğilir, Çene eğilmez). */
    protected abstract boolean canCrouch();

    /** Binicinin yüksekliği: içerideyken başın hizası, çıkış duruşunda enseden belden yukarısı görünür. */
    protected abstract double riderHeight(boolean dismounting);

    protected abstract double riderForward(boolean dismounting);

    /** Ense ve göz kemiklerinin modeldeki yeri (yedek konum, istemci bildirmezse). */
    protected abstract Vec3 napeModel();

    protected abstract Vec3 eyeModel();

    /** Koşarken kaç tickte bir ayak sesi (0: yürüyüş ritmi). */
    protected int stompInterval(boolean running) {
        return running ? 12 : 15;
    }

    protected float jumpVertical() {
        return 4.5F;
    }

    protected float jumpHorizontal() {
        return 3.6F;
    }

    /** Saldırı sırasında her tick hasar verir (Çene), ya da sadece vuruş anında (Saldırı). */
    protected boolean continuousDamage() {
        return false;
    }

    /** DAoT cameraHeight: üçüncü şahısta kamera en fazla bunun 0,8'i kadar geride durur. */
    public float cameraHeight() {
        return visualHeight() * 1.25F;
    }

    /** Ağız kemiğinin modeldeki yeri (yedek konum). */
    protected Vec3 mouthModel() {
        return eyeModel();
    }

    /** Bu saldırı numarası bir yetenek mi (kombo işlemez, sol tık yeteneği bölmez). */
    protected boolean isAbilityAttack(int num) {
        return false;
    }

    /** Tüm bedenle yapılan yetenek (koşamaz). */
    protected boolean fullBodyAttack(int num) {
        return false;
    }

    /** Yetenek tuşu (1-9). target: kilitlenilen varlık, -1 yok. */
    public void ability(ServerPlayer player, int slot, int target) {
    }

    /** Yeteneklerin sunucu tiki. */
    protected void tickAbilities() {
    }

    /** Yeteneklerin istemci tiki. */
    protected void clientTickAbilities() {
    }

    /** Sağ tık basılı/bırakıldı (Çene: duvara tutunma). */
    protected void useInput(boolean down) {
    }

    /** DAoT canBeGrabbedByFemale: titan olmayan canlılar (bir titan kullanıcısının titanına binmiyorsa). */
    protected static boolean canBeGrabbed(Entity e) {
        if (!(e instanceof LivingEntity) || !e.isAlive()) return false;
        if (e instanceof PureTitan || e instanceof ShifterTitan || e instanceof TitanDummy) return false;
        if (e instanceof Player p && p.isSpectator()) return false;
        if (KristalUyku.sealed(e)) return false; // kristale gömülü tutulamaz
        if (Dokunulmaz.global(e)) return false; // Kurucu'nun dokunulmazı
        return !(e.getVehicle() instanceof ShifterTitan) && !(e.getVehicle() instanceof PureTitan);
    }

    /**
     * Tutma önceliği: 2 yorgun düşmüş (ya da istemsiz dönüşümü kapalı) titan kullanıcısı, 1 gücü olan köylü, 0 diğerleri.
     */
    protected static int grabPriority(Entity e) {
        if (e.getServer() == null || Titans.powersOf(e.getServer(), e.getUUID()).isEmpty()) return 0;
        if (e instanceof ServerPlayer sp) {
            net.minecraft.world.effect.MobEffectInstance tired = sp.getEffect(net.minecraft.world.effect.MobEffects.WEAKNESS);
            return tired != null && tired.getAmplifier() >= 4 || !AbilityLoadout.involuntary(sp) ? 2 : 0;
        }
        return Titans.isVillagerLike(e) ? 1 : 0;
    }

    /** Tutulan varlık bırakılmış olsa da tutuluyor sayılır (DAoT: yerken ağza düşen). */
    protected boolean holdsGrabLoose() {
        return false;
    }

    /** Titan kullanıcısı titandan tamamen indi. */
    protected void onFullDismount() {
    }

    /** Eğilemez (saldırırken ya da ağzında biri varken). */
    protected boolean crouchBlocked() {
        return isTitanAttacking() || isGrabbing();
    }

    /** Tutulan varlığın durduğu kemik (Çene: ağız, Saldırı: el). */
    public String grabBoneName() {
        return "mouth_hitbox";
    }

    /** Doku dosyasının adı (sertleşince değişebilir). */
    public String textureName() {
        return modelName();
    }

    /** Buharlaşma oranı (0-1), istemcide çizim için. */
    public float decay() {
        return entityData.get(DECAY) / 1000.0F;
    }

    /** Animasyon dosyası (varyantlar başka modelle aynı animasyonları kullanabilir). */
    public String animationName() {
        return modelName();
    }

    public boolean isLanding() {
        return flag(LANDING);
    }

    /** Kükreme tuşu (DAoT: sadece Saldırı Titanı). */
    protected void roarInput() {
    }

    /** Kükremede donma (Titan Upgrade eklentisindeki gibi): 40 blok, 2 saniye, 30 saniye bekleme. */
    private static final Map<UUID, Long> ROAR_FREEZE_READY = new HashMap<>();

    /** Son saldırı anı (köylüler saldıran titandan korkar, duran titandan korkmaz). */
    private long lastAggro = -100000L;

    public void markAggro() {
        lastAggro = level().getGameTime();
    }

    /** Son 10 saniyede saldırdı mı (vuruş, yetenek, tutma, kükreme ya da birine hasar verme). */
    public boolean recentlyAggressive() {
        return level().getGameTime() - lastAggro < 200L;
    }

    /** Kükreme: yakındaki insanlar (oyuncular, köylüler, küçük canlılar) donar; titanlar etkilenmez. */
    protected void roarFreeze() {
        if (!(level() instanceof ServerLevel sl)) return;
        markAggro();
        UUID key = getShifter() != null ? getShifter() : getUUID();
        long now = sl.getGameTime();
        Long ready = ROAR_FREEZE_READY.get(key);
        if (ready != null && now < ready) return; // bekleme dolmadı: sadece ses ve animasyon
        ROAR_FREEZE_READY.put(key, now + cdRoarFreeze());
        entityData.set(ROAR_READY, (int) (now + cdRoarFreeze()));
        double range = KbConfig.d(KbConfig.ROAR_RANGE) + getBbWidth() / 2.0;
        for (LivingEntity e : sl.getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(range))) {
            if (e == this || e instanceof ShifterTitan || e instanceof PureTitan || isShifter(e) || e.getVehicle() == this) continue;
            if (e.getVehicle() instanceof ShifterTitan || e.getVehicle() instanceof PureTitan || Titans.inTitanForm(e)) continue;
            if (e instanceof Player pl && (pl.isCreative() || pl.isSpectator())) continue;
            if (Dokunulmaz.blocks(e, this) || e.distanceTo(this) > range) continue;
            e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, roarFreezeTicks(), Odm.FREEZE_AMPLIFIER, false, false, true));
            e.setDeltaMovement(0.0, Math.min(0.0, e.getDeltaMovement().y), 0.0);
            e.hurtMarked = true;
            if (e instanceof ServerPlayer sp) sp.displayClientMessage(Component.literal("§c§lKükremeyle donup kaldın!"), true);
        }
    }

    /** Bekleme aynı kişiye bağlı: yeni bedene de taşınır (yarım saniyede bir eşitlenir). */
    private void syncRoarReady() {
        UUID key = getShifter() != null ? getShifter() : getUUID();
        Long ready = ROAR_FREEZE_READY.get(key);
        int value = ready == null ? 0 : (int) (long) ready;
        if (entityData.get(ROAR_READY) != value) entityData.set(ROAR_READY, value);
    }

    /** İstemci: kükreme donmasının kalan bekleme süresi (tick). */
    public int roarCooldownLeft() {
        return Math.max(0, entityData.get(ROAR_READY) - (int) level().getGameTime());
    }

    /** Çıkış duruşunda binicinin ayak hizası (null: riderHeight/riderForward ile). */
    @Nullable
    protected Vec3 dismountRiderPos(Entity rider) {
        return null;
    }

    /** Binicinin hareket girdisi yok sayılır (DAoT: korunurken). */
    protected boolean riddenInputBlocked() {
        return false;
    }

    /** Titanın yönünü kendisi belirler (DAoT: silahlı duruşta kameraya, tırmanırken duvara döner); true ise yürüyüş yönüne dönmez. */
    protected boolean steerRidden(Player player) {
        return false;
    }

    /** Yerinde tutulur (duvara tutunmuş): hareket etmez, düşmez. */
    protected boolean holdInPlace() {
        return false;
    }

    /** Ense sertleşmiş: bıçak kesemez. */
    public boolean napeHardened() {
        return false;
    }

    /** Sert enseye vurulunca çıkan yazı. */
    protected String napeHardMessage() {
        return "§bEnse sertleşmiş, bıçağın kesemiyor!";
    }

    /** Sert enseye vurulunca saçılan parçacığın bloğu (Çene: buz, Zırhlı: kum). */
    protected BlockState napeShardState() {
        return Blocks.ICE.defaultBlockState();
    }

    /** Başka bir titan kullanıcısının vuruşu (DAoT Zırhlı: hücumda önden %20). */
    protected float titanDamageScale(Entity attacker, float amount) {
        return amount;
    }

    /** Hiç hasar almaz, ensesi kesilmez (DAoT Zırhlı bilinç aktarımı). */
    protected boolean damageImmune() {
        return false;
    }

    /** Kör edilemez (DAoT Zırhlı hücum modu). */
    protected boolean blindImmune() {
        return false;
    }

    /** Can her tick bu kadar dolar (DAoT 0,05; bilinç aktarımında 0,15). */
    protected float regenPerTick() {
        return KbConfig.f(KbConfig.REGEN_PER_SEC) / 20.0F;
    }

    /** Zıplayamaz (DAoT Zırhlı canı azken). */
    protected boolean jumpBlocked() {
        return false;
    }

    /** Ayak sesi (DAoT Zırhlı: kendi üç sesi, perde 0,1). */
    protected void playStompSound(ServerLevel sl, float volume) {
        sl.playSound(null, getX(), getY(), getZ(), Titans.sound("titan.stomp"), SoundSource.HOSTILE, volume, 0.5F + random.nextFloat() * 0.1F);
    }

    /** Ensenin yedek yeri, istemci bildirmezse (Savaş Çekici: kristale giden ipin ortası). */
    protected Vec3 fallbackNapePos() {
        return world(napeModel());
    }

    /** Ense ve gözün titandan en fazla ne kadar uzakta olabileceği (bildirilen konumlar için sınır). */
    public double partSyncRange() {
        return visualHeight() + 6.0;
    }

    /** Ense ve göz kutularının boyu (Kurucu II ve Ymir: 4,67). */
    protected float partSize() {
        return 1.15F;
    }

    /** Modelin çizim ölçeği (Kurucu II: 4,67 kat büyük çizilir, kutusu aynı kalır). */
    public double renderScale() {
        return 1.0;
    }

    /** Yana yürüme girdisinin çarpanı (Ymir: 0,2). */
    protected float strafeScale() {
        return 1.0F;
    }

    // ---------- Başka güçlerin yetenekleri (CrossAbilities) ----------

    public boolean crossFlag(int bit) {
        return (entityData.get(CROSS_FLAGS) & bit) != 0;
    }

    public void setCrossFlag(int bit, boolean on) {
        int f = entityData.get(CROSS_FLAGS);
        int next = on ? f | bit : f & ~bit;
        if (next != f) entityData.set(CROSS_FLAGS, next);
        if (bit == CROSS_BREACH && !on) setCrossCharge(0);
    }

    public boolean foundingBody() {
        return crossFlag(FOUNDING_BODY);
    }

    public int crossCharge() {
        return entityData.get(CROSS_CHARGE);
    }

    public void setCrossCharge(int ticks) {
        if (entityData.get(CROSS_CHARGE) != ticks) entityData.set(CROSS_CHARGE, ticks);
    }

    /** Hücumdayken önden gelen titan vuruşu: hasarın beşte biri. */
    private boolean crossBreachFront(Entity attacker) {
        if (!crossFlag(CROSS_BREACH)) return false;
        double yaw = Math.toRadians(getYRot());
        Vec3 to = new Vec3(attacker.getX() - getX(), 0.0, attacker.getZ() - getZ());
        return to.lengthSqr() > 1.0E-4 && to.normalize().dot(new Vec3(-Math.sin(yaw), 0.0, Math.cos(yaw))) > 0.3;
    }

    // ---------- Kurucu emri (Dur, Gel, Saldır) ----------

    public int founderCommand() {
        return entityData.get(FOUNDER_CMD);
    }

    /** Kurucu'nun emri altında: binici yürüyemez, saldıramaz, yetenek kullanamaz, çıkamaz. */
    /** Emir titanı kilitliyor mu (5: Kurucu'yu taşıyor, kilit yok: titanı yine sahibi sürer). */
    public boolean founderLocked() {
        int cmd = founderCommand();
        return cmd != 0 && cmd != 5;
    }

    public Vec3 founderPos() {
        org.joml.Vector3f v = entityData.get(FOUNDER_POS);
        return new Vec3(v.x(), v.y(), v.z());
    }

    /** Emri veren Kurucu ve Saldır emrinin hedefi (sunucu). */
    @Nullable private UUID commandedBy, founderTarget;
    /** Saldır emrinde aynı hedefe atılan yumruk sayısı (5 yumruktan sonra yetenek). */
    @Nullable private UUID punchTarget;
    private int founderPunches;

    @Nullable
    public UUID commandedBy() {
        return commandedBy;
    }

    public void setCommandedBy(@Nullable UUID id) {
        commandedBy = id;
    }

    @Nullable
    public UUID founderTarget() {
        return founderTarget;
    }

    public void setFounderTarget(@Nullable UUID id) {
        founderTarget = id;
    }

    /** Bu titan, emrini veren Kurucu'ya ya da onun bedenine dokunamaz (tutma, vurma). */
    public boolean protectsCommander(@Nullable Entity e) {
        if (commandedBy == null || e == null) return false;
        if (e instanceof ShifterTitan.ShifterPart part) e = part.getParent();
        if (commandedBy.equals(e.getUUID())) return true;
        if (e instanceof ShifterTitan st && commandedBy.equals(st.getShifter())) return true;
        return e.getVehicle() instanceof ShifterTitan st && commandedBy.equals(st.getShifter()) && e.getUUID().equals(commandedBy);
    }

    /** Sunucu: emri ve hedefin yerini ayarlar (0: emir kalkar). */
    public void setFounderCommand(int cmd, @Nullable Vec3 pos) {
        if (cmd == 0) {
            commandedBy = null;
            founderTarget = null;
        }
        if (entityData.get(FOUNDER_CMD) != cmd) entityData.set(FOUNDER_CMD, cmd);
        if (pos != null && pos.distanceToSqr(founderPos()) > 0.25) {
            entityData.set(FOUNDER_POS, new org.joml.Vector3f((float) pos.x, (float) pos.y, (float) pos.z));
        }
        if (cmd != 0) {
            setFlag(RUNNING, false);
            crouchInput = false;
        }
    }

    /** Emirle kendiliğinden yürürken durulacak uzaklık. */
    private double founderStopDistance() {
        if (founderCommand() == 4) return 2.0 + getBbWidth() / 2.0; // Muhafız/Nöbet yeri
        return founderCommand() == 3 ? Math.max(6.0, 14.0 * reachScale() * 0.6) : 12.0 + getBbWidth() + visualHeight() * 0.2;
    }

    /** Gel ve Saldır: hedefe doğru kendiliğinden yürüyor mu. */
    public boolean founderWalking() {
        int cmd = founderCommand();
        if (cmd != 2 && cmd != 3 && cmd != 4) return false;
        Vec3 to = founderPos().subtract(position());
        return to.horizontalDistance() > founderStopDistance();
    }

    /** Çıkış duruşunda kamera oyuncuya kaymadan geçer (Savaş Çekici: oyuncu uzaktaki kristalde). */
    public boolean instantEject() {
        return false;
    }

    /** Ense önden kesilemez (Savaş Çekici'nin ipi her yönden kesilir). */
    protected boolean napeFrontGuard() {
        return true;
    }

    /** Önden kesme yasağının ölçüldüğü nokta (Ymir: ense titandan 80 blok önde olduğu için ensenin kendisi). */
    protected Vec3 napeGuardCenter() {
        return position();
    }

    /** Yenik düşünce binicinin durduğu yer (Savaş Çekici: kristalin içi). */
    protected Vec3 defeatedRiderPos() {
        return new Vec3(nape.getX(), nape.getY() + nape.getBbHeight() / 2.0 - 1.0, nape.getZ());
    }

    /** Çıkış duruşuna geçilemez (DAoT Zırhlı bilinç aktarımı). */
    protected boolean dismountBlocked() {
        return false;
    }

    /** Çıkış duruşuna geçerken / geri girerken (Savaş Çekici: kristale bakış). */
    protected void onDismountToggle(boolean out) {
    }

    // ---------- Vurulma tepkisi ve yere serilme (DAoT triggerHitReaction, applyHitSlow, triggerKnockback) ----------

    public int hitReaction() {
        return entityData.get(HIT_REACTION);
    }

    /** DAoT triggerHitReaction: vuranın yönüne göre sendeleme (10 tik). */
    public void triggerHitReaction(@Nullable Entity attacker, boolean forceFront, boolean forceBack) {
        if (attacker == null || level().isClientSide()) return;
        double yaw = Math.toRadians(getYRot());
        double dx = attacker.getX() - getX(), dz = attacker.getZ() - getZ();
        double dotForward = dx * -Math.sin(yaw) + dz * Math.cos(yaw);
        double dotRight = dx * Math.cos(yaw) + dz * Math.sin(yaw);
        boolean front = forceFront || !forceBack && dotForward >= 0.0;
        boolean right = dotRight < 0.0;
        entityData.set(HIT_REACTION, front && !right ? 1 : front ? 2 : !right ? 3 : 4);
        hitReactionTicks = 10;
    }

    /** DAoT applyHitSlow: bu kadar tik hız yarıya iner. */
    public void applyHitSlow(int ticks) {
        if (!level().isClientSide()) entityData.set(HIT_SLOW, Math.max(entityData.get(HIT_SLOW), ticks));
    }

    public boolean isHitSlowed() {
        return entityData.get(HIT_SLOW) > 0;
    }

    public boolean isKnocked() {
        return flag(KNOCKED);
    }

    /** DAoT isKnockedHeld: yere serildikten 3 saniye sonra kalkabilir. */
    public boolean isKnockedHeld() {
        return isKnocked() && knockedTicks >= 60;
    }

    /** DAoT triggerKnockback: titan vurana doğru dönük yere serilir; saldırısı ve tuttuğu bırakılır. */
    public void triggerKnockback(@Nullable Entity source) {
        if (level().isClientSide() || isDefeated() || source == null) return;
        knockedTicks = 0;
        setFlag(KNOCKED, true);
        double tx = source.getX() - getX(), tz = source.getZ() - getZ();
        if (tx * tx + tz * tz < 1.0E-8) {
            double r = Math.toRadians(source.getYRot());
            tx = -Math.sin(r);
            tz = Math.cos(r);
        }
        float yaw = (float) Math.toDegrees(Math.atan2(-tx, tz));
        entityData.set(KNOCKED_YAW, yaw);
        setYRot(yaw);
        yBodyRot = yaw;
        yHeadRot = yaw;
        stopAttack();
        releaseGrab();
        playSound(Titans.sound("titan.stomp"), 4.0F, 0.5F);
    }

    protected void releaseKnocked() {
        knockedTicks = 0;
        setFlag(KNOCKED, false);
    }

    /** Yere serilmişken sol tık / yetenek: 3 saniye geçtiyse kaldırır. true ise girdi başka işe yaramaz. */
    protected boolean knockedInput() {
        if (!isKnocked()) return false;
        if (isKnockedHeld()) releaseKnocked();
        return true;
    }

    /** DAoT setImpaled: dev dikene saplanmış, kıpırdayamaz. */
    public boolean isImpaled() {
        return flag(IMPALED);
    }

    public void setImpaled(boolean on) {
        setFlag(IMPALED, on);
        if (on) {
            setFlag(DISMOUNTING, false);
            setFlag(MOVING, false);
            setFlag(RUNNING, false);
            setFlag(ATTACKING, false);
            setFlag(CROUCHING, false);
        }
    }

    // ---------- Veri ----------

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        entityData.define(SHIFTER, Optional.empty());
        entityData.define(PUPPET, Optional.empty());
        entityData.define(TRANSFORM, 0);
        entityData.define(DECAY, 0);
        entityData.define(ROAR_READY, 0);
        entityData.define(CARRY_HOW, 0);
        entityData.define(FLAGS, 0);
        entityData.define(ATTACK_NUM, 0);
        entityData.define(GRABBED, -1);
        entityData.define(HIT_REACTION, 0);
        entityData.define(HIT_SLOW, 0);
        entityData.define(KNOCKED_YAW, 0.0F);
        entityData.define(FOUNDER_CMD, 0);
        entityData.define(CROSS_FLAGS, 0);
        entityData.define(CROSS_CHARGE, 0);
        entityData.define(CROSS_ANIM, 0);
        entityData.define(FOUNDER_POS, new org.joml.Vector3f());
        entityData.define(BONUS, 0);
    }

    protected boolean flag(int bit) {
        return (entityData.get(FLAGS) & bit) != 0;
    }

    protected void setFlag(int bit, boolean on) {
        int f = entityData.get(FLAGS);
        int next = on ? f | bit : f & ~bit;
        if (next != f) entityData.set(FLAGS, next);
    }

    @Nullable
    public UUID getShifter() {
        return entityData.get(SHIFTER).orElse(null);
    }

    public void setShifter(@Nullable UUID id) {
        entityData.set(SHIFTER, Optional.ofNullable(id));
    }

    public boolean isShifter(Entity e) {
        return e != null && (e.getUUID().equals(getShifter()) || isPuppet(e));
    }

    public boolean isPuppet(@Nullable Entity e) {
        UUID id = entityData.get(PUPPET).orElse(null);
        return id != null && e != null && id.equals(e.getUUID());
    }

    public int transformTicks() {
        return entityData.get(TRANSFORM);
    }

    public void setTransformTicks(int ticks) {
        entityData.set(TRANSFORM, ticks);
    }

    public boolean isTransforming() {
        return transformTicks() > 0;
    }

    public boolean isDismounting() {
        return flag(DISMOUNTING);
    }

    public boolean isTitanAttacking() {
        return flag(ATTACKING);
    }

    public int attackNumber() {
        return entityData.get(ATTACK_NUM);
    }

    /** Yetenek saldırısını başlatır (DAoT setAttackNumber + setTitanAttacking). */
    protected void startAbilityAttack(int num) {
        attackAnimTicks = 0;
        hitThisSwing.clear();
        entityData.set(ATTACK_NUM, num);
        setFlag(ATTACKING, true);
    }

    protected void endAbilityAttack() {
        setFlag(ATTACKING, false);
        entityData.set(ATTACK_NUM, 0);
        hitThisSwing.clear();
    }

    public boolean isGrabbing() {
        return entityData.get(GRABBED) != -1;
    }

    @Nullable
    public Entity grabbed() {
        int id = entityData.get(GRABBED);
        return id == -1 ? null : level().getEntity(id);
    }

    public boolean isGrabbed(Entity e) {
        return e != null && entityData.get(GRABBED) == e.getId();
    }

    /** Bırakılırken inmesine izin verilir (ShifterEvents). */
    public boolean releasingGrab() {
        return releasingGrab;
    }

    public boolean isMoving() {
        return flag(MOVING);
    }

    public boolean isTitanCrouching() {
        return flag(CROUCHING);
    }

    public boolean isDefeated() {
        return flag(DEFEATED);
    }

    public boolean isIncapacitated() {
        return flag(INCAPACITATED);
    }

    public boolean isTitanFalling() {
        return flag(FALLING);
    }

    public boolean isTitanJumping() {
        return flag(JUMPING) || clientInJumpArc;
    }

    public boolean isRunning() {
        return flag(RUNNING);
    }

    public boolean isLowStamina() {
        return flag(LOW_STAMINA);
    }

    public boolean isBlinded() {
        return flag(BLINDED);
    }

    /** İnmeye izin: çıkış duruşunda (etkisizken değil) ya da yenik düşünce. */
    public boolean dismountAllowed() {
        return isDefeated() || (isDismounting() && !isIncapacitated());
    }

    // ---------- Binme ----------

    @Nullable
    @Override
    public LivingEntity getControllingPassenger() {
        UUID id = getShifter();
        if (id == null) return null;
        for (Entity p : getPassengers()) {
            if (p instanceof Player player && (player.getUUID().equals(id) || isPuppet(player))) return player;
        }
        // Köylü titanı Kurucu'yu taşırken (Koru/Omuz) yönü Kurucu verir
        if (founderCommand() == 5) {
            for (Entity p : getPassengers()) {
                if (p instanceof Player player && isCarried(player)) return player;
            }
        }
        return null;
    }

    public int carryHow() {
        return entityData.get(CARRY_HOW);
    }

    public void setCarryHow(int how) {
        entityData.set(CARRY_HOW, how);
    }

    /** Elinde ya da omzunda taşıdığı (Kurucu). */
    public boolean isCarried(Entity e) {
        return carryHow() != 0 && e.getVehicle() == this && !isShifter(e) && !isPuppet(e) && !isGrabbed(e);
    }

    /** Kurucu'yu eline ya da omzuna alır (emir). */
    public boolean carry(ServerPlayer p, int how) {
        if (level().isClientSide() || isDefeated()) return false;
        if (how == 1 && isGrabbing()) releaseGrab();
        if (p.getVehicle() != null) p.stopRiding();
        setCarryHow(how);
        grabMount = true;
        boolean ok;
        try {
            ok = p.startRiding(this, true);
        } finally {
            grabMount = false;
        }
        if (!ok) setCarryHow(0);
        return ok;
    }

    /** Taşıma yeri: elde tutma kemiği ya da sol omuz (Çene: sırtı). */
    private Vec3 carrySpot(int how) {
        if (this instanceof JawTitan) return world(eyeModel()).add(0.0, 1.2, 0.0);
        if (how == 1) return mouthPos().add(0.0, 0.3, 0.0);
        Vec3 eye = eyeModel();
        return world(new Vec3(visualHeight() * 0.12, eye.y - visualHeight() * 0.1, eye.z * 0.3));
    }

    @Override
    protected boolean canAddPassenger(Entity passenger) {
        if (grabMount) return passenger != this && getPassengers().size() < 3;
        return getPassengers().isEmpty() && passenger instanceof Player && isShifter(passenger);
    }

    @Override
    protected void positionRider(Entity passenger, Entity.MoveFunction move) {
        if (!hasPassenger(passenger)) return;
        if (isCarried(passenger)) {
            Vec3 at = carrySpot(carryHow());
            move.accept(passenger, at.x, at.y, at.z);
            return;
        }
        if (!isShifter(passenger)) {
            // Ağızda tutulan (DAoT snapGrabbedToBone)
            Vec3 mouth = mouthPos();
            move.accept(passenger, mouth.x, mouth.y - passenger.getBbHeight() / 2.0, mouth.z);
            return;
        }
        if (isDefeated()) {
            // Yenik düşünce enseye yapışık kalır
            Vec3 at = defeatedRiderPos();
            move.accept(passenger, at.x, at.y, at.z);
            return;
        }
        boolean out = isDismounting();
        Vec3 napeSpot = out ? dismountRiderPos(passenger) : null;
        if (napeSpot != null) {
            move.accept(passenger, napeSpot.x, napeSpot.y, napeSpot.z);
            return;
        }
        double yaw = Math.toRadians(getYRot());
        double fwd = riderForward(out);
        move.accept(passenger, getX() - Math.sin(yaw) * fwd, getY() + riderHeight(out), getZ() + Math.cos(yaw) * fwd);
    }

    @Override
    public Vec3 getDismountLocationForPassenger(LivingEntity passenger) {
        if (isDefeated() || !isShifter(passenger)) return passenger.position();
        return super.getDismountLocationForPassenger(passenger);
    }

    /** Ağzın yeri: istemcide modelden (taze ise), yoksa modeldeki sabit yer. */
    public Vec3 mouthPos() {
        if (level().isClientSide() && clientMouth != null && level().getGameTime() - clientMouthTime < 5L) return clientMouth;
        return world(mouthModel());
    }

    public void setClientMouth(Vec3 pos) {
        if (pos.distanceToSqr(position()) > (visualHeight() + 6.0) * (visualHeight() + 6.0)) return;
        clientMouth = pos;
        clientMouthTime = level().getGameTime();
    }

    /**
     * Titanla hedef arasında blok var mı? Titanın göğsünden, başından ve hedefe bakan kenarından hedefin başına,
     * ortasına ve ayaklarına bakılır; hepsi bir bloğa çarpıyorsa yol kapalıdır (duvar arkası, kapalı kutu).
     */
    public boolean clearPath(Entity target) {
        if (target == null) return false;
        if (target.getBoundingBox().intersects(getBoundingBox())) return true;
        Vec3 dir = new Vec3(target.getX() - getX(), 0.0, target.getZ() - getZ());
        dir = dir.lengthSqr() < 1.0E-4 ? Vec3.ZERO : dir.normalize();
        double h = getBbHeight();
        Vec3 base = position();
        Vec3[] from = {
                base.add(0.0, h * 0.6, 0.0),
                base.add(0.0, h * 0.9, 0.0),
                base.add(dir.scale(getBbWidth() * 0.45)).add(0.0, h * 0.6, 0.0),
                base.add(dir.scale(getBbWidth() * 0.45)).add(0.0, Math.min(h * 0.3, 2.0), 0.0)};
        AABB tb = target.getBoundingBox();
        Vec3[] to = {
                new Vec3(target.getX(), tb.maxY - 0.1, target.getZ()),
                tb.getCenter(),
                new Vec3(target.getX(), tb.minY + 0.2, target.getZ())};
        for (Vec3 a : from) {
            for (Vec3 b : to) {
                if (level().clip(new net.minecraft.world.level.ClipContext(a, b, net.minecraft.world.level.ClipContext.Block.COLLIDER,
                        net.minecraft.world.level.ClipContext.Fluid.NONE, this)).getType() == net.minecraft.world.phys.HitResult.Type.MISS) return true;
            }
        }
        return false;
    }

    /** DAoT grabEntity: varlığı ağzına alır (titana yolcu olarak biner, ağzın yerinde durur). */
    protected boolean grab(Entity target) {
        markAggro();
        if (level().isClientSide() || isGrabbing() || target == this || target.getVehicle() == this) return false;
        if (!clearPath(target)) return false; // duvar arkasındakini tutamaz, önce kırması gerekir
        if (protectsCommander(target)) return false; // emri veren Kurucu tutulmaz
        if (carryHow() == 1) return false; // eli Kurucu'yu taşıyor
        target.stopRiding();
        grabMount = true;
        boolean ok;
        try {
            ok = target.startRiding(this, true);
        } finally {
            grabMount = false;
        }
        if (!ok) return false;
        entityData.set(GRABBED, target.getId());
        target.setDeltaMovement(Vec3.ZERO);
        if (target instanceof net.minecraft.world.entity.Mob mob) {
            grabbedHadNoAi = mob.isNoAi();
            mob.setNoAi(true);
        }
        return true;
    }

    /** DAoT releaseGrabbedEntity. */
    public void releaseGrab() {
        if (level().isClientSide() || !isGrabbing()) return;
        Entity e = grabbed();
        entityData.set(GRABBED, -1);
        if (e == null) return;
        if (e.getVehicle() == this) {
            releasingGrab = true;
            try {
                e.stopRiding();
            } finally {
                releasingGrab = false;
            }
        }
        if (e instanceof net.minecraft.world.entity.Mob mob && !grabbedHadNoAi) mob.setNoAi(false);
    }

    /** Tutulanı bedenden indirir ama tutmayı bırakmaz (DAoT yeme: elden ağza düşer). */
    protected void dropGrabbedKeepHold(Entity e) {
        if (e.getVehicle() != this) return;
        releasingGrab = true;
        keepGrabOnDismount = true;
        try {
            e.stopRiding();
        } finally {
            releasingGrab = false;
            keepGrabOnDismount = false;
        }
    }

    /** Dönüşüm bittiğinde: oyuncu titana girer, DAoT onPlayerShift (patlama, can barı). */
    public void enter(ServerPlayer player) {
        setShifter(player.getUUID());
        despawnAt = -1L;
        player.stopRiding();
        player.startRiding(this, true);
        ShifterMarks.entered(player, this);
        ShifterSteam.shifterSpawn(this, player);
        player.setInvisible(true);
        boolean stealth = ShifterStamina.stealth(player);
        if (bossBar != null) bossBar.removeAllPlayers();
        // DAoT: can barında sadece titanın adı yazar (kimin olduğu görünmez)
        bossBar = new ServerBossEvent(Component.literal(titanName()), BossEvent.BossBarColor.RED, BossEvent.BossBarOverlay.PROGRESS);
        bossBar.setProgress(getHealth() / getMaxHealth());
        if (!stealth) shiftExplosion(player);
        else stealthShockwave(player);
    }

    /** Gizli dönüşüm: patlama yok; 5 blok içindeki tüm canlılara 15 hasar ve hafif savrulma. */
    private void stealthShockwave(ServerPlayer player) {
        if (!(level() instanceof ServerLevel sl)) return;
        AABB area = getBoundingBox().inflate(5.0);
        for (Entity e : sl.getEntities(this, area)) {
            if (e == player || e instanceof PartEntity<?> || e.getVehicle() == this) continue;
            if (!(e instanceof LivingEntity living) || !living.isAlive()) continue;
            Vec3 to = new Vec3(e.getX() - getX(), 0.0, e.getZ() - getZ());
            Vec3 push = to.lengthSqr() < 1.0E-4 ? Vec3.ZERO : to.normalize().scale(0.6);
            if (e instanceof PureTitan pure) {
                pure.napeKill(this);
            } else {
                living.hurt(damageSources().mobAttack(this), 15.0F);
                living.setDeltaMovement(living.getDeltaMovement().add(push.x, 0.3, push.z));
                living.hurtMarked = true;
            }
        }
    }

    /** Dönüşüm patlamasından korunanlar (oyuncu ve köylü) -> korumanın bittiği oyun zamanı. */
    static final Map<UUID, Long> BLAST_SAFE = new HashMap<>();

    /** Patlama, savrulma ve düşüş oyuncuyu ve köylüyü öldüremez (3 saniye boyunca can en az 1'de kalır). */
    public static boolean blastSafe(net.minecraft.world.entity.LivingEntity e) {
        Long until = BLAST_SAFE.get(e.getUUID());
        if (until == null) return false;
        if (e.level().getGameTime() > until) {
            BLAST_SAFE.remove(e.getUUID());
            return false;
        }
        return true;
    }

    /** DAoT: dönüşüm patlaması (gizlilikte yok). Blok kırma mobGriefing kuralına bağlı. */
    private void shiftExplosion(ServerPlayer player) {
        if (!(level() instanceof ServerLevel sl)) return;
        Titans.distantShiftSound(sl, getX(), getY() + 3.0, getZ());
        double cx = getX(), cy = getY() + 3.0, cz = getZ();
        long safeUntil = sl.getGameTime() + 60;
        BLAST_SAFE.values().removeIf(t -> t < sl.getGameTime());
        for (LivingEntity e : sl.getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(40.0))) {
            if (e != player && (e instanceof Player || Titans.isVillagerLike(e))) BLAST_SAFE.put(e.getUUID(), safeUntil);
        }
        boolean griefing = switch (KbConfig.blastMode()) {
            case HER_ZAMAN -> true;
            case ASLA -> false;
            default -> sl.getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING);
        };
        Level.ExplosionInteraction how = griefing ? Level.ExplosionInteraction.TNT : Level.ExplosionInteraction.NONE;
        float scale = KbConfig.f(KbConfig.SHIFT_BLAST);
        if (scale <= 0.0F) griefing = false;
        if (griefing) flingShiftExplosionDebris(sl, cx, cy, cz);
        if (scale > 0.0F) {
            sl.explode(this, cx, cy, cz, 24.0F * scale, false, how);
            sl.explode(this, cx, cy + 8.0, cz, 16.0F * scale, false, how);
            sl.explode(this, cx, cy + 15.0, cz, 12.0F * scale, false, how);
        }
        if (griefing) {
            // Çevrede yangınlar
            for (int dx = -16; dx <= 16; dx++) {
                for (int dz = -16; dz <= 16; dz++) {
                    double d = Math.sqrt(dx * dx + dz * dz);
                    if (d > 16.0 || d <= 2.0 || random.nextFloat() >= 0.3F) continue;
                    BlockPos base = BlockPos.containing(cx + dx, getY(), cz + dz);
                    for (int y = 0; y <= 5; y++) {
                        BlockPos at = base.above(y);
                        if (sl.getBlockState(at).isAir() && sl.getBlockState(at.below()).isSolidRender(sl, at.below())) {
                            sl.setBlock(at, Blocks.FIRE.defaultBlockState(), 3);
                            break;
                        }
                    }
                }
            }
        }
        for (Entity e : sl.getEntities(this, getBoundingBox().inflate(20.0))) {
            if (e == player || e instanceof ShifterTitan || e instanceof PartEntity<?> || e.getVehicle() instanceof ShifterTitan) continue;
            Vec3 to = e.position().subtract(position());
            double dist = to.length();
            if (dist <= 0.0 || dist >= 20.0) continue;
            // DAoT: dönüşüm patlaması 20 blok içindeki saf titanları öldürür
            if (e instanceof PureTitan pure) {
                pure.napeKill(this);
                continue;
            }
            double k = (20.0 - dist) / 20.0;
            if (e instanceof LivingEntity living) {
                float dmg = (float) (15.0 * k);
                if (e instanceof Player) dmg *= 0.3F;
                living.hurt(damageSources().explosion(this, this), dmg); // oyuncuya yazılmaz (MCA)
                if (dist < 12.0 && !(e instanceof Player) && !Titans.isVillagerLike(e)) living.setSecondsOnFire(5);
            }
            e.setDeltaMovement(e.getDeltaMovement().add(to.normalize().scale(k * 4.0).add(0.0, k * 1.5, 0.0)));
            e.hurtMarked = true;
        }
    }

    @Override
    protected void removePassenger(Entity passenger) {
        super.removePassenger(passenger);
        if (level().isClientSide()) return;
        if (isGrabbed(passenger)) {
            if (keepGrabOnDismount) return;
            // Ağızdaki çıktı (bırakıldı, öldü ya da ışınlandı)
            entityData.set(GRABBED, -1);
            if (passenger instanceof net.minecraft.world.entity.Mob mob && !grabbedHadNoAi) mob.setNoAi(false);
            return;
        }
        if (passenger instanceof ServerPlayer pp && isPuppet(pp)) {
            // Kukla çıktı: köylü içeride kalır, yapay zekâ devralır
            entityData.set(PUPPET, Optional.empty());
            pp.setInvisible(false);
            pp.fallDistance = 0.0F;
            pp.addTag(FALL_IMMUNE_TAG);
            return;
        }
        if (!(passenger instanceof ServerPlayer p) || !isShifter(p)) return;
        if (isVillagerTitan()) return;
        // Başka bir titanı kontrol etmeye gitti: beden boş bekler, tamamen inmiş sayılmaz
        if (p.getUUID().equals(awayRider)) return;
        releaseGrab();
        // Tamamen indi: beden boş kalır, 60 saniyede buharlaşır
        ShifterMarks.fullyDismounted(p, this);
        ShifterSteam.fullDismount(this, p);
        onFullDismount();
        p.setInvisible(false);
        p.fallDistance = 0.0F;
        p.addTag(FALL_IMMUNE_TAG);
        setShifter(null);
        setFlag(DISMOUNTING, isDefeated());
        setFlag(INCAPACITATED, false);
        setFlag(MOVING, false);
        setFlag(ATTACKING, false);
        despawnAt = level().getGameTime() + despawnTicks();
        if (bossBar != null) {
            bossBar.removeAllPlayers();
            bossBar = null;
        }
        playSound(Titans.sound("shifter.steam_poof"), 2.0F, 1.0F);
        ((ServerLevel) level()).sendParticles(ParticleTypes.CLOUD, p.getX(), p.getY() + 1.0, p.getZ(), 30, 0.4, 0.6, 0.4, 0.03);
    }

    /** X tuşu titan halindeyken: çıkış duruşu / geri girme (DAoT startDismounting / cancelDismounting). */
    public void toggleDismount(ServerPlayer p) {
        if (!isShifter(p) || isDefeated() || isIncapacitated() || isTransforming() || isImpaled() || isKnocked() || dismountBlocked() || dismountToggleCooldown > 0) return;
        if (founderLocked()) {
            p.displayClientMessage(Component.literal("§6✦ Kurucu'nun emri altındasın, titandan çıkamazsın."), true);
            return;
        }
        dismountToggleCooldown = 20;
        boolean out = !isDismounting();
        if (out) {
            releaseGrab();
            ShifterSteam.dismountStart(this, nape.position());
        }
        setFlag(DISMOUNTING, out);
        setFlag(MOVING, false);
        setFlag(ATTACKING, false);
        setFlag(CROUCHING, false);
        attackAnimTicks = 0;
        p.setInvisible(!out);
        onDismountToggle(out);
        // DAoT startDismounting / cancelDismounting: ensede büyük damlayaprak sesi
        double yaw = Math.toRadians(getYRot());
        level().playSound(null, getX() - Math.sin(yaw) * 1.5, getY() + 12.5, getZ() + Math.cos(yaw) * 1.5,
                SoundEvents.BIG_DRIPLEAF_TILT_UP, SoundSource.BLOCKS, 1.0F, 1.0F);
    }

    // ---------- Sürüş (istemcide oyuncu, DAoT hızları) ----------

    @Override
    protected Vec3 getRiddenInput(Player player, Vec3 travel) {
        if (isTransforming() || isDismounting() || isDefeated() || isSliding() || isImpaled() || isKnocked() || riddenInputBlocked()) return Vec3.ZERO;
        if (founderLocked()) return founderWalking() ? new Vec3(0.0, 0.0, 1.0) : Vec3.ZERO;
        if (crossFlag(CROSS_SHIELD)) return Vec3.ZERO;
        float forward = player.zza, strafe = player.xxa * strafeScale();
        if (forward == 0.0F && strafe == 0.0F) return Vec3.ZERO;
        if (crossFlag(CROSS_BREACH) && isRunning()) {
            // Başka gücün Zırhlı hücumu: Zırhlı'daki gibi hızlandıkça dönmek zorlaşır (14 -> 3,5 derece)
            double cam = Math.toRadians(player.getYRot());
            double wx = strafe * Math.cos(cam) - forward * Math.sin(cam);
            double wz = forward * Math.cos(cam) + strafe * Math.sin(cam);
            double mag = Math.min(1.0, Math.sqrt(forward * forward + strafe * strafe));
            float desired = (float) Math.toDegrees(Math.atan2(-wx, wz));
            if (Float.isNaN(crossHeadingYaw)) crossHeadingYaw = getYRot();
            float maxTurn = (float) (14.0 - 10.5 * Math.min(1.0, crossCharge() / 200.0));
            crossHeadingYaw = Mth.wrapDegrees(crossHeadingYaw + Mth.clamp(Mth.wrapDegrees(desired - crossHeadingYaw), -maxTurn, maxTurn));
            double head = Math.toRadians(crossHeadingYaw), t = Math.toRadians(getYRot());
            double dx = -Math.sin(head), dz = Math.cos(head);
            return new Vec3((dx * Math.cos(t) + dz * Math.sin(t)) * mag, 0.0, (-dx * Math.sin(t) + dz * Math.cos(t)) * mag);
        }
        crossHeadingYaw = Float.NaN;
        // Kameraya göre yön, titanın kendi yönüne çevrilir
        float rel = (float) Math.toRadians(player.getYRot() - getYRot());
        float sin = Mth.sin(rel), cos = Mth.cos(rel);
        return new Vec3(strafe * cos - forward * sin, 0.0, strafe * sin + forward * cos);
    }

    @Override
    protected float getRiddenSpeed(Player player) {
        boolean run = isRunning() && !isTitanCrouching() && !(isTitanAttacking() && fullBodyAttack(attackNumber()));
        if (founderLocked()) run = founderPos().subtract(position()).horizontalDistance() > 40.0 && runSpeed() > walkSpeed();
        double target = isTitanCrouching() ? walkSpeed() * 0.5 : run ? runSpeed() * (bonus(B_CENE) ? 1.1 : 1.0) : walkSpeed();
        if (run && crossFlag(CROSS_BREACH)) target = target * (1.0 + 0.5 * Math.min(1.0, crossCharge() / 200.0));
        double step = speedLerp();
        currentSpeed = currentSpeed < target ? Math.min(currentSpeed + step, target) : Math.max(currentSpeed - step, target);
        double speed = currentSpeed;
        if (isBlinded()) speed *= 2.0 / 3.0;
        return (float) speed;
    }

    @Override
    protected void tickRidden(Player player, Vec3 input) {
        super.tickRidden(player, input);
        if (isTransforming() || isDismounting() || isDefeated() || isSliding()) return;
        if (isKnocked()) {
            float yaw = entityData.get(KNOCKED_YAW);
            setYRot(yaw);
            yBodyRot = yaw;
            yHeadRot = yaw;
            return;
        }
        if (founderLocked()) {
            // Kurucu emri: titan hedefe döner (Dur'da olduğu yönde kalır)
            Vec3 to = founderPos().subtract(position());
            if (founderCommand() != 1 && to.horizontalDistanceSqr() > 1.0) {
                float target = (float) (Math.atan2(-to.x, to.z) * Mth.RAD_TO_DEG);
                float yaw = getYRot() + 0.25F * Mth.wrapDegrees(target - getYRot());
                setYRot(yaw);
                yBodyRot = yaw;
                yHeadRot = yaw;
            }
            return;
        }
        if (steerRidden(player)) return;
        // Titan gittiği yöne döner
        Vec3 move = getDeltaMovement();
        if (move.horizontalDistanceSqr() > 1.0E-4) {
            float target = (float) (Math.atan2(-move.x, move.z) * Mth.RAD_TO_DEG);
            float yaw = getYRot() + 0.25F * Mth.wrapDegrees(target - getYRot());
            setYRot(yaw);
            yBodyRot = yaw;
            yHeadRot = yaw;
        }
    }

    @Override
    protected float tickHeadTurn(float bodyRot, float headTurn) {
        if (getControllingPassenger() != null) {
            yBodyRot = getYRot();
            yHeadRot = getYRot();
            return headTurn;
        }
        return super.tickHeadTurn(bodyRot, headTurn);
    }

    /** Zıplama: istemcide hemen (fizik), sunucuda paketle (ses, animasyon). */
    public void triggerJump(Player player) {
        if (!onGround() || isTransforming() || isDismounting() || isDefeated() || isIncapacitated() || isTitanFalling()
                || jumpAnimTicks > 0 || jumpCooldown > 0 || clientInJumpArc || jumpBlocked() || isImpaled() || isKnocked() || founderLocked()) return;
        double dirX = 0.0, dirZ = 0.0;
        float forward = player.zza, strafe = player.xxa;
        if (Math.abs(forward) > 0.01F || Math.abs(strafe) > 0.01F) {
            float yaw = player.getYRot() * Mth.DEG_TO_RAD;
            double hx = strafe * Mth.cos(yaw) - forward * Mth.sin(yaw);
            double hz = forward * Mth.cos(yaw) + strafe * Mth.sin(yaw);
            double len = Math.sqrt(hx * hx + hz * hz);
            if (len > 0.001) {
                dirX = hx / len;
                dirZ = hz / len;
            }
        }
        startJumpArc(dirX, dirZ);
    }

    /** DAoT forceStartJumpArc: yerde olmasa da zıplama yayını başlatır (atılma, duvardan zıplama). */
    protected void startJumpArc(double dirX, double dirZ) {
        jumpDirX = dirX;
        jumpDirZ = dirZ;
        jumpAnimTicks = 10;
        jumpLaunched = false;
        jumpApplied = false;
        jumpToFallTicks = 12;
        if (level().isClientSide()) clientInJumpArc = true;
        else setFlag(JUMPING, true);
    }

    /** Zıplama yayında mı (fırlamadan önceki çömelme dahil). */
    public boolean inJumpArc() {
        return jumpAnimTicks > 0 || clientInJumpArc || flag(JUMPING);
    }

    @Override
    public void travel(Vec3 travel) {
        // Köylü titanı (içinde kimse yokken): yapay zekânın hızıyla ileri yürür
        if (!level().isClientSide() && isVillagerTitan() && getControllingPassenger() == null) {
            if (aiActive() && aiSpeed > 0.0) {
                setSpeed((float) aiSpeed);
                travel = new Vec3(0.0, travel.y, aiBack ? -0.6 : 1.0);
            } else {
                travel = new Vec3(0.0, travel.y, 0.0);
            }
        }
        if (holdInPlace()) {
            // Duvara tutunmuş: yerinde kalır, binicinin baktığı yöne döner (DAoT travel, latched)
            if (getControllingPassenger() instanceof Player rider) {
                setYRot(rider.getYRot());
                yBodyRot = rider.getYRot();
                yHeadRot = rider.getYHeadRot();
            }
            setDeltaMovement(Vec3.ZERO);
            return;
        }
        boolean jumpArc = jumpAnimTicks > 0 || (clientInJumpArc || flag(JUMPING)) && !onGround();
        if (jumpArc) {
            if (jumpLaunched && !jumpApplied) {
                setDeltaMovement(jumpVelX, jumpVelY, jumpVelZ);
                jumpApplied = true;
            }
            if (jumpLaunched && getControllingPassenger() instanceof Player rider) {
                // Havada hafif yön kontrolü
                float forward = rider.zza, strafe = rider.xxa;
                if (Math.abs(forward) > 0.01F || Math.abs(strafe) > 0.01F) {
                    float yaw = rider.getYRot() * Mth.DEG_TO_RAD;
                    double ax = strafe * Mth.cos(yaw) - forward * Mth.sin(yaw);
                    double az = forward * Mth.cos(yaw) + strafe * Mth.sin(yaw);
                    double len = Math.sqrt(ax * ax + az * az);
                    if (len > 0.001) {
                        Vec3 v = getDeltaMovement();
                        setDeltaMovement(v.x + ax / len * 0.04, v.y, v.z + az / len * 0.04);
                    }
                }
            }
            double gravity = getAttributeValue(ForgeMod.ENTITY_GRAVITY.get());
            Vec3 v = getDeltaMovement();
            setDeltaMovement(v.x * 0.91, (v.y - gravity) * 0.98, v.z * 0.91);
            move(net.minecraft.world.entity.MoverType.SELF, getDeltaMovement());
            return;
        }
        jumpApplied = false;
        super.travel(travel);
    }

    // ---------- Saldırı ----------

    /** Sol tık: DAoT kombo (1-2-3...). */
    public void triggerAttack() {
        if (knockedInput()) return;
        if (isDefeated() || isIncapacitated() || isTransforming() || isDismounting() || attackCooldown > 0) return;
        // DAoT: ağzında/elinde biri varken sol tık kombo başlatmaz; Shift + sol tık yer
        if (isGrabbing()) {
            if (crouchHeld()) eatHeld();
            return;
        }
        int next = nextComboAttack();
        beginAttack(next, attackTicks(next));
    }

    /** Tutulanı yeme (Shift + sol tık): Çene ve Savaş Çekici'nin kristal pençesi. */
    protected void eatHeld() {
    }

    /** Kombodaki sıradaki vuruş (1, 2, ...). */
    protected int nextComboAttack() {
        int next = lastCombo >= comboCount() ? 1 : lastCombo + 1;
        lastCombo = next;
        return next;
    }

    /** Zamanlaması titan tarafından yürütülen bir saldırı başlatır (vuruş anı attackEffectTick). */
    protected void beginAttack(int num, int ticks) {
        markAggro();
        entityData.set(ATTACK_NUM, num);
        setFlag(ATTACKING, true);
        attackAnimTicks = ticks;
        attackCooldown = ticks;
        attackEffectTimer = 0;
        attackEffectDone = false;
        hitThisSwing.clear();
    }

    /** Süren saldırının başlangıcından beri geçen tik (vuruş anına kadar sayar). */
    protected int attackElapsed() {
        return attackEffectTimer;
    }

    protected boolean attackOnCooldown() {
        return attackCooldown > 0;
    }

    /** Süren saldırıyı bitirir (DAoT cancelProtect vb.). */
    protected void stopAttack() {
        setFlag(ATTACKING, false);
        entityData.set(ATTACK_NUM, 0);
        attackAnimTicks = 0;
        attackCooldown = 0;
        attackEffectDone = true;
        hitThisSwing.clear();
    }

    private void tickAttack() {
        if (attackCooldown > 0) attackCooldown--;
        // Yeteneklerin zamanlamasını titanın kendisi yürütür
        if (isTitanAttacking() && isAbilityAttack(attackNumber())) return;
        if (attackAnimTicks > 0 && --attackAnimTicks <= 0) {
            setFlag(ATTACKING, false);
            hitThisSwing.clear();
        }
        if (!isTitanAttacking()) return;
        int num = attackNumber();
        if (continuousDamage()) applyAttackDamage(hitThisSwing);
        if (attackEffectDone) return;
        attackEffectTimer++;
        int effect = attackEffectTick(num);
        int swingStart = Math.max(1, effect - 4);
        if ((num == 1 || num == 2) && attackEffectTimer >= swingStart && effect > swingStart) {
            destroyBlocksAlongSwing(Math.min(1.0F, (float) (attackEffectTimer - swingStart) / (effect - swingStart)));
        }
        if (attackEffectTimer >= effect) {
            attackImpact(num);
            attackEffectDone = true;
        }
    }

    /** DAoT dealAttackDamage (+ 3. vuruşta performGroundsmash): saldırının vuruş anı. */
    protected void attackImpact(int num) {
        playAttackImpactSound();
        if (!continuousDamage()) applyAttackDamage(hitThisSwing);
        drainStamina(attackStamina(num));
        if (num == 3) groundSmash();
    }

    /** DAoT drainAttackStamina: vuruş 5, yetenek 15 dayanıklılık. */
    protected float attackStamina(int num) {
        return isAbilityAttack(num) ? KbConfig.f(KbConfig.ST_ABILITY) : KbConfig.f(KbConfig.ST_HIT);
    }

    /** Silahlı duruş (DAoT isArmed: Saldırı titanında sağ tık basılı). */
    public boolean isArmed() {
        return false;
    }

    /** Kolları sertleşmiş (DAoT isArmsHardened). */
    public boolean isArmsHardened() {
        return false;
    }

    /** DAoT checkArmedBlock: hedef silahlı duruşta ve yüzü saldırana dönükse vuruş yarıya iner. */
    protected boolean armedBlock(LivingEntity target) {
        if (!(target instanceof ShifterTitan t) || !t.isGuarding() || t.guardBroken > 0) return false;
        double yaw = Math.toRadians(t.getYRot());
        Vec3 facing = new Vec3(-Math.sin(yaw), 0.0, Math.cos(yaw));
        Vec3 toAttacker = new Vec3(getX() - t.getX(), 0.0, getZ() - t.getZ()).normalize();
        if (toAttacker.dot(facing) <= 0.0) return false;
        // Gard kırma: 3 saniye içinde 3. engellenen vuruş gardı kırar ve tam hasar verir
        return !t.guardHit(this);
    }

    /** Gard kırma: engellenen vuruş sayısı, sayım penceresi ve kırık gardın kalan süresi (tik). */
    private int guardHits, guardWindow, guardBroken;
    public static final int GUARD_WINDOW = 60, GUARD_BREAK_HITS = 3, GUARD_BROKEN_TICKS = 60;

    /** Önden gelen vuruşu yarıya indiren duruş: silahlı duruş (sağ tık) ya da korunma. */
    public boolean isGuarding() {
        return isArmed();
    }

    public boolean isGuardBroken() {
        return guardBroken > 0;
    }

    /** Engellenen bir vuruş sayar; gard kırıldıysa true. */
    private boolean guardHit(ShifterTitan attacker) {
        if (guardWindow <= 0) guardHits = 0;
        guardWindow = GUARD_WINDOW;
        if (++guardHits < GUARD_BREAK_HITS) return false;
        guardHits = 0;
        guardWindow = 0;
        guardBroken = GUARD_BROKEN_TICKS;
        onGuardBroken();
        triggerHitReaction(attacker, true, false);
        applyHitSlow(40);
        if (level() instanceof ServerLevel sl) {
            double y = getY() + getBbHeight() * 0.6;
            sl.sendParticles(new net.minecraft.core.particles.BlockParticleOption(net.minecraft.core.particles.ParticleTypes.BLOCK,
                    KesifBirligi.HARDENED_CRYSTAL_BLOCK.get().defaultBlockState()), getX(), y, getZ(), 40, getBbWidth() * 0.4, getBbHeight() * 0.2,
                    getBbWidth() * 0.4, 0.2);
            sl.playSound(null, getX(), y, getZ(), SoundEvents.SHIELD_BREAK, SoundSource.HOSTILE, 4.0F, 0.6F);
            sl.playSound(null, getX(), y, getZ(), SoundEvents.GLASS_BREAK, SoundSource.HOSTILE, 4.0F, 0.6F);
        }
        if (getControllingPassenger() instanceof ServerPlayer rider && isShifter(rider)) {
            rider.displayClientMessage(Component.literal("§c§l✖ Gardın kırıldı! §73 saniye blok yapamazsın."), true);
        }
        return true;
    }

    /** Gard kırılınca korunma duruşu düşer (silahlı duruşu olan bedenler kapatır). */
    protected void onGuardBroken() {
    }

    /** DAoT setPendingKnockback: 8 tick boyunca sönen kayma, bu sırada yön kilitli. */
    public void setPendingKnockback(Vec3 knockback) {
        slideVelocity = knockback;
        slideTicks = 8;
        lockedYaw = getYRot();
        setFlag(SLIDING, true);
    }

    public boolean isSliding() {
        return flag(SLIDING);
    }

    private void tickSlide() {
        if (slideTicks <= 0 || slideVelocity == null || !(level() instanceof ServerLevel sl)) return;
        float progress = slideTicks / 8.0F;
        Vec3 frame = slideVelocity.scale(progress * progress * 0.35);
        setDeltaMovement(frame.x, getDeltaMovement().y, frame.z);
        hurtMarked = true;
        if (getControllingPassenger() instanceof ServerPlayer sp) sp.hurtMarked = true;
        if (!Float.isNaN(lockedYaw)) {
            setYRot(lockedYaw);
            yBodyRot = lockedYaw;
            yHeadRot = lockedYaw;
        }
        if (onGround()) {
            BlockState ground = sl.getBlockState(blockPosition().below());
            if (!ground.isAir()) sl.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, ground), getX(), getY() + 0.2, getZ(), 8, 1.5, 0.3, 1.5, 0.1);
        }
        if (--slideTicks <= 0) {
            setDeltaMovement(0.0, getDeltaMovement().y, 0.0);
            hurtMarked = true;
            slideVelocity = null;
            lockedYaw = Float.NaN;
            setFlag(SLIDING, false);
        }
    }

    protected void drainStamina(float amount) {
        if (isVillagerTitan()) {
            // Köylü titanı (kukla dahil): "Kendi iner" açıkken yetenekler köylünün dayanıklılığından düşer
            if (getServer() != null && getShifter() != null && KoyluTitan.settings(getServer(), getShifter()).autoRevert) {
                villagerStamina = Math.max(0.0F, villagerStamina - amount);
            }
            return;
        }
        if (getControllingPassenger() instanceof ServerPlayer sp) ShifterStamina.set(sp, ShifterStamina.get(sp) - amount);
    }

    /** DAoT playImpactCrashSound: atılma, geri tekme, kazma çarpma sesi. */
    protected void impactCrashSound() {
        level().playSound(null, getX(), getY(), getZ(), Titans.sound("shifter.impact"), SoundSource.HOSTILE, 3.0F,
                0.85F + random.nextFloat() * 0.2F);
    }

    /** DAoT broadcastImpactShake: yakındakilerin ekranı sarsılır. */
    protected void impactShake(float intensity) {
        if (!(level() instanceof ServerLevel sl)) return;
        for (ServerPlayer p : sl.players()) {
            double d = p.distanceTo(this);
            if (d > 64.0) continue;
            float falloff = (float) (1.0 - d / 64.0);
            Net.CHANNEL.send(net.minecraftforge.network.PacketDistributor.PLAYER.with(() -> p),
                    new Net.Shake(10, intensity * falloff * falloff * (p.getVehicle() == this ? 0.6F : 1.0F)));
        }
    }

    protected void playAttackImpactSound() {
        double yaw = Math.toRadians(getYRot()), r = reachScale();
        level().playSound(null, getX() - Math.sin(yaw) * 6.0 * r, getY() + 3.0 * r, getZ() + Math.cos(yaw) * 6.0 * r,
                Titans.sound("shifter.flesh_impact"), SoundSource.HOSTILE, 8.0F, 0.9F + random.nextFloat() * 0.1F);
    }

    /** DAoT applyAttackDamage: önündeki her canlıya bir kez; saf titanın ensesi menzildeyse tek vuruşta ölür. */
    protected void applyAttackDamage(Set<UUID> alreadyHit) {
        double yaw = Math.toRadians(getYRot());
        Vec3 forward = new Vec3(-Math.sin(yaw), 0.0, Math.cos(yaw));
        double range = attackRange() * reachScale();
        AABB box = getBoundingBox().inflate(range, 2.0 * reachScale(), range);
        UUID shifter = getShifter();
        int num = attackNumber();
        boolean jab = num == 10 || num == 11;
        for (LivingEntity target : level().getEntitiesOfClass(LivingEntity.class, box)) {
            if (target == this || alreadyHit.contains(target.getUUID()) || target.getVehicle() == this
                    || (shifter != null && target.getUUID().equals(shifter))) continue;
            if (target instanceof Player p && p.getVehicle() instanceof ShifterTitan) continue;
            if (protectsCommander(target)) continue; // emri veren Kurucu'ya ve bedenine değmez
            // DAoT: direkler sadece boyu belden yukarı uzananlara (eğilmişken yerdekilere de) değer
            if (jab && target.getY() + target.getBbHeight() < getY() + (isTitanCrouching() ? 0.0 : 4.0)) continue;
            Vec3 to = target.position().subtract(position());
            if (!inReach(target, forward, range, 0.5)) continue;
            if (!clearPath(target)) continue; // arada blok varsa değmez
            alreadyHit.add(target.getUUID());
            if (target instanceof PureTitan pure) {
                pure.hitByShifter(this, pure.napeWithin(box) && napeInFront(pure, forward, range));
                continue;
            }
            float dmg;
            // Titanlara: hafif 8, ağır 15 (bedenin titan çarpanıyla); diğer canlılara eskisi gibi
            if (target instanceof ShifterTitan) dmg = (num3() ? TITAN_HEAVY : TITAN_LIGHT) * titanMultiplier();
            else dmg = attackDamage() * damageMultiplier();
            if (bonus(B_SALDIRI)) dmg *= 1.2F;
            if (jab && target instanceof ShifterTitan) dmg *= 2.0F;
            if (isArmsHardened() && (num == 1 || num == 2 || jab)) dmg *= 2.0F;
            boolean blocked = armedBlock(target);
            if (blocked) dmg *= 0.5F;
            if (target instanceof Player) dmg = Math.min(dmg, playerDamageCap());
            target.hurt(damageSources().mobAttack(this), dmg);
            level().playSound(null, target.getX(), target.getY(), target.getZ(), Titans.sound("shifter.flesh_hit"), SoundSource.HOSTILE,
                    8.0F, 0.8F + random.nextFloat() * 0.1F);
            if (target instanceof ShifterTitan other) {
                Vec3 h = new Vec3(to.x, 0.0, to.z).normalize();
                other.setPendingKnockback(h.scale(blocked ? 1.5 : 3.0).add(0.0, blocked ? 0.5 : 1.0, 0.0));
            } else {
                target.setDeltaMovement(target.getDeltaMovement().add(to.normalize().multiply(1.5, 0.5, 1.5)));
                target.hurtMarked = true;
            }
        }
    }

    /**
     * Hedef erişimde mi: titanın gövde kenarından hedefin vücudunun en yakın noktasına yatay uzaklık en fazla reach,
     * ve hedef önünde (minDot: 0.5 yaklaşık 120° açı). Büyük hedeflerde merkez değil en yakın nokta sayılır.
     */
    protected boolean inReach(Entity target, Vec3 forward, double reach, double minDot) {
        AABB b = target.getBoundingBox();
        double nx = Mth.clamp(getX(), b.minX, b.maxX) - getX(), nz = Mth.clamp(getZ(), b.minZ, b.maxZ) - getZ();
        double dist = Math.sqrt(nx * nx + nz * nz);
        if (dist - getBbWidth() / 2.0 > reach) return false;
        if (dist < 0.5) return true; // iç içe: her yönden değer
        return (nx * forward.x + nz * forward.z) / dist > minDot;
    }

    private boolean num3() {
        return heavyHit(attackNumber());
    }

    /** Diğer titanlara 2/3 hasar veren ağır vuruş (DAoT: yere vurma). */
    protected boolean heavyHit(int num) {
        return num == 3;
    }

    private boolean napeInFront(PureTitan pure, Vec3 forward, double range) {
        Vec3 n = pure.napePos().subtract(position());
        return n.horizontalDistance() < range + getBbWidth() / 2.0 + 2.0 && n.normalize().dot(forward) > 0.0;
    }

    protected boolean griefing() {
        return level().getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING);
    }

    /** DAoT: hava, kırılmaz ve WITHER_IMMUNE bloklar atlanır; sıvıların da %95'i atlanır. */
    protected boolean skipDebris(BlockPos pos, BlockState st) {
        return st.isAir() || st.getDestroySpeed(level(), pos) < 0.0F || st.is(BlockTags.WITHER_IMMUNE)
                || st.getBlock() instanceof LiquidBlock && random.nextFloat() > 0.05F;
    }

    /** DAoT flingBlockFromGroundsmash: blok yerinden sökülüp ileri fırlar, düştüğü yerde yeniden blok olur. */
    protected void flingSmashDebris(ServerLevel sl, BlockPos pos, BlockState st, double fx, double fz) {
        sl.removeBlock(pos, false);
        double vx = fx * (1.0 + random.nextDouble() * 0.5) + (random.nextDouble() - 0.5) * 0.5;
        double vy = 0.5 + random.nextDouble() * 0.8;
        double vz = fz * (1.0 + random.nextDouble() * 0.5) + (random.nextDouble() - 0.5) * 0.5;
        CosmeticDebris.fling(sl, pos, st, vx, vy, vz, 1, false);
    }

    /** DAoT flingBlocksFromShiftExplosion: dönüşüm patlaması çevreden en fazla 35 blok fırlatır. */
    private void flingShiftExplosionDebris(ServerLevel sl, double cx, double cy, double cz) {
        int radius = 10, flung = 0, max = 35;
        for (int dx = -radius; dx <= radius && flung < max; dx++) {
            for (int dz = -radius; dz <= radius && flung < max; dz++) {
                for (int dy = -2; dy <= 12 && flung < max; dy++) {
                    if (random.nextFloat() > 0.15F) continue;
                    double dist = Math.sqrt(dx * dx + dz * dz);
                    if (dist > radius || dist < 3.0) continue;
                    BlockPos pos = new BlockPos(Mth.floor(cx + dx), Mth.floor(cy + dy), Mth.floor(cz + dz));
                    BlockState st = sl.getBlockState(pos);
                    if (skipDebris(pos, st)) continue;
                    sl.removeBlock(pos, false);
                    double dirX = dx / dist, dirZ = dz / dist;
                    double vx = dirX * (0.8 + random.nextDouble() * 0.8) + (random.nextDouble() - 0.5) * 0.3;
                    double vy = 0.4 + random.nextDouble() * 0.9;
                    double vz = dirZ * (0.8 + random.nextDouble() * 0.8) + (random.nextDouble() - 0.5) * 0.3;
                    CosmeticDebris.fling(sl, pos, st, vx, vy, vz, st.getBlock() instanceof LiquidBlock ? 590 : 1, false);
                    flung++;
                }
            }
        }
    }

    /** DAoT spawnKickedBlock: koşarken ayağın altından blok fırlar; bunlar yere yerleşmez, gömülüp kaybolur. */
    private void kickBlock(ServerLevel sl) {
        if (!griefing()) return;
        double ox = (random.nextDouble() - 0.5) * 2.0, oz = (random.nextDouble() - 0.5) * 2.0;
        BlockPos pos = new BlockPos(Mth.floor(getX() + ox), Mth.floor(getY() - 1.0), Mth.floor(getZ() + oz));
        BlockState st = sl.getBlockState(pos);
        if (st.isAir() || !st.isSolid()) return;
        Vec3 move = getDeltaMovement();
        double vx = -move.x * 3.0 + (random.nextDouble() - 0.5) * 0.8;
        double vy = 0.8 + random.nextDouble() * 0.4;
        double vz = -move.z * 3.0 + (random.nextDouble() - 0.5) * 0.8;
        CosmeticDebris.fling(sl, pos, st, vx, vy, vz, 1, true);
    }

    /** DAoT destroyBlocksAlongSwing: kol savrulurken önündeki blokları kırar. */
    private void destroyBlocksAlongSwing(float progress) {
        if (!(level() instanceof ServerLevel sl) || !griefing()) return;
        double yaw = Math.toRadians(getYRot());
        double fx = -Math.sin(yaw), fz = Math.cos(yaw), rx = fz, rz = -fx, r = reachScale();
        double side = (1.0 - progress) * 5.0 * r, fwd = (3.0 + progress * 7.0) * r;
        double armHeight = (11.0 - (isTitanCrouching() ? 5.0 : 0.0) - progress * 4.0) * r;
        int baseY = Mth.floor(getY() + armHeight);
        double[][] points = {{fwd * 0.5, side * 0.5}, {fwd, side}};
        int[] radii = {Math.max(1, (int) Math.round(4.0 * r)), Math.max(1, (int) Math.round(2.0 * r))};
        for (int i = 0; i < points.length; i++) {
            double cx = getX() + fx * points[i][0] + rx * points[i][1], cz = getZ() + fz * points[i][0] + rz * points[i][1];
            int rad = radii[i];
            for (int dx = -rad; dx <= rad; dx++) {
                for (int dz = -rad; dz <= rad; dz++) {
                    for (int dy = -1; dy <= 3; dy++) {
                        BlockPos pos = BlockPos.containing(cx + dx, baseY + dy, cz + dz);
                        BlockState st = sl.getBlockState(pos);
                        if (skipDebris(pos, st)) continue;
                        if (random.nextFloat() < 0.7F) {
                            flingSmashDebris(sl, pos, st, fx, fz);
                            continue;
                        }
                        sl.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, st), pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 10, 0.5, 0.5, 0.5, 0.1);
                        sl.removeBlock(pos, false);
                    }
                }
            }
        }
    }

    /** DAoT performGroundsmash (3. vuruş): önünde yere çukur açar. */
    private void groundSmash() {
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

    // ---------- Hasar ----------

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (level().isClientSide()) return false;
        if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return super.hurt(source, amount);
        Entity attacker = source.getEntity();
        if (attacker != null && (isShifter(attacker) || attacker.getVehicle() == this)) return false;
        // Dokunulmaz: içindeki kişi korunuyorsa titanlar bu bedene de hasar veremez
        if (Dokunulmaz.blocks(this, attacker)) return false;
        if (isVillagerTitan() && attacker instanceof LivingEntity la && la != this) villagerAttacked(la, amount, false);
        if (damageImmune() || crossFlag(CROSS_SHIELD)) return false;
        if (source.is(DamageTypeTags.IS_FALL) || source.is(DamageTypeTags.IS_EXPLOSION)) return false;
        if (attacker instanceof LivingEntity && ShifterDodge.inIFrames(this)) return false;
        // Saf titanlar Kurucu'nun bedenine hiç hasar veremez
        if (attacker instanceof PureTitan && KurucuEmir.isFounder(this)) return false;
        // Emrindeki titanlar Kurucu'nun bedenine vuramaz
        if (attacker instanceof ShifterTitan st && st.protectsCommander(this)) return false;
        if (attacker instanceof ShifterTitan) {
            KurucuEmir.founderBodyHit(this, attacker);
            float scaled = titanDamageScale(attacker, amount);
            if (crossBreachFront(attacker)) scaled *= 0.2F;
            if (bonus(B_ZIRHLI)) scaled *= 0.85F;
            takeTitanDamage(scaled, attacker);
            // DAoT: başka bir titanın vuruşunda sendeler ve bir saniye yavaşlar
            if (!isDefeated()) {
                triggerHitReaction(attacker, false, false);
                applyHitSlow(20);
            }
            return false;
        }
        if (attacker instanceof PureTitan) {
            takeTitanDamage(amount * 0.5F, attacker);
            return false;
        }
        if (attacker instanceof LivingEntity) return false;
        return super.hurt(source, amount);
    }

    private void takeTitanDamage(float amount, Entity attacker) {
        if (isDefeated() || isTransforming()) return;
        setHealth(Math.max(0.0F, getHealth() - amount));
        if (getHealth() <= 0.0F) defeat();
    }

    @Override
    public boolean isInvulnerableTo(DamageSource source) {
        return isDefeated() || super.isInvulnerableTo(source);
    }

    @Override
    public void die(DamageSource source) {
        // Ölmez, yenik düşer (DAoT)
        defeat();
    }

    /** DAoT: titan yenik düşer, çöker; içindeki çok yorgun kalır ve Shift ile iner. */
    public void defeat() {
        if (level().isClientSide() || isDefeated()) return;
        if (isVillagerTitan()) endPuppet(); // kukla yenilgiden etkilenmez
        releaseGrab();
        setFlag(DEFEATED, true);
        setFlag(INCAPACITATED, false);
        setFlag(ATTACKING, false);
        setFlag(BLINDED, false);
        setFlag(MOVING, false);
        setHealth(1.0F);
        incapacitateTicks = 0;
        blindTicks = 0;
        deathAnimTicks = 0;
        attackAnimTicks = 0;
        attackCooldown = 0;
        setFlag(DISMOUNTING, true);
        if (bossBar != null) {
            bossBar.removeAllPlayers();
            bossBar = null;
        }
        if (getControllingPassenger() instanceof ServerPlayer p) {
            p.setInvisible(false);
            int tired = Cuffs.defeatTicks();
            if (tired > 0) {
                p.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, tired, 4));
                p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, tired, 2));
                p.addEffect(new MobEffectInstance(MobEffects.DIG_SLOWDOWN, tired, 4));
            }
            p.removeEffect(MobEffects.BLINDNESS);
            Cuffs.markDefeated(p);
            p.sendSystemMessage(Component.literal("§cTitanın yenik düştü! İnmek için eğil (Shift)."));
        }
    }

    /** Gücünü tüketen titan (ör. sertleşmiş duvar): yenik düşmüş gibi çöker, içindeki düşer; halsizlik yok, taşınamaz. */
    public void collapseSpent() {
        if (level().isClientSide() || isDefeated()) return;
        if (isVillagerTitan()) {
            releaseVillager(false);
            return;
        }
        ServerPlayer rider = getControllingPassenger() instanceof ServerPlayer p && isShifter(p) ? p : null;
        releaseGrab();
        setFlag(DEFEATED, true);
        setFlag(INCAPACITATED, false);
        setFlag(ATTACKING, false);
        setFlag(BLINDED, false);
        setFlag(MOVING, false);
        setHealth(1.0F);
        incapacitateTicks = 0;
        blindTicks = 0;
        deathAnimTicks = 0;
        attackAnimTicks = 0;
        attackCooldown = 0;
        setFlag(DISMOUNTING, true);
        if (bossBar != null) {
            bossBar.removeAllPlayers();
            bossBar = null;
        }
        if (rider != null) {
            rider.removeEffect(MobEffects.BLINDNESS);
            rider.stopRiding();
        }
    }

    /** Ense 3 vuruşta: titan 10 saniye etkisiz kalır, içindeki enseden açığa çıkar; o sırada enseye vurulursa yenik düşer. */
    public void incapacitate() {
        if (level().isClientSide() || isDefeated() || isIncapacitated()) return;
        releaseGrab();
        setFlag(INCAPACITATED, true);
        incapacitateTicks = 200;
        setFlag(ATTACKING, false);
        attackAnimTicks = 0;
        attackCooldown = 0;
        blindTicks = 0;
        setFlag(BLINDED, false);
        setFlag(DISMOUNTING, true);
        if (getControllingPassenger() instanceof ServerPlayer p) {
            p.setInvisible(false);
            p.removeEffect(MobEffects.BLINDNESS);
            p.displayClientMessage(Component.literal("§6Titanın etkisiz kaldı! 10 saniye dayan..."), true);
        }
    }

    private void recover() {
        setFlag(INCAPACITATED, false);
        incapacitateTicks = 0;
        setFlag(DISMOUNTING, false);
        if (getControllingPassenger() instanceof ServerPlayer p) {
            p.setInvisible(true);
            p.displayClientMessage(Component.literal("§aTitanın toparlanıyor!"), true);
        }
    }

    /** Enseye vuruş (DAoT AttackTitanNapeEntity + hurtFromNape). */
    boolean hitNape(ShifterPart part, DamageSource source) {
        if (level().isClientSide() || tickCount == lastNapeTick || isTransforming() || isDefeated() || damageImmune()) return false;
        if (source.is(DamageTypeTags.IS_FALL)) return false;
        if (source.is(DamageTypeTags.IS_EXPLOSION)) {
            lastNapeTick = tickCount;
            blood(part, 40);
            hurtFromNape(source);
            return true;
        }
        if (!(source.getEntity() instanceof LivingEntity attacker)) return false;
        if (isShifter(attacker) || attacker.getVehicle() == this || attacker instanceof ShifterTitan) return false;
        if (napeCooldown.containsKey(attacker.getUUID())) return false;
        // Önden ense kesilmez
        double yaw = Math.toRadians(yBodyRot);
        Vec3 guard = napeGuardCenter();
        double tx = attacker.getX() - guard.x, tz = attacker.getZ() - guard.z, len = Math.sqrt(tx * tx + tz * tz);
        if (napeFrontGuard() && len > 0.01 && (-Math.sin(yaw) * tx + Math.cos(yaw) * tz) / len > 0.5) return false;
        if (!BladeItem.isLoaded(attacker.getMainHandItem())) {
            if (attacker instanceof Player p) p.displayClientMessage(Component.literal("§7Enseyi kesmek için bıçak kullan!"), true);
            return false;
        }
        if (napeHardened() || crossFlag(CROSS_NAPE)) {
            // DAoT: sertleşmiş ense bıçağı keskinliğini yitirtir, kesilmez
            level().playSound(null, part.getX(), part.getY(), part.getZ(), SoundEvents.IRON_GOLEM_DAMAGE, SoundSource.PLAYERS, 8.0F,
                    0.5F + random.nextFloat() * 0.1F);
            if (level() instanceof ServerLevel sl) {
                sl.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, napeShardState()),
                        part.getX(), part.getY() + 0.5, part.getZ(), 20, 0.3, 0.3, 0.3, 0.05);
            }
            BladeItem.addWear(attacker.getMainHandItem(), 10, attacker);
            napeCooldown.put(attacker.getUUID(), 20);
            lastNapeTick = tickCount;
            if (attacker instanceof Player p) p.displayClientMessage(Component.literal(napeHardMessage()), true);
            return true;
        }
        level().playSound(null, part.getX(), part.getY(), part.getZ(), Titans.sound("shifter.slash"), SoundSource.PLAYERS, 8.0F,
                0.9F + random.nextFloat() * 0.1F);
        blood(part, 40);
        napeCooldown.put(attacker.getUUID(), 20);
        lastNapeTick = tickCount;
        hurtFromNape(source);
        triggerHitReaction(attacker, false, true);
        return true;
    }

    private void hurtFromNape(DamageSource source) {
        if (isDismounting()) {
            // Açıktaki şiftere vuruş: yenik düşer
            defeat();
            return;
        }
        float perHit = getMaxHealth() / Math.max(1, napeHits());
        float dmg = Math.max(0.0F, Math.min(perHit, getHealth() - 1.0F));
        setHealth(getHealth() - dmg);
        if (getHealth() <= 1.01F) incapacitate();
    }

    /** Göze vuruş: 6 saniye kör (DAoT triggerBlindness). */
    boolean hitEye(ShifterPart part, DamageSource source, float amount) {
        if (level().isClientSide() || isTransforming() || isDefeated() || isBlinded() || blindImmune() || damageImmune()) return false;
        if (source.is(DamageTypeTags.IS_FALL)) return false;
        if (!source.is(DamageTypeTags.IS_EXPLOSION)) {
            if (!(source.getEntity() instanceof LivingEntity attacker)) return false;
            if (isShifter(attacker) || attacker.getVehicle() == this) return false;
            boolean arrow = source.getDirectEntity() instanceof AbstractArrow;
            if (!arrow && amount < 6.0F && !BladeItem.isLoaded(attacker.getMainHandItem())) {
                if (attacker instanceof Player p) p.displayClientMessage(Component.literal("§7Gözlere vurmak için daha güçlü bir silah lazım!"), true);
                return false;
            }
            level().playSound(null, part.getX(), part.getY(), part.getZ(), Titans.sound("shifter.slash"), SoundSource.PLAYERS, 8.0F,
                    0.9F + random.nextFloat() * 0.1F);
        }
        blood(part, 40);
        blindTicks = 120;
        setFlag(BLINDED, true);
        if (getControllingPassenger() instanceof ServerPlayer p) {
            p.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 120, 0, false, false, true));
            p.displayClientMessage(Component.literal("§cKör oldun!"), true);
        }
        return true;
    }

    private void blood(Entity at, int count) {
        if (level() instanceof ServerLevel sl) {
            sl.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.REDSTONE_BLOCK.defaultBlockState()),
                    at.getX(), at.getY() + 0.25, at.getZ(), count, 0.4, 0.5, 0.4, 0.1);
            AaaFx.blood(sl, at.getX(), at.getY(), at.getZ(), 1.0F);
        }
    }

    @Override
    public boolean causeFallDamage(float distance, float multiplier, DamageSource source) {
        if (!level().isClientSide() && distance > 3.0F) {
            setFlag(FALLING, false);
            jumpCooldown = 10;
            if (usesLandingImpact()) {
                setFlag(LANDING, true);
                landingTicks = 14;
                if (distance >= 20.0F) landingShockwave(distance);
            }
        }
        return false;
    }

    /** DAoT: Saldırı ailesi yere iniş duruşuna geçer, 20 bloktan yüksekten inince şok dalgası yapar (Çene yapmaz). */
    protected boolean usesLandingImpact() {
        return true;
    }

    /** DAoT performLandingShockwave: düşme yüksekliğine göre etrafı iter, yere çukur açıp blok fırlatır. */
    private void landingShockwave(float fallDistance) {
        if (!(level() instanceof ServerLevel sl)) return;
        int tier = 1 + (int) ((fallDistance - 20.0F) / 10.0F);
        float strength = Math.min(tier, 5);
        int radius = (int) (3.0F + strength * 2.0F);
        int depth = (int) (1.0F + strength);
        float kbRadius = 8.0F + strength * 4.0F;
        float kbStrength = 0.3F + strength * 0.15F;
        float volume = 4.0F + strength * 3.0F;
        float pitch = 0.6F - strength * 0.06F;
        sl.playSound(null, getX(), getY(), getZ(), SoundEvents.GENERIC_EXPLODE, SoundSource.HOSTILE, volume, pitch);
        sl.playSound(null, getX(), getY(), getZ(), Titans.sound("titan.stomp"), SoundSource.HOSTILE, volume, pitch + 0.1F);
        for (LivingEntity target : sl.getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(kbRadius, 4.0, kbRadius))) {
            if (target == this || target.getVehicle() == this || isShifter(target)) continue;
            double dist = target.distanceTo(this);
            if (dist > kbRadius || dist < 0.5) continue;
            double intensity = Math.max(0.0, 1.0 - dist / kbRadius);
            Vec3 dir = target.position().subtract(position()).normalize();
            double h = kbStrength * intensity, v = 0.2 + strength * 0.1 * intensity;
            target.setDeltaMovement(target.getDeltaMovement().add(dir.x * h, v, dir.z * h));
            target.hurtMarked = true;
        }
        if (griefing()) {
            int groundY = Mth.floor(getY());
            for (int dx = -radius; dx <= radius; dx++) {
                for (int dz = -radius; dz <= radius; dz++) {
                    double distSq = dx * dx + dz * dz;
                    if (distSq > radius * radius) continue;
                    double dist = Math.sqrt(distSq);
                    if (random.nextFloat() > 0.4F + dist / radius * 0.4F) continue;
                    for (int dy = 0; dy >= -depth; dy--) {
                        BlockPos pos = new BlockPos(Mth.floor(getX()) + dx, groundY + dy, Mth.floor(getZ()) + dz);
                        BlockState st = sl.getBlockState(pos);
                        float hardness = st.getDestroySpeed(sl, pos);
                        if (st.isAir() || st.is(BlockTags.FEATURES_CANNOT_REPLACE) || st.is(BlockTags.WITHER_IMMUNE) || !(hardness >= 0.0F) || !(hardness <= 50.0F)) continue;
                        sl.removeBlock(pos, false);
                        if (!(random.nextFloat() < 0.25F + strength * 0.05F)) continue;
                        double dirX = dist > 0.001 ? dx / dist : random.nextDouble() - 0.5;
                        double dirZ = dist > 0.001 ? dz / dist : random.nextDouble() - 0.5;
                        double vx = dirX * (0.5 + strength * 0.2) + (random.nextDouble() - 0.5) * 0.3;
                        double vy = 0.4 + strength * 0.15 + random.nextDouble() * 0.5;
                        double vz = dirZ * (0.5 + strength * 0.2) + (random.nextDouble() - 0.5) * 0.3;
                        CosmeticDebris.fling(sl, pos, st, vx, vy, vz, 1, false);
                    }
                }
            }
        }
        int particles = (int) (70.0F + strength * 30.0F);
        for (int i = 0; i < particles; i++) {
            double angle = random.nextDouble() * Math.PI * 2.0;
            double speed = 0.3 + random.nextDouble() * (0.4 + strength * 0.2);
            double px = getX() + (random.nextDouble() - 0.5) * 3.0;
            double pz = getZ() + (random.nextDouble() - 0.5) * 3.0;
            BlockState below = sl.getBlockState(new BlockPos(Mth.floor(px), Mth.floor(getY()) - 1, Mth.floor(pz)));
            if (below.isAir()) continue;
            sl.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, below), px, getY() + 0.1, pz, 0,
                    Math.cos(angle) * speed, 0.2 + random.nextDouble() * 0.3, Math.sin(angle) * speed, 1.0);
        }
    }

    // ---------- Vuruş kutuları ----------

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

    /** Modeldeki noktanın dünyadaki yeri (animasyonsuz yedek). */
    protected Vec3 world(Vec3 model) {
        double a = Math.toRadians(180.0F - yBodyRot);
        double x = model.x * Math.cos(a) + model.z * Math.sin(a);
        double z = -model.x * Math.sin(a) + model.z * Math.cos(a);
        return position().add(x, model.y, z);
    }

    public void setPartPositions(Vec3 napePos, Vec3 eyePos) {
        place(nape, napePos);
        place(eye, eyePos);
    }

    public void sync(Vec3 napePos, Vec3 eyePos) {
        double max = partSyncRange() * partSyncRange();
        if (napePos.distanceToSqr(position()) > max || eyePos.distanceToSqr(position()) > max) return;
        syncedNape = napePos;
        syncedEye = eyePos;
        lastSync = level().getGameTime();
    }

    private static void place(ShifterPart part, Vec3 center) {
        double cy = center.y - part.getBbHeight() / 2.0;
        part.setPos(center.x, cy, center.z);
        part.xo = center.x;
        part.yo = cy;
        part.zo = center.z;
        part.xOld = center.x;
        part.yOld = cy;
        part.zOld = center.z;
    }

    // ---------- Tick ----------

    @Override
    public void tick() {
        if (!level().isClientSide() && tickCount % 10 == 0) syncRoarReady();
        if (!level().isClientSide() && firstTick) {
            // Her ek titan gücü bedene %10 can ve biraz daha hızlı iyileşme verir
            extraPowers = 0;
            if (getShifter() != null && getServer() != null) extraPowers = Math.max(0, Titans.powersOf(getServer(), getShifter()).size() - 1);
            entityData.set(BONUS, computeBonus());
            double hp = configHealth() * (1.0 + KbConfig.d(KbConfig.HP_EXTRA_POWER) * extraPowers);
            getAttribute(Attributes.MAX_HEALTH).setBaseValue(hp);
            setHealth((float) hp);
        }
        if (!level().isClientSide() && crossAnimTicks > 0 && --crossAnimTicks == 0) entityData.set(CROSS_ANIM, 0);
        if (!level().isClientSide()) {
            if (guardWindow > 0) guardWindow--;
            if (guardBroken > 0) guardBroken--;
        }
        super.tick();
        boolean fresh = syncedNape != null && level().getGameTime() - lastSync < 10;
        if (!level().isClientSide()) {
            place(nape, fresh ? syncedNape : fallbackNapePos());
            place(eye, fresh ? syncedEye : world(eyeModel()));
        } else if (tickCount < 2 || nape.position().distanceToSqr(position()) > partSyncRange() * partSyncRange()) {
            place(nape, fallbackNapePos());
            place(eye, world(eyeModel()));
        }
        int t = transformTicks();
        if (t > 0) setTransformTicks(t - 1);
        tickJump();
        if (level().isClientSide()) {
            clientTickAbilities();
            return;
        }
        serverTick();
        tickAway();
        if (isVillagerTitan() && level() instanceof ServerLevel vsl) tickVillager(vsl);
    }

    private void tickJump() {
        if (jumpAnimTicks > 0) {
            jumpAnimTicks--;
            if (10 - jumpAnimTicks >= 4 && !jumpLaunched) {
                jumpLaunched = true;
                double h = jumpHorizontal(), v = jumpVertical();
                jumpVelX = jumpDirX * h;
                jumpVelY = v;
                jumpVelZ = jumpDirZ * h;
                if (!level().isClientSide()) playSound(Titans.sound("titan.stomp"), 6.0F, 0.7F);
            }
        }
        if (level().isClientSide()) {
            if (clientInJumpArc && jumpLaunched && jumpAnimTicks <= 0 && onGround()) {
                clientInJumpArc = false;
                jumpLaunched = false;
            }
            return;
        }
        if (flag(JUMPING) && jumpLaunched && jumpAnimTicks <= 0) {
            if (jumpToFallTicks > 0) {
                jumpToFallTicks--;
            } else {
                setFlag(JUMPING, false);
                setFlag(FALLING, true);
                jumpLaunched = false;
            }
        }
        if (onGround() && isTitanFalling()) setFlag(FALLING, false);
        if (!onGround() && !flag(LANDING) && !flag(JUMPING) && !isTitanFalling() && fallDistance >= 6.0F) setFlag(FALLING, true);
        if (landingTicks > 0 && --landingTicks <= 0) setFlag(LANDING, false);
        if (jumpCooldown > 0) jumpCooldown--;
    }

    private void serverTick() {
        ServerLevel sl = (ServerLevel) level();
        LivingEntity controller = getControllingPassenger();
        if (dismountToggleCooldown > 0) dismountToggleCooldown--;
        napeCooldown.replaceAll((k, v) -> v - 1);
        napeCooldown.values().removeIf(v -> v <= 0);
        if (blindTicks > 0 && --blindTicks <= 0) setFlag(BLINDED, false);
        if (hitReactionTicks > 0 && --hitReactionTicks <= 0) entityData.set(HIT_REACTION, 0);
        int slow = entityData.get(HIT_SLOW);
        if (slow > 0) entityData.set(HIT_SLOW, slow - 1);
        if (isKnocked()) {
            knockedTicks++;
            setFlag(MOVING, false);
            setFlag(RUNNING, false);
            if (isDefeated()) releaseKnocked();
            // DAoT: 3 saniye sonra hareket tuşuna basınca kalkar
            else if (isKnockedHeld() && controller != null && (Math.abs(controller.zza) > 0.01F || Math.abs(controller.xxa) > 0.01F)) releaseKnocked();
        }
        // DAoT NapeSmokeHelper: çıkış duruşunda ve tamamen inildikten sonra enseden buhar
        ShifterSteam.tickNape(this, nape.position(), isDismounting());

        if (controller instanceof ServerPlayer p) {
            if (p.isDeadOrDying()) {
                // İçindeki öldü: beden boş kalır
                p.stopRiding();
                return;
            }
            boolean input = founderLocked() ? founderWalking() : Math.abs(p.zza) > 0.01F || Math.abs(p.xxa) > 0.01F;
            boolean canMove = !isTransforming() && !isDismounting() && !isDefeated() && !isKnocked() && !isImpaled();
            setFlag(MOVING, input && canMove);
            if (!input || !canMove) setFlag(RUNNING, false);
            boolean crouch = canCrouch() && canMove && crouchInput && !crouchBlocked();
            if (crouch != isTitanCrouching()) {
                setFlag(CROUCHING, crouch);
                playSound(SoundEvents.ARMOR_EQUIP_LEATHER, 3.0F, 0.5F);
            }
            if (!isDismounting() && !isDefeated()) p.setInvisible(true);
            float max = ShifterStamina.maxStamina(p);
            setFlag(LOW_STAMINA, ShifterStamina.get(p) / max < 0.1F);
        } else {
            setFlag(MOVING, getDeltaMovement().horizontalDistanceSqr() > 0.001);
            setFlag(RUNNING, false);
        }

        tickAttack();
        // Kurucu emri kendisini yöneten bir Kurucu olmadan kaldıysa (Kurucu çıktı, öldü, emirleri kapattı) kalkar
        if (founderCommand() != 0 && tickCount % 20 == 0 && !KurucuEmir.commanding(commandedBy, getUUID())) setFounderCommand(0, null);
        // Kurucu'nun Saldır emri: hedef menzile girince titan kendiliğinden vurur; aynı hedefe 5 yumruktan sonra yetenek de kullanır
        if (founderCommand() == 3 && controller != null && !isTitanAttacking() && !attackOnCooldown() && !isDismounting()
                && !isDefeated() && !isKnocked() && !isTransforming()
                && founderPos().subtract(position()).horizontalDistance() <= 14.0 * reachScale() * 0.85) {
            if (!java.util.Objects.equals(founderTarget, punchTarget)) {
                punchTarget = founderTarget;
                founderPunches = 0;
            }
            int slot = founderPunches >= 5 && random.nextInt(3) == 0 ? commandAbilitySlot() : 0;
            if (slot > 0 && controller instanceof ServerPlayer cp) ability(cp, slot, -1);
            else triggerAttack();
            founderPunches++;
        }
        tickSlide();
        if (isGrabbing()) {
            Entity g = grabbed();
            if (g == null || !g.isAlive() || (g.getVehicle() != this && !holdsGrabLoose())) releaseGrab();
            else g.fallDistance = 0.0F;
        }
        tickAbilities();
        if (isRemoved()) return;

        if (bossBar != null) {
            float regen = crossFlag(CROSS_SHIELD) ? 0.15F : regenPerTick() * (1.0F + 0.15F * extraPowers);
            if (!isDefeated() && getHealth() < getMaxHealth() && !staminaTooLow()) setHealth(Math.min(getMaxHealth(), getHealth() + regen));
            bossBar.setProgress(Mth.clamp(getHealth() / getMaxHealth(), 0.0F, 1.0F));
            for (ServerPlayer sp : sl.players()) {
                if (sp.distanceToSqr(this) < 128.0 * 128.0) bossBar.addPlayer(sp);
                else bossBar.removePlayer(sp);
            }
        }
        if (isDefeated() && deathAnimTicks >= 0) {
            deathAnimTicks++;
            if (deathAnimTicks == 15 || deathAnimTicks == 36) stomp();
        }
        if (isIncapacitated() && !isDefeated() && incapacitateTicks > 0 && --incapacitateTicks <= 0) recover();

        if (getShifter() == null) {
            if (despawnAt < 0L) despawnAt = level().getGameTime() + despawnTicks();
            // Buharlaşma: beden kararır, buhar giderek yoğunlaşır, sonunda yere gömülür (istemcide çizilir)
            int decay = (int) Math.max(0L, Math.min(1000L, 1000L - (despawnAt - level().getGameTime()) * 1000L / despawnTicks()));
            if (entityData.get(DECAY) != decay) entityData.set(DECAY, decay);
            decaySteam(sl, decay);
            if (level().getGameTime() >= despawnAt) {
                discard();
                return;
            }
        } else {
            despawnAt = -1L;
            if (entityData.get(DECAY) != 0) entityData.set(DECAY, 0);
        }
        tickStomp(controller);
        if (!isDismounting() && isRunning() && random.nextFloat() < 0.15F) kickBlock(sl);
    }

    private void tickStomp(@Nullable LivingEntity controller) {
        if (isDismounting() || isTransforming() || !onGround()) {
            walkTicks = 0;
            return;
        }
        if (stompCooldown > 0) stompCooldown--;
        boolean moving = isMoving() || getDeltaMovement().horizontalDistanceSqr() > 0.001;
        if (!moving) {
            walkTicks = 0;
            return;
        }
        walkTicks++;
        boolean running = isRunning();
        if (running != wasRunning) stompCooldown = 0;
        wasRunning = running;
        if (walkTicks >= 10 && stompCooldown <= 0) {
            stomp();
            stompCooldown = stompInterval(running);
        }
    }

    /** DAoT triggerStompEffects: yakındakileri iter, toz kaldırır, ayak sesi ve yer sarsıntısı. */
    protected void stomp() {
        if (!(level() instanceof ServerLevel sl)) return;
        for (Player p : sl.getEntitiesOfClass(Player.class, getBoundingBox().inflate(12.0))) {
            if (p.getVehicle() == this) continue;
            double k = Math.max(0.0, 1.0 - p.distanceTo(this) / 12.0);
            if (k <= 0.0) continue;
            p.setDeltaMovement(p.getDeltaMovement().add(p.position().subtract(position()).normalize().multiply(k * 0.2, 0.0, k * 0.2)));
            p.hurtMarked = true;
        }
        BlockState ground = sl.getBlockState(blockPosition().below());
        if (!ground.isAir()) {
            sl.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, ground), getX(), getY() + 0.1, getZ(), 40, 0.8, 0.1, 0.8, 0.15);
            sl.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, getX(), getY() + 0.2, getZ(), 8, 0.6, 0.1, 0.6, 0.02);
        }
        float volume = isRunning() ? 8.0F : 5.3F;
        if (isTitanCrouching()) volume *= 0.5F;
        playStompSound(sl, volume);
        for (ServerPlayer p : sl.players()) {
            double d = p.distanceTo(this);
            if (d > 64.0) continue;
            float falloff = (float) (1.0 - d / 64.0);
            float size = Math.min(1.5F, visualHeight() / 15.0F);
            Net.CHANNEL.send(net.minecraftforge.network.PacketDistributor.PLAYER.with(() -> p),
                    new Net.Shake(8, size * size * falloff * falloff * (p.getVehicle() == this ? 0.4F : 0.8F)));
        }
    }

    // ---------- Sunucu girdisi (paket) ----------

    public void input(ServerPlayer p, int action) {
        if (!isShifter(p) || getControllingPassenger() != p) return;
        // Kurucu'nun emri altında: sadece tuş bırakmalar işlenir
        if (founderLocked() && action != 3 && action != 5 && action != 7) return;
        switch (action) {
            case 0 -> triggerAttack();
            case 1 -> triggerJump(p);
            case 2 -> setFlag(RUNNING, !isDismounting() && !isDefeated());
            case 3 -> setFlag(RUNNING, false);
            case 4 -> useInput(true);
            case 5 -> useInput(false);
            case 6 -> crouchInput = true;
            case 7 -> crouchInput = false;
            case 8, 9, 10, 11 -> ShifterDodge.tryStart(p, action - 8);
            case 12 -> roarInput();
            default -> {
            }
        }
    }

    /**
     * Boş beden eriyor: bedenin her yerinden büyük buhar bulutları yükselir. Miktar boyla ve erimeyle artar;
     * uzaktan da görünsün diye 160 bloğa kadar herkese zorla gönderilir. Arada tıslama sesi.
     */
    private void decaySteam(ServerLevel sl, int decay) {
        int every = decay > 700 ? 1 : decay > 350 ? 2 : 3;
        if (tickCount % every != 0) return;
        double h = Math.max(2.0, visualHeight());
        double spread = getBbWidth() * 0.5 + 0.6;
        int count = (int) Math.min(36, (2.0 + h / 5.0) * (1.0 + decay / 350.0));
        double bottom = decay > 800 ? 0.0 : 0.05;
        for (ServerPlayer sp : sl.players()) {
            if (sp.distanceToSqr(this) > 160.0 * 160.0) continue;
            for (int i = 0; i < count; i++) {
                double x = getX() + (random.nextDouble() * 2.0 - 1.0) * spread;
                double y = getY() + h * (bottom + random.nextDouble() * (1.0 - bottom));
                double z = getZ() + (random.nextDouble() * 2.0 - 1.0) * spread;
                sl.sendParticles(sp, KesifBirligi.COLOSSAL_BODY_STEAM.get(), true, x, y, z, 0,
                        (random.nextDouble() - 0.5) * 0.04, 0.05 + random.nextDouble() * 0.08, (random.nextDouble() - 0.5) * 0.04, 1.0);
            }
            if (decay > 500) {
                sl.sendParticles(sp, ParticleTypes.WHITE_ASH, true, getX(), getY() + h * random.nextFloat(), getZ(),
                        count, spread, h * 0.25, spread, 0.02);
            }
        }
        if (tickCount % 30 == 0) {
            sl.playSound(null, getX(), getY() + h * 0.5, getZ(), SoundEvents.FIRE_EXTINGUISH, SoundSource.HOSTILE,
                    1.2F + decay / 1000.0F, 0.6F + random.nextFloat() * 0.2F);
        }
    }

    /** DAoT hasSkeletonSteam: Saldırı ailesinin bedeni kendi buharını çıkarır (dönüşüm tıslamasında parçacık yok). */
    public boolean hasSkeletonSteam() {
        return true;
    }

    /** DAoT NapeSmokeHelper: ense buharının yükseklik farkı (Çene +1). */
    public double napeSteamLift() {
        return 0.0;
    }

    /** DAoT ShifterMarkTracker.getMarkType: bu titandan çıkınca yüzde kalan iz (yoksa null). */
    @Nullable
    public String markType() {
        return null;
    }

    /** Yüzde kalan iz: Kurucu'nun başka bir bedeni de Kurucu izi bırakır. */
    @Nullable
    public final String faceMark() {
        return foundingBody() ? "founding" : markType();
    }

    /** DAoT isDodgeEligibleTitan: Saldırı ailesi, Zırhlı, Dişi, Canavar ve Savaş Çekici kaçınabilir. */
    public boolean canDodge() {
        return true;
    }

    /** Binici eğilme tuşunu basılı tutuyor mu (sunucu). */
    public boolean crouchHeld() {
        return crouchInput;
    }

    /** DAoT isTitanMovementLocked (Saldırı ailesi): dönüşürken ya da tüm vücut saldırılarında (3, 4, 5) kaçınılamaz. */
    public boolean dodgeLocked() {
        if (isTransforming()) return true;
        int n = attackNumber();
        return isTitanAttacking() && (n == 3 || n == 4 || n == 5);
    }

    // ---------- Köylü titanı (titan gücü taşıyan köylü) ----------

    /** İçindeki köylünün bütün kaydı (null: köylü titanı değil). */
    @Nullable private CompoundTag villagerTag;
    private String villagerName = "";
    private float villagerStamina;
    int aiOrder, idleTicks;
    private int villagerDefeatTicks = -1;
    @Nullable Vec3 aiPos;
    @Nullable UUID aiFollow, aiTarget;
    private long revertAt = -1L;
    /** Yapay zekânın istediği yürüme hızı (0: durur). */
    double aiSpeed;
    /** Yapay zekâ geri geri yürüyor (ayağının dibindekine vurmak için). */
    boolean aiBack;
    /** Köylü titanının yapay zekâsı (hedef, hareket, dövüş). */
    final KoyluZeka zeka = new KoyluZeka(this);
    /** Kontrol etmeye giden titan kullanıcısının boş bekleyen kendi titanı. */
    private static final Map<UUID, ShifterTitan> AWAY = new HashMap<>();
    /** Bu beden kimi bekliyor (başka titanı kontrol eden sahibi). */
    @Nullable UUID awayRider;
    private int awayCheck;

    /** Kontrol eden kişinin bekleyen kendi titanı (dayanıklılık için). */
    @Nullable
    public static ShifterTitan awayBody(ServerPlayer p) {
        ShifterTitan t = AWAY.get(p.getUUID());
        return t != null && t.isAlive() && !t.isRemoved() && p.getUUID().equals(t.awayRider) ? t : null;
    }

    /** Kontrolden çıkınca kendi titanının içine geri girer. */
    private static void returnHome(ServerPlayer p, ShifterTitan home) {
        if (p.isPassenger()) p.stopRiding();
        AWAY.remove(p.getUUID());
        home.awayRider = null;
        if (p.level() != home.level() && home.level() instanceof ServerLevel hl) {
            p.teleportTo(hl, home.getX(), home.getY() + 2.0, home.getZ(), home.getYRot(), 0.0F);
        } else {
            p.teleportTo(home.getX(), home.getY() + 2.0, home.getZ());
        }
        p.fallDistance = 0.0F;
        if (p.startRiding(home, true)) {
            p.setInvisible(true);
        } else {
            p.setInvisible(false);
        }
        AbilityLoadout.sync(p);
    }

    /** Bekleyen beden: sahibi oyundan çıktıysa ya da öldüyse beden boşalır (eskisi gibi buharlaşır). */
    private void tickAway() {
        if (awayRider == null || ++awayCheck % 20 != 0 || getServer() == null) return;
        ServerPlayer ap = getServer().getPlayerList().getPlayer(awayRider);
        if (ap != null && ap.isAlive() && ap.getVehicle() instanceof ShifterTitan st && st.isPuppet(ap)) return;
        AWAY.remove(awayRider);
        awayRider = null;
        if (ap != null && ap.isAlive() && isShifter(ap)) {
            returnHome(ap, this);
            return;
        }
        releaseGrab();
        onFullDismount();
        setShifter(null);
        setFlag(DISMOUNTING, isDefeated());
        setFlag(INCAPACITATED, false);
        setFlag(MOVING, false);
        setFlag(ATTACKING, false);
        despawnAt = level().getGameTime() + despawnTicks();
        if (bossBar != null) {
            bossBar.removeAllPlayers();
            bossBar = null;
        }
    }

    /** Kuklanın kontrolden önceki yeri (çıkınca oraya döner). */
    @Nullable private Vec3 puppetReturn;
    @Nullable private net.minecraft.resources.ResourceKey<Level> puppetReturnLevel;
    private float puppetReturnYaw, puppetReturnPitch;

    public boolean isVillagerTitan() {
        return villagerTag != null;
    }

    public java.util.Set<String> villagerTags() {
        return villagerTag == null ? java.util.Set.of() : Dokunulmaz.readTags(villagerTag);
    }

    /** Titanın içindeki köylünün kayıtlı etiketini açar/kapatır (köylü inince etiketiyle geri gelir). */
    public void setVillagerTag(String name, boolean on) {
        if (villagerTag == null) return;
        net.minecraft.nbt.ListTag list = villagerTag.getList("Tags", net.minecraft.nbt.Tag.TAG_STRING);
        for (int i = list.size() - 1; i >= 0; i--) if (list.getString(i).equals(name)) list.remove(i);
        if (on) list.add(net.minecraft.nbt.StringTag.valueOf(name));
        villagerTag.put("Tags", list);
    }

    public String villagerName() {
        return villagerName;
    }

    public float villagerStamina() {
        return villagerStamina;
    }

    public void setVillagerStamina(float value) {
        villagerStamina = Math.max(0.0F, Math.min(KoyluTitan.maxStamina(bodyPowerOf()), value));
    }

    public int villagerOrder() {
        return aiOrder;
    }

    /** Köylü bedene girer (dönüşüm): kaydı saklanır, köylü dünyadan kalkar. Etrafa hiçbir zarar yok. */
    public void enterVillager(LivingEntity v, float stamina) {
        CompoundTag tag = new CompoundTag();
        if (!v.save(tag)) return;
        villagerTag = tag;
        villagerName = v.getName().getString();
        villagerStamina = stamina;
        setShifter(v.getUUID());
        despawnAt = -1L;
        aiOrder = KoyluTitan.O_FREE;
        idleTicks = 0;
        revertAt = -1L;
        zeka.reset();
        // Dönüşmeden hemen önce köylüye vuran (son 30 saniye) ilk hedef olur
        UUID first = KoyluTitan.recentAttacker(v);
        if (first != null) zeka.remember(first, 10.0F);
        if (bossBar != null) bossBar.removeAllPlayers();
        bossBar = new ServerBossEvent(Component.literal(titanName()), BossEvent.BossBarColor.RED, BossEvent.BossBarOverlay.PROGRESS);
        Titans.markEnteringTitan(v.getUUID()); // dünyadan kalkması kaybolma sayılmasın, gücü kalsın
        v.discard();
    }

    /**
     * Titandan inen köylüyü boş ve altı sağlam bir yere koyar: önce arkası, sonra yanları ve önü, sonra
     * gittikçe genişleyen halkalar. Hiç yer yoksa titanın durduğu yere (titan kaybolunca boş kalır), oradan da
     * gerekirse yukarı doğru ilk boşluğa. Asla bloğun içinde çıkmaz.
     */
    private void placeSafely(ServerLevel sl, LivingEntity l, double ox, double oz, double yaw) {
        double baseY = getY();
        if (fits(sl, l, ox, baseY, oz)) return;
        double fx = -Math.sin(yaw), fz = Math.cos(yaw);
        double half = getBbWidth() / 2.0;
        double[] radii = {half + 1.5, half + 2.5, half + 4.0, half + 6.0, half + 9.0};
        for (double r : radii) {
            for (int step = 0; step < 12; step++) {
                // Arkadan başlar, iki yana dönüşümlü genişler; en son önü dener
                int k = (step + 1) / 2;
                double ang = Math.PI + (step % 2 == 0 ? 1 : -1) * k * (Math.PI / 6.0);
                double dx = fx * Math.cos(ang) - fz * Math.sin(ang), dz = fx * Math.sin(ang) + fz * Math.cos(ang);
                double x = getX() + dx * r, z = getZ() + dz * r;
                for (int dy : new int[]{0, 1, -1, 2, -2, 3}) {
                    if (fits(sl, l, x, Math.floor(baseY) + dy, z)) return;
                }
            }
        }
        for (int dy = 0; dy <= 24; dy++) {
            if (fits(sl, l, getX(), Math.floor(baseY) + dy, getZ())) return;
        }
        l.setPos(getX(), baseY, getZ());
    }

    /** Köylü bu noktada hiçbir bloğa girmeden durabilir ve altı sağlam mı? (Uygunsa oraya taşınmış kalır.) */
    private static boolean fits(ServerLevel sl, LivingEntity l, double x, double y, double z) {
        l.setPos(x, y, z);
        if (!sl.noCollision(l, l.getBoundingBox())) return false;
        net.minecraft.core.BlockPos below = net.minecraft.core.BlockPos.containing(x, y - 0.5, z);
        return !sl.getBlockState(below).getCollisionShape(sl, below).isEmpty();
    }

    /** Köylü titandan çıkar (aynı köylü, aynı kimlik). exhausted: yenik düştü, bir süre yorgun. */
    public void releaseVillager(boolean exhausted) {
        if (villagerTag == null || !(level() instanceof ServerLevel sl)) return;
        endPuppet();
        zeka.pause();
        zeka.reset();
        CompoundTag tag = villagerTag;
        villagerTag = null;
        UUID id = getShifter();
        double yaw = Math.toRadians(getYRot());
        double ox = getX() - Math.sin(yaw) * (getBbWidth() / 2.0 + 1.5), oz = getZ() + Math.cos(yaw) * (getBbWidth() / 2.0 + 1.5);
        Entity back = net.minecraft.world.entity.EntityType.loadEntityRecursive(tag.copy(), sl, e -> {
            e.moveTo(ox, getY(), oz, getYRot(), 0.0F);
            return e;
        });
        if (back instanceof LivingEntity l) {
            placeSafely(sl, l, ox, oz, yaw);
            l.setDeltaMovement(Vec3.ZERO);
            l.fallDistance = 0.0F;
            l.clearFire();
            if (l.getHealth() < l.getMaxHealth() * 0.5F) l.setHealth(l.getMaxHealth() * 0.5F);
            if (exhausted) {
                int tired = KbConfig.ticks(KbConfig.VILLAGER_EXHAUST);
                if (tired > 0) {
                    l.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, tired, 4));
                    l.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, tired, 2));
                }
            }
            sl.addFreshEntity(l);
            sl.sendParticles(ParticleTypes.CLOUD, l.getX(), l.getY() + 1.0, l.getZ(), 30, 0.4, 0.6, 0.4, 0.03);
        }
        if (id != null && getServer() != null) KoyluTitan.released(getServer(), id, villagerStamina, exhausted);
        villagerName = "";
        revertAt = -1L;
        aiOrder = 0;
        setShifter(null);
        setFlag(DISMOUNTING, isDefeated());
        setFlag(INCAPACITATED, false);
        setFlag(MOVING, false);
        setFlag(RUNNING, false);
        setFlag(ATTACKING, false);
        despawnAt = level().getGameTime() + despawnTicks();
        if (bossBar != null) {
            bossBar.removeAllPlayers();
            bossBar = null;
        }
        playSound(Titans.sound("shifter.steam_poof"), 2.0F, 1.0F);
    }

    public void scheduleRevert(int ticks) {
        revertAt = level().getGameTime() + Math.max(1, ticks);
    }

    /** Panel emri. */
    public void setVillagerOrder(int order, @Nullable Vec3 pos, @Nullable UUID entity) {
        aiOrder = order;
        aiPos = pos;
        aiFollow = order == KoyluTitan.O_FOLLOW ? entity : null;
        aiTarget = order == KoyluTitan.O_ATTACK ? entity : null;
        idleTicks = 0;
    }

    /** Köylü titanı vurulunca bazen kollarıyla korunur (silahlı duruşu olan bedenler). */
    protected void aiGuard(boolean on) {
    }

    /** Köylü titanına biri vurdu: yapay zekâ hatırlar (ense vuruşu ayrıca uyarı). */
    void villagerAttacked(LivingEntity attacker, float amount, boolean nape) {
        zeka.onHurt(attacker, amount, nape);
        idleTicks = 0;
    }

    /** Panelden yetenek: bedenin kendi yeteneği (içinde oyuncu yokmuş gibi). */
    public void villagerAbility(int slot) {
        villagerAbility(slot, -1);
    }

    /** target: hedef varlık kimliği (Çene atılması) ya da yeteneğe özel değer (Saldırı siperi -2). */
    public void villagerAbility(int slot, int target) {
        if (isDefeated() || isTransforming() || isDismounting()) return;
        try {
            ability(getControllingPassenger() instanceof ServerPlayer sp ? sp : null, slot, target);
        } catch (RuntimeException ignored) {
            // Oyuncu isteyen yetenek: köylüde çalışmaz
        }
    }

    // ---- Kukla: admin titanın içine girip oynar ----

    @Nullable
    public UUID puppet() {
        return entityData.get(PUPPET).orElse(null);
    }

    /** Emirle kendi kendine dövüşürken kullanılan yetenek (yere vurma, tekme gibi); yoksa 0. */
    protected int commandAbilitySlot() {
        if (this instanceof JawTitan) return 2;
        if (this instanceof SavasCekiciTitan) return 2;
        if (this instanceof YmirTitan) return 0;
        return random.nextBoolean() ? 1 : 2;
    }

    public void startPuppet(ServerPlayer admin) {
        if (!(level() instanceof ServerLevel sl) || isDefeated()) return;
        // Kontrol Et: üzerindeki Kurucu emri kalkar (hareket ve yetenek serbest)
        if (founderCommand() != 0) setFounderCommand(0, null);
        UUID current = puppet();
        if (current != null && getServer() != null && getServer().getPlayerList().getPlayer(current) != null) {
            admin.displayClientMessage(Component.literal("§c✖ Bu titanı şu an başka biri kontrol ediyor."), true);
            return;
        }
        // Kendi titanındaysa: beden onu bekler, çıkınca içine geri döner
        ShifterTitan home = null;
        if (admin.getVehicle() instanceof ShifterTitan own && own != this && own.isShifter(admin) && !own.isPuppet(admin) && !own.isVillagerTitan()) {
            home = own;
            own.awayRider = admin.getUUID();
            AWAY.put(admin.getUUID(), own);
        }
        if (admin.getVehicle() != null) admin.stopRiding();
        // Çıkınca dönülecek yer
        puppetReturn = admin.position();
        puppetReturnLevel = admin.level().dimension();
        puppetReturnYaw = admin.getYRot();
        puppetReturnPitch = admin.getXRot();
        if (admin.level() != sl) admin.teleportTo(sl, getX(), getY() + 2.0, getZ(), admin.getYRot(), admin.getXRot());
        entityData.set(PUPPET, Optional.of(admin.getUUID()));
        if (!admin.startRiding(this, true)) {
            entityData.set(PUPPET, Optional.empty());
            if (home != null) returnHome(admin, home);
            return;
        }
        admin.setInvisible(true);
        idleTicks = 0;
        AbilityLoadout.sync(admin); // yetenekler köylünün
        admin.displayClientMessage(Component.literal("§6✦ " + villagerName + " titanını kontrol ediyorsun. §7Çıkmak için X."), true);
    }

    public void endPuppet() {
        UUID id = puppet();
        if (id == null) return;
        ServerPlayer p = getServer() != null ? getServer().getPlayerList().getPlayer(id) : null;
        if (p != null && p.getVehicle() == this) p.stopRiding(); // removePassenger kuklayı temizler
        entityData.set(PUPPET, Optional.empty());
        ShifterTitan home = p != null ? AWAY.get(p.getUUID()) : null;
        if (p != null && home != null && home.isAlive() && !home.isRemoved() && p.getUUID().equals(home.awayRider)) {
            returnHome(p, home);
        } else if (p != null) {
            if (home != null) {
                AWAY.remove(p.getUUID());
                home.awayRider = null;
            }
            p.setInvisible(false);
            // Kontrol etmeye başladığı yere döner
            ServerLevel back = puppetReturnLevel != null && getServer() != null ? getServer().getLevel(puppetReturnLevel) : null;
            if (puppetReturn != null && back != null) {
                p.teleportTo(back, puppetReturn.x, puppetReturn.y, puppetReturn.z, puppetReturnYaw, puppetReturnPitch);
            } else {
                double yaw = Math.toRadians(getYRot());
                p.teleportTo(getX() - Math.sin(yaw) * (getBbWidth() / 2.0 + 2.0), getY(), getZ() + Math.cos(yaw) * (getBbWidth() / 2.0 + 2.0));
            }
            p.fallDistance = 0.0F;
            AbilityLoadout.sync(p); // kendi yerleşimi geri gelir
        }
        puppetReturn = null;
        puppetReturnLevel = null;
    }

    // ---- Yapay zekâ ----

    private boolean aiActive() {
        return isVillagerTitan() && getControllingPassenger() == null && !isDefeated() && !isTransforming() && !isIncapacitated()
                && !isDismounting() && !isKnocked() && !isImpaled();
    }

    private void tickVillager(ServerLevel sl) {
        MinecraftServer server = sl.getServer();
        UUID id = getShifter();
        if (id == null) return;
        KoyluTitan.Settings cfg = KoyluTitan.settings(server, id);
        if (bossBar == null && !isDefeated()) {
            // Dünya yüklendiğinde can barı yeniden kurulur
            bossBar = new ServerBossEvent(Component.literal(titanName()), BossEvent.BossBarColor.RED, BossEvent.BossBarOverlay.PROGRESS);
        }
        // Dayanıklılık: kendiliğinden dönme kapalıysa erimez
        if (cfg.autoRevert && !isTransforming() && !isDefeated()) villagerStamina -= staminaDrain();
        if (villagerStamina <= 0.0F && !isDefeated() && !isTransforming()) {
            villagerStamina = 0.0F;
            defeat();
        }
        if (revertAt >= 0L && sl.getGameTime() >= revertAt) {
            releaseVillager(false);
            return;
        }
        if (isDefeated()) {
            // Yenik düştü: biraz sonra köylü yorgun halde düşer
            if (villagerDefeatTicks < 0) villagerDefeatTicks = 0;
            if (++villagerDefeatTicks >= 60) releaseVillager(true);
            aiSpeed = 0.0;
            return;
        }
        villagerDefeatTicks = -1;
        // Yere serildi: içinde tuşa basan olmadığı için 3 saniye sonra kendiliğinden kalkar
        if (isKnocked() && isKnockedHeld() && getControllingPassenger() == null) releaseKnocked();
        if (!aiActive()) {
            aiSpeed = 0.0;
            if (getControllingPassenger() == null) zeka.pause();
            if (getControllingPassenger() == null) {
                setFlag(MOVING, false);
                setFlag(RUNNING, false);
            }
            idleTicks = 0;
            return;
        }
        // Hedef seçimi, hareket, takılma, dövüş ve yetenekler: KoyluZeka
        boolean busy = zeka.tick(sl, cfg);
        // Kendiliğinden dönme: saldıran ve emir yoksa 1 dakika sonra iner
        boolean idle = !busy && founderCommand() == 0 && aiOrder == KoyluTitan.O_FREE;
        idleTicks = idle ? idleTicks + 1 : 0;
        if (cfg.autoRevert && idleTicks >= 1200) releaseVillager(false);
    }

    boolean validAiTarget(@Nullable Entity e) {
        if (!(e instanceof LivingEntity l) || !l.isAlive() || l == this || isShifter(l) || l.getVehicle() == this) return false;
        if (l instanceof Player p && (p.isCreative() || p.isSpectator())) return false;
        if (l instanceof ShifterTitan st && (st.isDefeated() || st.isTransforming())) return false;
        if (KristalUyku.sealed(l)) return false; // kristaldeki hasar almaz
        if (protectsCommander(l)) return false; // emri veren Kurucu hedef olmaz
        return !Dokunulmaz.blocks(l, this);
    }

    /** Yapay zekâ zıplaması (oyuncunun zıplamasıyla aynı kurallar). dir uzunluğu yatay mesafeyi ölçekler (0-1). */
    boolean aiJump(double dirX, double dirZ) {
        if (!onGround() || isTransforming() || isDismounting() || isDefeated() || isIncapacitated() || isTitanFalling()
                || jumpAnimTicks > 0 || jumpCooldown > 0 || jumpBlocked() || isImpaled() || isKnocked() || isTitanAttacking()) return false;
        startJumpArc(dirX, dirZ);
        return true;
    }

    /** Yapay zekâ: önündeki küçük birini tutar. */
    protected void aiGrab() {
    }

    /** Yapay zekâ: tuttuğunu fırlatır (fırlatamayan bırakır). */
    protected void aiThrow() {
        releaseGrab();
    }

    /** Yapay zekâ: tuttuğunu yer. */
    protected void aiEat() {
        eatHeld();
    }

    /** Köylünün sertleşmesi var mı (Zırh İksiri etiketi ya da Savaş Çekici gücü). */
    public boolean villagerHardening() {
        if (!isVillagerTitan()) return false;
        if (villagerTags().contains(JawTitan.HARDENING_TAG)) return true;
        return getServer() != null && getShifter() != null
                && Titans.powersOf(getServer(), getShifter()).contains(TitanPowers.Power.SAVAS_CEKICI);
    }

    /** Yapay zekâ yürüyor mu (tırmanma gibi binici girdisi isteyen şeyler için). */
    public boolean aiPushing() {
        return isVillagerTitan() && getControllingPassenger() == null && aiSpeed > 0.0;
    }

    float villagerStaminaFraction() {
        return villagerStamina / Math.max(1.0F, KoyluTitan.maxStamina(bodyPowerOf()));
    }

    /** Oyuncu yoksa mesaj atlanır (köylü titanı yetenekleri). */
    protected static void tell(@Nullable ServerPlayer p, String text) {
        if (p != null) p.displayClientMessage(Component.literal(text), true);
    }

    // ---------- Diğer ----------

    /** Titanlar suda yavaşlamaz ve yüzmez: dibe basıp karadaki gibi yürür. */
    @Override
    public boolean isAffectedByFluids() {
        return false;
    }

    /** Akıntı titanı sürüklemez. */
    @Override
    public boolean isPushedByFluid() {
        return false;
    }

    /** Suyun altında kalan titan boğulmaz. */
    @Override
    public boolean canBreatheUnderwater() {
        return true;
    }

    @Override
    protected void registerGoals() {
    }

    @Override
    protected boolean shouldDespawnInPeaceful() {
        return false;
    }

    @Override
    public boolean removeWhenFarAway(double distance) {
        return false;
    }

    @Override
    public boolean shouldBeSaved() {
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
    public void push(Entity entity) {
    }

    @Override
    public boolean canBeLeashed(Player player) {
        return false;
    }

    @Override
    public boolean canBeAffected(MobEffectInstance effect) {
        return false;
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        if (foundingBody()) tag.putBoolean("FoundingBody", true);
        if (villagerTag != null) {
            tag.put("Villager", villagerTag);
            tag.putString("VillagerName", villagerName);
            tag.putFloat("VillagerStamina", villagerStamina);
            tag.putInt("AiOrder", aiOrder);
            if (aiPos != null) {
                tag.putDouble("AiX", aiPos.x);
                tag.putDouble("AiY", aiPos.y);
                tag.putDouble("AiZ", aiPos.z);
            }
            if (aiFollow != null) tag.putUUID("AiFollow", aiFollow);
            if (aiTarget != null) tag.putUUID("AiTarget", aiTarget);
            tag.putLong("RevertAt", revertAt);
            if (getShifter() != null) tag.putUUID("VillagerId", getShifter());
        }
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.getBoolean("FoundingBody")) setCrossFlag(FOUNDING_BODY, true);
        if (tag.contains("Villager")) {
            villagerTag = tag.getCompound("Villager");
            villagerName = tag.getString("VillagerName");
            villagerStamina = tag.getFloat("VillagerStamina");
            aiOrder = tag.getInt("AiOrder");
            aiPos = tag.contains("AiX") ? new Vec3(tag.getDouble("AiX"), tag.getDouble("AiY"), tag.getDouble("AiZ")) : null;
            aiFollow = tag.hasUUID("AiFollow") ? tag.getUUID("AiFollow") : null;
            aiTarget = tag.hasUUID("AiTarget") ? tag.getUUID("AiTarget") : null;
            revertAt = tag.getLong("RevertAt");
            if (tag.hasUUID("VillagerId")) setShifter(tag.getUUID("VillagerId"));
        }
    }

    @Override
    public void remove(RemovalReason reason) {
        // Köylü titanı yok edilirse (öldürme, /kill) içindeki köylü kaybolmaz, dışarı çıkar
        if (!level().isClientSide() && villagerTag != null && reason.shouldDestroy()) releaseVillager(false);
        if (!level().isClientSide()) {
            releaseGrab();
            ShifterSteam.cleanup(getId());
        }
        if (bossBar != null) {
            bossBar.removeAllPlayers();
            bossBar = null;
        }
        super.remove(reason);
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return cache;
    }

    /** Ense ya da göz vuruş kutusu (DAoT AttackTitanNapeEntity / AttackTitanEyeEntity, 1.15 blok). */
    public static class ShifterPart extends PartEntity<ShifterTitan> {
        public final boolean isNape;
        private final net.minecraft.world.entity.EntityDimensions size;

        public ShifterPart(ShifterTitan parent, boolean nape, float size) {
            super(parent);
            this.isNape = nape;
            this.size = net.minecraft.world.entity.EntityDimensions.fixed(size, size);
            refreshDimensions();
        }

        @Override
        protected void defineSynchedData() {
        }

        @Override
        protected void readAdditionalSaveData(CompoundTag tag) {
        }

        @Override
        protected void addAdditionalSaveData(CompoundTag tag) {
        }

        @Override
        public boolean isPickable() {
            return true;
        }

        @Override
        public boolean hurt(DamageSource source, float amount) {
            // Titanın kendi yetenekleri (Kurucu'nun patlaması vb.) kendi ensesine ve gözüne değmez
            Entity attacker = source.getEntity();
            if (attacker != null && (attacker == getParent() || getParent().isShifter(attacker) || attacker.getVehicle() == getParent())) return false;
            KurucuEmir.founderPartHit(getParent(), source);
            if (getParent().isVillagerTitan() && attacker instanceof LivingEntity la) getParent().villagerAttacked(la, isNape ? 40.0F : amount, isNape);
            return isNape ? getParent().hitNape(this, source) : getParent().hitEye(this, source, amount);
        }

        @Override
        public boolean is(Entity entity) {
            return this == entity || getParent() == entity;
        }

        @Override
        public net.minecraft.world.entity.EntityDimensions getDimensions(Pose pose) {
            return size;
        }

        @Override
        public boolean shouldBeSaved() {
            return false;
        }
    }

    public static int cdRoarFreeze() {
        return KbConfig.ticks(KbConfig.CD_ROAR);
    }

    public static int roarFreezeTicks() {
        return KbConfig.ticks(KbConfig.ROAR_TIME);
    }
}
