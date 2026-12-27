package com.kesifbirligi;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.core.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.util.GeckoLibUtil;

import javax.annotation.Nullable;
import java.util.Optional;
import java.util.UUID;

/**
 * DAoT WarhammerSpikeEntity: Savaş Çekici'nin kristal dikeni. Gecikmeyle yerden fırlar, bir süre durur ve geri çekilip
 * kaybolur (kalıcı değil). İçinden geçene 10 tikte bir 6 hasar (titanlara 12) ve yavaşlık verir. Diken tarlası sadece
 * hareket edenlere batar. Dev diken (saplama) bir canlıyı tepesinde tutar.
 */
public class SavasDiken extends Entity implements GeoEntity {
    public static final int THORN = 0, FIELD = 1, IMPALE = 2;
    private static final EntityDataAccessor<Float> HEIGHT = SynchedEntityData.defineId(SavasDiken.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> WIDTH = SynchedEntityData.defineId(SavasDiken.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> TILT_X = SynchedEntityData.defineId(SavasDiken.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> TILT_Z = SynchedEntityData.defineId(SavasDiken.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> ROTATION = SynchedEntityData.defineId(SavasDiken.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Integer> DELAY = SynchedEntityData.defineId(SavasDiken.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> KIND = SynchedEntityData.defineId(SavasDiken.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> LIFETIME = SynchedEntityData.defineId(SavasDiken.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> TARGET = SynchedEntityData.defineId(SavasDiken.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Optional<UUID>> OWNER = SynchedEntityData.defineId(SavasDiken.class, EntityDataSerializers.OPTIONAL_UUID);
    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
    private int totalAge;
    private boolean playedEmerge, playedRetract, dirComputed;
    private double dirX, dirY = 1.0, dirZ, lastFlingDist = -1.0;

    public SavasDiken(EntityType<?> type, Level level) {
        super(type, level);
        noCulling = true;
    }

    @Override
    protected void defineSynchedData() {
        entityData.define(HEIGHT, 1.0F);
        entityData.define(WIDTH, 1.0F);
        entityData.define(TILT_X, 0.0F);
        entityData.define(TILT_Z, 0.0F);
        entityData.define(ROTATION, 0.0F);
        entityData.define(DELAY, 0);
        entityData.define(KIND, THORN);
        entityData.define(LIFETIME, 0);
        entityData.define(TARGET, -1);
        entityData.define(OWNER, Optional.empty());
    }

    public void setProperties(float tiltX, float tiltZ, float height, float width) {
        entityData.set(TILT_X, tiltX);
        entityData.set(TILT_Z, tiltZ);
        entityData.set(HEIGHT, height);
        entityData.set(WIDTH, width);
        refreshDimensions();
    }

    public void setDelay(int ticks) {
        entityData.set(DELAY, ticks);
    }

    public void setKind(int kind) {
        entityData.set(KIND, kind);
    }

    public void setLifetime(int ticks) {
        entityData.set(LIFETIME, ticks);
    }

    public void setImpaleTarget(int id) {
        entityData.set(TARGET, id);
    }

    public void setOwner(@Nullable UUID owner) {
        entityData.set(OWNER, Optional.ofNullable(owner));
    }

    public float spikeHeight() {
        return entityData.get(HEIGHT);
    }

    public float spikeWidth() {
        return entityData.get(WIDTH);
    }

    public float tiltX() {
        return entityData.get(TILT_X);
    }

    public float tiltZ() {
        return entityData.get(TILT_Z);
    }

    public float rotation() {
        return entityData.get(ROTATION);
    }

    public int kind() {
        return entityData.get(KIND);
    }

    public boolean isImpale() {
        return kind() == IMPALE;
    }

    public boolean isField() {
        return kind() == FIELD;
    }

    /** Gecikme bitene kadar -1. */
    public int spikeAge() {
        int delay = entityData.get(DELAY);
        return totalAge < delay ? -1 : totalAge - delay;
    }

    public int maxAge() {
        int custom = entityData.get(LIFETIME);
        return custom > 0 ? custom : isImpale() ? 270 : 320;
    }

    public int shrinkStart() {
        int custom = entityData.get(LIFETIME);
        return custom > 0 ? (int) (custom * 0.875) : isImpale() ? 230 : 280;
    }

    public int growTicks() {
        return isImpale() ? 35 : 12;
    }

    /** DAoT computeHeightScale: yaylanarak büyür, sonunda doğrusal küçülür. */
    public float heightScale(float partialTick) {
        int age = spikeAge();
        if (age < 0) return 0.0F;
        float a = age + partialTick;
        int grow = growTicks(), shrink = shrinkStart(), max = maxAge();
        float s;
        if (a < grow) {
            float t = a / grow;
            s = (float) (1.0 - Math.exp(-4.0 * t) * Math.cos(t * Math.PI * 1.5));
        } else if (a > shrink) {
            s = Math.max(0.0F, 1.0F - (a - shrink) / (float) (max - shrink));
        } else {
            s = 1.0F;
        }
        return Mth.clamp(s, 0.0F, 1.3F);
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (HEIGHT.equals(key) || WIDTH.equals(key)) refreshDimensions();
    }

    @Override
    public EntityDimensions getDimensions(Pose pose) {
        float w = spikeWidth(), h = spikeHeight();
        if (w > 0.01F && h > 0.01F) return EntityDimensions.scalable(w, h);
        return super.getDimensions(pose);
    }

    @Override
    public void tick() {
        super.tick();
        totalAge++;
        int age = spikeAge();
        if (age >= maxAge()) {
            if (!level().isClientSide()) {
                releaseTarget();
                discard();
            }
            return;
        }
        if (!(level() instanceof ServerLevel sl)) return;
        if (age == 0 && !playedEmerge) {
            playedEmerge = true;
            sl.playSound(null, getX(), getY(), getZ(), SoundEvents.STONE_BREAK, SoundSource.HOSTILE, 6.0F, 0.7F + random.nextFloat() * 0.4F);
            sl.playSound(null, getX(), getY(), getZ(), SoundEvents.POINTED_DRIPSTONE_LAND, SoundSource.HOSTILE, 6.0F, 0.5F);
            sl.playSound(null, getX(), getY(), getZ(), Titans.sound("shifter.flesh_impact"), SoundSource.HOSTILE, 6.0F, 0.5F + random.nextFloat() * 0.2F);
            // DAoT spawnEmergeParticles: zeminden toz ve biraz bulut
            BlockState ground = sl.getBlockState(blockPosition().below());
            if (ground.isAir()) ground = sl.getBlockState(blockPosition().below(2));
            if (!ground.isAir()) {
                sl.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, ground), getX(), getY(), getZ(), 40, 0.8, 0.5, 0.8, 0.15);
            }
            sl.sendParticles(ParticleTypes.CLOUD, getX(), getY() + 0.5, getZ(), 5, 0.5, 0.3, 0.5, 0.02);
            // DAoT WarhammerSpikeRenderer: saplama dikeninde spike_emerge efekti
            if (isImpale()) AaaFx.play(sl, "spike_emerge", getX(), getY(), getZ(), 1.0F);
        }
        computeDirection();
        if (age >= 0 && age <= growTicks() && sl.getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING)) flingBlocks(sl, age);
        if (age == shrinkStart() && !playedRetract) {
            playedRetract = true;
            sl.playSound(null, getX(), getY(), getZ(), SoundEvents.STONE_BREAK, SoundSource.HOSTILE, 5.0F, 0.9F + random.nextFloat() * 0.3F);
            sl.playSound(null, getX(), getY(), getZ(), SoundEvents.POINTED_DRIPSTONE_LAND, SoundSource.HOSTILE, 5.0F, 0.5F);
        }
        if (age > 0 && age < shrinkStart() && (age + getId()) % 10 == 0) damageNearby(sl, age);
        if (isImpale() && age >= 0) tickImpale(sl, age);
    }

    /** DAoT computeSpikeDirection: eğimden dikenin uzandığı yön. */
    private void computeDirection() {
        if (dirComputed) return;
        dirComputed = true;
        double ax = Math.toRadians(tiltX()), az = Math.toRadians(tiltZ());
        dirX = -Math.cos(ax) * Math.sin(az);
        dirY = Math.cos(ax) * Math.cos(az);
        dirZ = Math.sin(ax);
    }

    /** DAoT flingBlocksDuringGrowth: ucu ilerledikçe yolundaki blokları savurur (dev diken yarısını sadece kırar). */
    private void flingBlocks(ServerLevel sl, int age) {
        float g = Math.min(1.0F, age / (float) growTicks());
        float scale = Mth.clamp((float) (1.0 - Math.exp(-4.0 * g) * Math.cos(g * Math.PI * 1.5)), 0.0F, 1.3F);
        double tip = spikeHeight() * scale;
        if (lastFlingDist < 0.0) lastFlingDist = 0.0;
        int radius = Math.max(1, Mth.ceil(spikeWidth() / 2.0F) + 1);
        boolean impale = isImpale();
        for (double step = lastFlingDist + 1.0; step <= tip; step += 1.0) {
            int bx = Mth.floor(getX() + dirX * step), by = Mth.floor(getY() + dirY * step), bz = Mth.floor(getZ() + dirZ * step);
            for (int dx = -radius; dx <= radius; dx++) {
                for (int dz = -radius; dz <= radius; dz++) {
                    if (dx * dx + dz * dz > radius * radius) continue;
                    BlockPos pos = new BlockPos(bx + dx, by, bz + dz);
                    BlockState st = sl.getBlockState(pos);
                    if (st.isAir() || st.getDestroySpeed(sl, pos) < 0.0F || st.is(BlockTags.WITHER_IMMUNE) || st.getBlock() instanceof LiquidBlock) continue;
                    double fx = dx == 0 ? (random.nextDouble() - 0.5) * 2.0 : dx;
                    double fz = dz == 0 ? (random.nextDouble() - 0.5) * 2.0 : dz;
                    if (impale && random.nextBoolean()) {
                        sl.removeBlock(pos, false);
                        continue;
                    }
                    double force = impale ? 1.5 : 0.5;
                    sl.removeBlock(pos, false);
                    double vx = fx * force * (1.0 + random.nextDouble() * 0.5) + (random.nextDouble() - 0.5) * 0.3;
                    double vy = 0.5 + random.nextDouble() * 0.8;
                    double vz = fz * force * (1.0 + random.nextDouble() * 0.5) + (random.nextDouble() - 0.5) * 0.3;
                    CosmeticDebris.fling(sl, pos, st, vx, vy, vz, 1, false);
                }
            }
        }
        lastFlingDist = tip;
    }

    private boolean isOwnerSide(Entity e) {
        UUID owner = entityData.get(OWNER).orElse(null);
        if (owner == null) return false;
        if (e.getUUID().equals(owner)) return true;
        // Sahibin hangi titan bedeninde olursa olsun (başka gücün dikenleri) titanı ve titanındaki kimse vurulmaz
        if (e instanceof ShifterTitan t && owner.equals(t.getShifter())) return true;
        return e.getVehicle() instanceof ShifterTitan t && owner.equals(t.getShifter());
    }

    /** Hasarın sahibi: diken sahibinin titanı (ya da kendisi), yorgun düşeni öldürünce güç ona geçsin. */
    private net.minecraft.world.damagesource.DamageSource spikeDamage() {
        UUID owner = entityData.get(OWNER).orElse(null);
        net.minecraft.world.entity.player.Player p = owner == null ? null : level().getPlayerByUUID(owner);
        if (p == null) return damageSources().generic();
        if (p.getVehicle() instanceof ShifterTitan t && owner.equals(t.getShifter())) return damageSources().mobAttack(t);
        // Titandan inmişse de oyuncuya yazılmaz (MCA köylü ölümlerini oyuncuya sayar): boş bedene ya da sahipsiz
        if (p instanceof net.minecraft.server.level.ServerPlayer sp) {
            ShifterTitan body = ShifterTitan.awayBody(sp);
            if (body != null) return damageSources().mobAttack(body);
        }
        return damageSources().generic();
    }

    /** DAoT damageAndSlowNearbyEntities. */
    private void damageNearby(ServerLevel sl, int age) {
        float half = spikeWidth() / 2.0F;
        float h = spikeHeight() * heightScale(0.0F);
        AABB box = new AABB(getX() - half, getY() - 1.0, getZ() - half, getX() + half, getY() + h, getZ() + half);
        boolean field = isField();
        for (LivingEntity target : sl.getEntitiesOfClass(LivingEntity.class, box)) {
            if (isOwnerSide(target)) continue;
            if (target instanceof ShifterTitan t && t.isImpaled() || target.getVehicle() instanceof ShifterTitan v && v.isImpaled()) continue;
            boolean shifter = target instanceof ShifterTitan;
            boolean pure = target instanceof PureTitan;
            if (field) {
                boolean moving = shifter ? ((ShifterTitan) target).isMoving() : target.getDeltaMovement().horizontalDistanceSqr() > 0.001;
                if (!moving) continue;
            }
            target.hurt(spikeDamage(), shifter ? 12.0F : 6.0F);
            if (field) {
                target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 20, 9, false, false));
            } else {
                target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, shifter ? 60 : 40, 3, false, false));
                if (target instanceof Player || pure) target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 2, 255, false, false));
            }
            sl.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.REDSTONE_BLOCK.defaultBlockState()), target.getX(),
                    target.getY() + target.getBbHeight() * 0.5, target.getZ(), 8, 0.3, 0.3, 0.3, 0.05);
            if (!isImpale() && (age + getId()) % 50 < 10) {
                sl.playSound(null, target.getX(), target.getY(), target.getZ(), Titans.sound("shifter.flesh_impact_light"), SoundSource.HOSTILE,
                        4.0F, 1.1F + random.nextFloat() * 0.3F);
            }
        }
    }

    /** DAoT: saplanan canlı dikenin tepesinde tutulur; diken %70 küçülünce bırakılır. */
    private void tickImpale(ServerLevel sl, int age) {
        if (age <= 35) entityData.set(ROTATION, rotation() + 0.5F);
        if (age > 0 && age <= 35) spawnMiniSpike(sl, age);
        int id = entityData.get(TARGET);
        if (id < 0 || !(sl.getEntity(id) instanceof LivingEntity target) || !target.isAlive()) return;
        int shrink = shrinkStart(), max = maxAge();
        float hScale;
        if (age > shrink) {
            float t = (age - shrink) / (float) (max - shrink);
            if (t >= 0.7F) {
                releaseTarget();
                target.setDeltaMovement(0.0, 0.1, 0.0);
                target.hurtMarked = true;
                return;
            }
            hScale = 1.0F - t;
        } else {
            float g = Math.min(1.0F, age / 35.0F);
            hScale = Mth.clamp((float) (1.0 - Math.exp(-4.0 * g) * Math.cos(g * Math.PI * 1.5)), 0.0F, 1.3F);
        }
        float height = spikeHeight() * hScale;
        double yaw = Math.toRadians(target.getYRot());
        double bx = getX() + Math.sin(yaw) * 2.5, bz = getZ() - Math.cos(yaw) * 2.5;
        target.setPos(bx, getY() + height - 19.0, bz);
        target.setDeltaMovement(Vec3.ZERO);
        target.hurtMarked = true;
        target.fallDistance = 0.0F;
        target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 5, 255, false, false));
        if (target instanceof ShifterTitan t && !t.isImpaled()) t.setImpaled(true);
        if (target.getControllingPassenger() instanceof Player p) p.hurtMarked = true;
        // Saplanan her 2 saniyede bir hasar alır: titanlar 40, diğerleri 10 (oyuncular en çok 8)
        if (age > 35 && age % 40 == 0) {
            java.util.UUID owner = entityData.get(OWNER).orElse(null);
            net.minecraft.world.entity.player.Player op = owner == null ? null : sl.getPlayerByUUID(owner);
            Entity source = op != null && op.getVehicle() instanceof ShifterTitan ot ? ot : op;
            float dmg = target instanceof ShifterTitan ? 40.0F : target instanceof Player ? 8.0F : 10.0F;
            target.hurt(source instanceof LivingEntity le ? sl.damageSources().mobAttack(le) : sl.damageSources().generic(), dmg);
        }
        if (age % 5 == 0) {
            sl.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.REDSTONE_BLOCK.defaultBlockState()), target.getX(), target.getY(),
                    target.getZ(), 5, 0.3, 0.3, 0.3, 0.02);
        }
    }

    /** DAoT: dev diken büyürken gövdesinden sarmal halinde dışa eğik mini dikenler fırlar. */
    private void spawnMiniSpike(ServerLevel sl, int age) {
        float main = (float) Math.toRadians(rotation());
        float baseR = spikeWidth() / 2.0F, topR = baseR * 0.06F;
        float frac = Math.min(age / 35.0F, 0.9F);
        double sy = getY() + spikeHeight() * frac;
        float spiral = main + frac * ((float) Math.PI * 8.0F);
        float r = baseR + (topR - baseR) * frac;
        SavasDiken mini = KesifBirligi.WARHAMMER_SPIKE.get().create(sl);
        if (mini == null) return;
        mini.moveTo(getX() + Math.cos(spiral) * r, sy, getZ() + Math.sin(spiral) * r, 0.0F, 0.0F);
        float outward = 60.0F + random.nextFloat() * 20.0F;
        mini.setProperties((float) (Math.sin(spiral) * outward), (float) (-Math.cos(spiral) * outward),
                2.0F + (1.0F - frac) * 2.0F, 0.4F + (1.0F - frac) * 0.3F);
        mini.setDelay(0);
        mini.setOwner(entityData.get(OWNER).orElse(null));
        mini.setLifetime(270 - age);
        sl.addFreshEntity(mini);
    }

    private void releaseTarget() {
        int id = entityData.get(TARGET);
        if (id < 0) return;
        if (level().getEntity(id) instanceof ShifterTitan t) t.setImpaled(false);
        entityData.set(TARGET, -1);
    }

    @Override
    public void remove(RemovalReason reason) {
        if (!level().isClientSide()) releaseTarget();
        super.remove(reason);
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        return false;
    }

    @Override
    public boolean isPickable() {
        return false;
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    /** Diken tarlası dışındakiler katıdır (üstüne çıkılır, içinden geçilmez). */
    @Override
    public boolean canBeCollidedWith() {
        return !isField() && spikeAge() >= 0;
    }

    @Override
    public boolean isNoGravity() {
        return true;
    }

    @Override
    public AABB getBoundingBoxForCulling() {
        if (isImpale()) return new AABB(getX() - 50.0, getY() - 10.0, getZ() - 50.0, getX() + 50.0, getY() + 120.0, getZ() + 50.0);
        float half = spikeWidth() / 2.0F + 1.0F;
        float h = spikeHeight() + 2.0F;
        return new AABB(getX() - half, getY() - 1.0, getZ() - half, getX() + half, getY() + h, getZ() + half);
    }

    @Override
    public boolean shouldRenderAtSqrDistance(double distance) {
        return distance < (isImpale() ? 262144.0 : 16384.0);
    }

    @Override
    public boolean shouldBeSaved() {
        return false;
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return cache;
    }
}
