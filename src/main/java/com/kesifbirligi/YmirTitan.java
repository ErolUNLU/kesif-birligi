package com.kesifbirligi;

import net.minecraft.core.particles.ParticleTypes;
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
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.core.animation.AnimationController;
import software.bernie.geckolib.core.animation.AnimationState;
import software.bernie.geckolib.core.animation.RawAnimation;
import software.bernie.geckolib.core.object.PlayState;

import javax.annotation.Nullable;

/**
 * Spring DAoT eklentisi YmirFoundingTitanEntity: yaklaşık 132 blokluk Ymir Kurucu Titanı. Eklentide emekliyordu; burada
 * ayakta durur (animasyonlar dik duruşa göre yeniden yazıldı, model titanın kutusunun üstüne çekildi), ense ve binici başın
 * arkasında. Kutusu 14x70 (eğilince 14x53), Kurucu II'nin hızlarıyla yürür ve koşar, eğilebilir. İki dev saldırı (5,7 ve 6 sn,
 * vuruş son yarım saniyede), menzil ve hasar 4,67 kat. 1 çığlık (18 sn, 4. saniyede çığlık sesi), 2 ezme, 3 yumruk
 * (eklentide hasarsızdı, burada hasarlı), 4 buhar, 5 dev tekme, 6 patlama, 8 cehennem sıcağı, 9 emir modu. Can 1000.
 */
public class YmirTitan extends ShifterTitan implements KurucuEmir.Founder {
    private static final EntityDimensions DIMENSIONS = EntityDimensions.scalable(14.0F, 70.0F);
    private static final EntityDimensions CROUCHING_DIMS = EntityDimensions.scalable(14.0F, 53.0F);
    /** Modelin ensesi (titanın kutusunun üstüne çekilmiş halde): 113,6 blok yukarıda, başın 6,9 blok arkasında. */
    private static final double NAPE_HEIGHT = 1817.90275 / 16.0, NAPE_BACK = (-585.47068 + 696.0) / 16.0;
    /** Eğilince ense yaklaşık 20 blok alçalır, 17 blok öne gelir. */
    private static final double CROUCH_DROP = 20.0, CROUCH_FORWARD = 17.0;
    private static final int ATTACK_1_TICKS = 114, ATTACK_2_TICKS = 120, FINAL_HIT_WINDOW = 10;
    private static final int SCREAM_TICKS = 361, SCREAM_SOUND_AT = 281, SMASH_TICKS = 159, PUNCH_TICKS = 148;
    /** Ezme: kollar 3. saniyede havada, 5,5. saniyede yerde. Yumruk: sol kol 5. saniyede önde. */
    private static final int SMASH_HIT = 110, PUNCH_HIT = 100;
    public static final int SMASH_NUM = 20, PUNCH_NUM = 21;

    private static final EntityDataAccessor<Boolean> SCREAMING = SynchedEntityData.defineId(YmirTitan.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Integer> STEAM_END = SynchedEntityData.defineId(YmirTitan.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> KICK_END = SynchedEntityData.defineId(YmirTitan.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> BLAST_END = SynchedEntityData.defineId(YmirTitan.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> FOUNDING_STATE = SynchedEntityData.defineId(YmirTitan.class, EntityDataSerializers.INT);

    private static final RawAnimation IDLE = RawAnimation.begin().thenLoop("idle");
    private static final RawAnimation WALK = RawAnimation.begin().thenLoop("walk");
    private static final RawAnimation RUN = RawAnimation.begin().thenLoop("run");
    private static final RawAnimation CROUCH_IDLE = RawAnimation.begin().thenLoop("crouchidle");
    private static final RawAnimation CROUCH_WALK = RawAnimation.begin().thenLoop("crouchwalk");
    private static final RawAnimation DISMOUNT = RawAnimation.begin().thenLoop("dismount");
    private static final RawAnimation ATTACK_1 = RawAnimation.begin().thenPlayAndHold("attack");
    private static final RawAnimation ATTACK_2 = RawAnimation.begin().thenPlayAndHold("attack2");
    private static final RawAnimation SCREAM = RawAnimation.begin().thenPlayAndHold("scream");
    private static final RawAnimation SMASH = RawAnimation.begin().thenPlayAndHold("skill1_smash");
    private static final RawAnimation PUNCH = RawAnimation.begin().thenPlayAndHold("skill2_punch");
    private static final RawAnimation GIANT_KICK = RawAnimation.begin().thenPlayAndHold("giant_kick");
    private static final RawAnimation VENT_ROAR = RawAnimation.begin().thenPlayAndHold("vent_roar");

    private final FoundingAbilities founding = new FoundingAbilities();
    private int screamTicks, dimsKey = -1;

    public YmirTitan(EntityType<? extends Monster> type, Level level) {
        super(type, level);
    }

    public static AttributeSupplier.Builder createYmirAttributes() {
        return createAttributes().add(Attributes.MAX_HEALTH, 1000.0);
    }

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        entityData.define(SCREAMING, false);
        entityData.define(STEAM_END, 0);
        entityData.define(KICK_END, 0);
        entityData.define(BLAST_END, 0);
        entityData.define(FOUNDING_STATE, 0);
    }

    // ---------- Tür ayarları ----------

    @Override
    public String titanName() {
        return "Ymir Kurucu Titanı";
    }

    @Override
    public String modelName() {
        return "ymirfounding";
    }

    @Override
    public float visualHeight() {
        return 132.0F;
    }

    @Override
    public float cameraHeight() {
        return 70.0F;
    }

    @Override
    protected double configHealth() {
        return KbConfig.d(KbConfig.HP_YMIR);
    }

    @Override
    protected int napeHits() {
        return 3;
    }

    /** Kurucu II (Eren'in Kurucu Titanı) ile aynı hızlar: yürüme 0,3, koşma 0,85. */
    @Override
    protected double walkSpeed() {
        return 0.3;
    }

    @Override
    protected double runSpeed() {
        return bonus(B_AWAKE) ? 1.0 : 0.85;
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
            case 2 -> ATTACK_2_TICKS;
            case SMASH_NUM -> SMASH_TICKS;
            case PUNCH_NUM -> PUNCH_TICKS;
            default -> ATTACK_1_TICKS;
        };
    }

    @Override
    protected int attackEffectTick(int attack) {
        return switch (attack) {
            case SMASH_NUM -> SMASH_HIT;
            case PUNCH_NUM -> PUNCH_HIT;
            default -> attackTicks(attack) - FINAL_HIT_WINDOW;
        };
    }

    @Override
    protected float damageMultiplier() {
        return 4.6666665F;
    }

    @Override
    protected double reachScale() {
        return 4.666666666666667;
    }

    @Override
    protected boolean canCrouch() {
        return true;
    }

    /** Binici ensede (başın arkası); eğilince ense alçalıp öne gelir. */
    @Override
    protected double riderHeight(boolean dismounting) {
        return NAPE_HEIGHT - (isTitanCrouching() ? CROUCH_DROP : 0.0);
    }

    @Override
    protected double riderForward(boolean dismounting) {
        return -NAPE_BACK + (isTitanCrouching() ? CROUCH_FORWARD : 0.0);
    }

    /** Model 696 piksel geri çekildiği için kemiklerin z'si buna göre. */
    @Override
    protected Vec3 napeModel() {
        return new Vec3(0.0, NAPE_HEIGHT, NAPE_BACK);
    }

    @Override
    protected Vec3 eyeModel() {
        return new Vec3(0.0, 1949.60775 / 16.0, (-811.25068 + 696.0) / 16.0);
    }

    @Override
    protected Vec3 mouthModel() {
        return new Vec3(-141.3211 / 16.0, 896.83434 / 16.0, (-699.80514 + 696.0) / 16.0);
    }

    /** Çıkış duruşunda titan kullanıcısı tam ensede durur. */
    @Override
    protected Vec3 dismountRiderPos(net.minecraft.world.entity.Entity rider) {
        if (!isShifter(rider)) return null;
        return new Vec3(nape.getX(), nape.getY() + nape.getBbHeight() / 2.0 - 1.5, nape.getZ());
    }

    @Override
    public String grabBoneName() {
        return "grab_hitbox";
    }

    @Override
    protected float partSize() {
        return 4.666667F;
    }

    @Override
    protected boolean fullBodyAttack(int num) {
        return num == SMASH_NUM || num == PUNCH_NUM;
    }

    @Override
    protected float attackStamina(int num) {
        return fullBodyAttack(num) ? KbConfig.f(KbConfig.ST_ABILITY) : KbConfig.f(KbConfig.ST_HIT);
    }

    /** DAoT: Çene ailesi kaçınamaz. */
    @Override
    public boolean canDodge() {
        return false;
    }

    @Override
    public EntityDimensions getDimensions(Pose pose) {
        if (entityData == null) return DIMENSIONS;
        return isTitanCrouching() || isDismounting() ? CROUCHING_DIMS : DIMENSIONS;
    }

    @Override
    public void tick() {
        super.tick();
        int key = (isTitanCrouching() ? 2 : 0) | (isDismounting() ? 1 : 0);
        if (key != dimsKey) {
            dimsKey = key;
            refreshDimensions();
        }
    }

    @Override
    public double commandRange() {
        return KbConfig.d(KbConfig.CMD_RANGE_YMIR);
    }


    // ---------- Durumlar ----------

    public boolean isScreaming() {
        return entityData.get(SCREAMING);
    }

    /** Eklenti isUsingSpecialAbility: çığlık, ezme ya da yumruk. */
    public boolean isUsingSpecialAbility() {
        return isScreaming() || (isTitanAttacking() && fullBodyAttack(attackNumber()));
    }

    @Override
    protected boolean riddenInputBlocked() {
        return isUsingSpecialAbility();
    }

    @Override
    protected boolean jumpBlocked() {
        return isUsingSpecialAbility();
    }

    // ---------- Girdiler ----------

    @Override
    public void triggerAttack() {
        if (isUsingSpecialAbility()) return;
        super.triggerAttack();
    }

    @Override
    public void ability(ServerPlayer player, int slot, int target) {
        if (level().isClientSide()) return;
        if (slot == 9) {
            KurucuEmir.toggleHud(player);
            return;
        }
        if (KurucuEmir.hudOpen(player) && slot <= 8) {
            KurucuEmir.command(player, slot);
            return;
        }
        if (knockedInput()) return;
        if (founding.trigger(this, slot)) return;
        if (slot < 1 || slot > 3 || isDefeated() || isTransforming() || isDismounting() || isTitanAttacking() || isUsingSpecialAbility()) return;
        if (slot == 1) {
            screamTicks = SCREAM_TICKS;
            entityData.set(SCREAMING, true);
            roarFreeze();
        } else {
            int num = slot == 2 ? SMASH_NUM : PUNCH_NUM;
            beginAttack(num, attackTicks(num));
        }
    }

    // ---------- Vuruş anı ----------

    @Override
    protected void attackImpact(int num) {
        if (num == SMASH_NUM) {
            smash();
            drainStamina(attackStamina(num));
            return;
        }
        if (num == PUNCH_NUM) {
            punch();
            drainStamina(attackStamina(num));
            return;
        }
        super.attackImpact(num);
    }

    private Vec3 forward() {
        double yaw = Math.toRadians(getYRot());
        return new Vec3(-Math.sin(yaw), 0.0, Math.cos(yaw));
    }

    private boolean skip(LivingEntity e) {
        if (e == this || !e.isAlive() || e.getVehicle() == this || isShifter(e)) return true;
        return e instanceof Player && e.getVehicle() instanceof ShifterTitan;
    }

    /** Ezme: iki yumruk önündeki yere iner; 35 blok içindeki her şey ezilir. */
    private void smash() {
        if (!(level() instanceof ServerLevel sl)) return;
        Vec3 center = position().add(forward().scale(45.0));
        double radius = 35.0;
        AABB box = new AABB(center.x - radius, getY() - 6.0, center.z - radius, center.x + radius, getY() + 30.0, center.z + radius);
        for (LivingEntity target : sl.getEntitiesOfClass(LivingEntity.class, box)) {
            if (skip(target)) continue;
            Vec3 to = target.position().subtract(center);
            if (to.horizontalDistance() > radius) continue;
            if (target instanceof PureTitan pure) {
                pure.napeKill(this);
                continue;
            }
            Vec3 dir = to.horizontalDistanceSqr() < 1.0E-4 ? forward() : new Vec3(to.x, 0.0, to.z).normalize();
            if (target instanceof ShifterTitan other) {
                other.hurt(damageSources().mobAttack(this), 120.0F);
                other.setPendingKnockback(dir.scale(6.0).add(0.0, 3.0, 0.0));
                other.applyHitSlow(20);
                other.triggerHitReaction(this, true, false);
            } else {
                target.hurt(damageSources().mobAttack(this), 60.0F);
                target.setDeltaMovement(target.getDeltaMovement().add(dir.x * 3.0, 1.5, dir.z * 3.0));
                target.hurtMarked = true;
            }
            level().playSound(null, target.getX(), target.getY(), target.getZ(), Titans.sound("shifter.flesh_hit"), SoundSource.HOSTILE,
                    8.0F, 0.8F + random.nextFloat() * 0.1F);
        }
        level().playSound(null, center.x, getY(), center.z, SoundEvents.GENERIC_EXPLODE, SoundSource.HOSTILE, 12.0F, 0.4F);
        sl.sendParticles(ParticleTypes.EXPLOSION_EMITTER, center.x, getY() + 2.0, center.z, 6, 14.0, 2.0, 14.0, 0.0);
        sl.sendParticles(ParticleTypes.CLOUD, center.x, getY() + 2.0, center.z, 80, 18.0, 3.0, 18.0, 0.15);
        impactShake(1.0F);
    }

    /** Yumruk: sol kol önüne savrulur; 70 blok içinde önündeki her şeye vurur. */
    private void punch() {
        if (!(level() instanceof ServerLevel sl)) return;
        Vec3 fwd = forward();
        AABB box = getBoundingBox().inflate(70.0, 40.0, 70.0);
        for (LivingEntity target : sl.getEntitiesOfClass(LivingEntity.class, box)) {
            if (skip(target)) continue;
            Vec3 to = target.position().subtract(position());
            if (to.horizontalDistance() >= 70.0 || new Vec3(to.x, 0.0, to.z).normalize().dot(fwd) <= 0.5) continue;
            if (!clearPath(target)) continue; // arada blok varsa değmez
            if (target instanceof PureTitan pure) {
                pure.napeKill(this);
                continue;
            }
            if (target instanceof ShifterTitan other) {
                other.hurt(damageSources().mobAttack(this), 150.0F);
                other.setPendingKnockback(fwd.scale(8.0).add(0.0, 3.0, 0.0));
                other.applyHitSlow(20);
                other.triggerHitReaction(this, true, false);
            } else {
                target.hurt(damageSources().mobAttack(this), 60.0F);
                target.setDeltaMovement(target.getDeltaMovement().add(fwd.x * 4.0, 2.0, fwd.z * 4.0));
                target.hurtMarked = true;
            }
            level().playSound(null, target.getX(), target.getY(), target.getZ(), Titans.sound("shifter.flesh_impact_4"), SoundSource.HOSTILE,
                    8.0F, 0.9F);
        }
        Vec3 at = position().add(fwd.scale(40.0));
        level().playSound(null, at.x, getY() + 20.0, at.z, SoundEvents.GENERIC_EXPLODE, SoundSource.HOSTILE, 8.0F, 0.5F);
        sl.sendParticles(ParticleTypes.EXPLOSION, at.x, getY() + 20.0, at.z, 12, 8.0, 6.0, 8.0, 0.1);
        impactShake(0.8F);
    }

    // ---------- Tik ----------

    @Override
    protected void tickAbilities() {
        if (isScreaming()) {
            if (--screamTicks <= 0 || isDismounting() || isDefeated()) {
                screamTicks = 0;
                entityData.set(SCREAMING, false);
            } else if (screamTicks == SCREAM_SOUND_AT) {
                level().playSound(null, getX(), getY() + NAPE_HEIGHT, getZ(), Titans.sound("shifter.ymir_scream"), SoundSource.HOSTILE, 4.0F, 1.0F);
                // Kurucu'nun çığlığı: menzildeki Eldianlar saf titana dönüşür
                if (getControllingPassenger() instanceof ServerPlayer founder) KurucuEmir.ymirScream(this, founder);
            }
        }
        founding.tick(this);
        int now = (int) level().getGameTime();
        syncEnd(STEAM_END, founding.steamCooldown(), now);
        syncEnd(KICK_END, founding.kickCooldown(), now);
        syncEnd(BLAST_END, founding.blastCooldown(), now);
        int state = (founding.steaming() ? 1 : 0) | (founding.kicking() ? 2 : 0) | (founding.heatActive() ? 4 : 0)
                | (founding.roaring() ? 8 : 0);
        if (entityData.get(FOUNDING_STATE) != state) entityData.set(FOUNDING_STATE, state);
    }

    private void syncEnd(EntityDataAccessor<Integer> key, int cooldown, int now) {
        int end = cooldown > 0 ? now + cooldown : 0;
        if (Math.abs(entityData.get(key) - end) > 2) entityData.set(key, end);
    }

    private int left(EntityDataAccessor<Integer> key) {
        int end = entityData.get(key);
        return end == 0 ? 0 : Math.max(0, end - (int) level().getGameTime());
    }

    public int steamCooldownLeft() {
        return left(STEAM_END);
    }

    public int kickCooldownLeft() {
        return left(KICK_END);
    }

    public int blastCooldownLeft() {
        return left(BLAST_END);
    }

    public int foundingState() {
        return entityData.get(FOUNDING_STATE);
    }

    // ---------- Animasyon (eklenti: tek denetleyici, geçiş 6) ----------

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "ymir_controller", 6, this::animationPredicate));
    }

    private PlayState animationPredicate(AnimationState<YmirTitan> state) {
        state.getController().setAnimationSpeed(1.0);
        if (isDismounting()) return state.setAndContinue(DISMOUNT);
        if (isScreaming()) return state.setAndContinue(SCREAM);
        // Başka gücün yetenekleri Ymir'in kendi animasyonlarıyla
        if (crossShielded()) return state.setAndContinue(CROUCH_IDLE);
        int cross = crossAnim();
        if (cross != 0) return state.setAndContinue(cross == CROSS_KICK ? GIANT_KICK : cross == CROSS_ROAR ? VENT_ROAR : SMASH);
        int fstate = foundingState();
        if ((fstate & 2) != 0) return state.setAndContinue(GIANT_KICK);
        if ((fstate & 8) != 0 && !isTitanAttacking()) return state.setAndContinue(VENT_ROAR);
        int num = attackNumber();
        if (isTitanAttacking() && num == SMASH_NUM) return state.setAndContinue(SMASH);
        if (isTitanAttacking() && num == PUNCH_NUM) return state.setAndContinue(PUNCH);
        if (isTitanAttacking()) return state.setAndContinue(num == 2 ? ATTACK_2 : ATTACK_1);
        if (isTitanCrouching()) return state.setAndContinue(isMoving() ? CROUCH_WALK : CROUCH_IDLE);
        if (isMoving()) return state.setAndContinue(isRunning() ? RUN : WALK);
        return state.setAndContinue(IDLE);
    }

    @Override
    public String markType() {
        return "founding";
    }
}
