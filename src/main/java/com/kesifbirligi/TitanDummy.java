package com.kesifbirligi;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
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

/**
 * DAoT titan eğitim mankeni: kızıltaşla döner, gözüne vurunca 5 sn durur, ensesine bıçakla vurunca sallanır.
 * Hiç hasar almaz, bıçak da aşınmaz (vuruş "tutmaz", sadece tepki verir).
 */
public class TitanDummy extends Mob implements GeoEntity {
    private static final RawAnimation SPIN = RawAnimation.begin().thenLoop("spin");
    private static final RawAnimation HIT = RawAnimation.begin().thenPlay("hit");
    private static final EntityDataAccessor<Boolean> SPINNING = SynchedEntityData.defineId(TitanDummy.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> EYE_STUNNED = SynchedEntityData.defineId(TitanDummy.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> NAPE_HIT = SynchedEntityData.defineId(TitanDummy.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Integer> NAPE_HIT_COUNT = SynchedEntityData.defineId(TitanDummy.class, EntityDataSerializers.INT);
    private static final int EYE_STUN_DURATION = 100, NAPE_HIT_DURATION = 11, SYNC_TIMEOUT = 10;
    /** Geo dosyasındaki nape_hitbox / eye_hitbox kemiklerinin pivotları (model uzayında, blok cinsinden). */
    private static final Vec3 NAPE_MODEL = new Vec3(-9.5 / 16.0, 166.5 / 16.0, 0.0), EYE_MODEL = new Vec3(-47.5 / 16.0, 181.5 / 16.0, 0.0);

    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
    public final Part nape, eye;
    private final Part[] parts;
    @Nullable
    private BlockPos center;
    private int eyeStunTimer, napeHitTimer, clientLastHitCount;
    /** İstemcinin modelden bildirdiği gerçek kemik konumları (dönerken de doğru yer). */
    private Vec3 syncedNape, syncedEye;
    private long lastSync = -100;

    public TitanDummy(EntityType<? extends Mob> type, Level level) {
        super(type, level);
        noCulling = true;
        setNoGravity(true);
        setNoAi(true);
        setPersistenceRequired();
        setInvulnerable(true);
        nape = new Part(this, true, 0.65F);
        eye = new Part(this, false, 0.8F);
        parts = new Part[]{nape, eye};
        setId(getId());
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH, 999.0).add(Attributes.MOVEMENT_SPEED, 0.0);
    }

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        entityData.define(SPINNING, false);
        entityData.define(EYE_STUNNED, false);
        entityData.define(NAPE_HIT, false);
        entityData.define(NAPE_HIT_COUNT, 0);
    }

    public void setCenter(BlockPos pos) {
        center = pos;
    }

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

    /** Model noktasının dünyadaki yeri (dönmüyorken; DAoT'un yedek konumu). */
    private Vec3 world(Vec3 model) {
        double a = Math.toRadians(180.0F - yBodyRot);
        double x = model.x * Math.cos(a) + model.z * Math.sin(a);
        double z = -model.x * Math.sin(a) + model.z * Math.cos(a);
        return position().add(x, model.y, z);
    }

    /** İstemci renderer'ı her karede kemik konumunu verir (yalnız istemcide). */
    public void setPartPositions(Vec3 napePos, Vec3 eyePos) {
        place(nape, napePos);
        place(eye, eyePos);
    }

    public void sync(Vec3 napePos, Vec3 eyePos) {
        if (napePos.distanceToSqr(position()) > 400.0 || eyePos.distanceToSqr(position()) > 400.0) return;
        syncedNape = napePos;
        syncedEye = eyePos;
        lastSync = level().getGameTime();
    }

    private static void place(Part part, Vec3 center) {
        double cy = center.y - part.getBbHeight() / 2.0;
        part.setPos(center.x, cy, center.z);
        part.xo = center.x;
        part.yo = cy;
        part.zo = center.z;
        part.xOld = center.x;
        part.yOld = cy;
        part.zOld = center.z;
    }

    @Override
    public void tick() {
        super.tick();
        setDeltaMovement(Vec3.ZERO);
        boolean fresh = syncedNape != null && level().getGameTime() - lastSync < SYNC_TIMEOUT;
        if (!level().isClientSide()) {
            place(nape, fresh ? syncedNape : world(NAPE_MODEL));
            place(eye, fresh ? syncedEye : world(EYE_MODEL));
        } else if (tickCount < 2 || nape.position().distanceToSqr(position()) > 400.0) {
            place(nape, world(NAPE_MODEL));
            place(eye, world(EYE_MODEL));
        }
        if (level().isClientSide()) return;
        if (center != null && !(level().getBlockState(center).getBlock() instanceof TitanDummyBlock)) {
            discard();
            return;
        }
        boolean redstone = center != null && level().hasNeighborSignal(center);
        if (napeHitTimer > 0 && --napeHitTimer == 0) entityData.set(NAPE_HIT, false);
        if (eyeStunTimer > 0 && --eyeStunTimer == 0) entityData.set(EYE_STUNNED, false);
        entityData.set(SPINNING, redstone && !entityData.get(EYE_STUNNED) && !entityData.get(NAPE_HIT));
    }

    void eyeStun() {
        entityData.set(EYE_STUNNED, true);
        eyeStunTimer = EYE_STUN_DURATION;
        level().playSound(null, getX(), getY(), getZ(), SoundEvents.PLAYER_ATTACK_CRIT, SoundSource.BLOCKS, 1.0F, 0.8F);
    }

    void napeHit() {
        entityData.set(NAPE_HIT, true);
        entityData.set(NAPE_HIT_COUNT, entityData.get(NAPE_HIT_COUNT) + 1);
        entityData.set(EYE_STUNNED, false);
        eyeStunTimer = 0;
        napeHitTimer = NAPE_HIT_DURATION;
        level().playSound(null, nape.getX(), nape.getY(), nape.getZ(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.BLOCKS, 1.0F, 1.0F);
        level().playSound(null, nape.getX(), nape.getY(), nape.getZ(), SoundEvents.PLAYER_ATTACK_STRONG, SoundSource.BLOCKS, 1.0F, 1.0F);
        level().playSound(null, nape.getX(), nape.getY(), nape.getZ(), Titans.sound("titan.slash"), SoundSource.PLAYERS, 0.5F, 1.0F);
    }

    /** Parçaya vuruş: sadece doldurulmuş bıçakla. Hiçbir zaman "isabet" sayılmaz, bıçak aşınmaz. */
    boolean hitPart(Part part, DamageSource source) {
        if (level().isClientSide() || !(source.getEntity() instanceof Player player)) return false;
        if (!BladeItem.isLoaded(player.getMainHandItem())) {
            player.displayClientMessage(Component.literal(part.isNape ? "§7Enseyi kesmek için bıçak kullan!" : "§7Gözlere vurmak için bıçak kullan!"), true);
            return false;
        }
        if (part.isNape) napeHit();
        else eyeStun();
        if (level() instanceof ServerLevel server) {
            server.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.SPRUCE_PLANKS.defaultBlockState()),
                    part.getX(), part.getY() + part.getBbHeight() / 2.0, part.getZ(), 15, 0.2, 0.2, 0.2, 0.1);
        }
        return false;
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        return false;
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public boolean removeWhenFarAway(double distance) {
        return false;
    }

    @Override
    public boolean canBeLeashed(Player player) {
        return false;
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        if (center != null) {
            tag.putInt("CenterX", center.getX());
            tag.putInt("CenterY", center.getY());
            tag.putInt("CenterZ", center.getZ());
        }
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.contains("CenterX")) center = new BlockPos(tag.getInt("CenterX"), tag.getInt("CenterY"), tag.getInt("CenterZ"));
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "controller", 0, this::predicate));
    }

    private PlayState predicate(AnimationState<TitanDummy> state) {
        AnimationController<TitanDummy> c = state.getController();
        if (entityData.get(NAPE_HIT)) {
            int count = entityData.get(NAPE_HIT_COUNT);
            if (count != clientLastHitCount) {
                clientLastHitCount = count;
                c.forceAnimationReset();
            }
            c.transitionLength(0);
            c.setAnimationSpeed(1.0);
            c.setAnimation(HIT);
            return PlayState.CONTINUE;
        }
        if (entityData.get(EYE_STUNNED)) {
            c.transitionLength(0);
            c.setAnimationSpeed(0.0);
            c.setAnimation(SPIN);
            return PlayState.CONTINUE;
        }
        if (entityData.get(SPINNING)) {
            c.transitionLength(5);
            c.setAnimationSpeed(1.0);
            c.setAnimation(SPIN);
            return PlayState.CONTINUE;
        }
        c.transitionLength(5);
        c.setAnimationSpeed(1.0);
        return PlayState.STOP;
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return cache;
    }

    /** Ense ya da göz vuruş kutusu. */
    public static class Part extends PartEntity<TitanDummy> {
        public final boolean isNape;
        private final EntityDimensions size;

        public Part(TitanDummy parent, boolean nape, float size) {
            super(parent);
            this.isNape = nape;
            this.size = EntityDimensions.fixed(size, size);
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
            return getParent().hitPart(this, source);
        }

        @Override
        public boolean is(Entity entity) {
            return this == entity || getParent() == entity;
        }

        @Override
        public EntityDimensions getDimensions(Pose pose) {
            return size;
        }

        @Nullable
        @Override
        public net.minecraft.world.item.ItemStack getPickResult() {
            return null;
        }

        @Override
        public boolean shouldBeSaved() {
            return false;
        }
    }

    /** İstemci kemik konumlarını sunucuya bildirir (DAoT HitboxBoneSyncPayload). */
    public static void handleSync(@Nullable ServerPlayer p, int id, Vec3 napePos, Vec3 eyePos) {
        if (p == null || !(p.level().getEntity(id) instanceof TitanDummy dummy) || dummy.distanceToSqr(p) > 4096.0) return;
        dummy.sync(napePos, eyePos);
    }
}
