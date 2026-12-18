package com.kesifbirligi;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.core.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.util.GeckoLibUtil;

import javax.annotation.Nullable;
import java.util.Optional;
import java.util.UUID;

/**
 * DAoT CrystalShellWarhammerEntity: Savaş Çekici Titanı'nın kullanıcısı dönüştüğü yerde bu kristalin içinde kalır.
 * Kırılmaz; titanı yoksa bir saniyede kaybolur.
 */
public class KristalKabuk extends Entity implements GeoEntity {
    private static final EntityDataAccessor<Integer> PARENT = SynchedEntityData.defineId(KristalKabuk.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Optional<UUID>> SHIFTER = SynchedEntityData.defineId(KristalKabuk.class, EntityDataSerializers.OPTIONAL_UUID);
    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
    private int parentMissing;

    public KristalKabuk(EntityType<?> type, Level level) {
        super(type, level);
        noPhysics = true;
        noCulling = true;
    }

    @Override
    protected void defineSynchedData() {
        entityData.define(PARENT, -1);
        entityData.define(SHIFTER, Optional.empty());
    }

    public int parentId() {
        return entityData.get(PARENT);
    }

    public void setParentId(int id) {
        entityData.set(PARENT, id);
    }

    @Nullable
    public UUID shifter() {
        return entityData.get(SHIFTER).orElse(null);
    }

    public void setShifter(@Nullable UUID id) {
        entityData.set(SHIFTER, Optional.ofNullable(id));
    }

    @Nullable
    public SavasCekiciTitan parent() {
        int id = parentId();
        return id != -1 && level().getEntity(id) instanceof SavasCekiciTitan t ? t : null;
    }

    @Override
    public void tick() {
        super.tick();
        setDeltaMovement(0.0, 0.0, 0.0);
        if (level().isClientSide()) return;
        if (parent() == null) {
            if (++parentMissing >= 20) discard();
        } else {
            parentMissing = 0;
        }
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

    @Override
    public boolean canBeCollidedWith() {
        return false;
    }

    @Override
    public boolean isNoGravity() {
        return true;
    }

    /** İp titana kadar uzandığı için uzaktan da çizilir. */
    @Override
    public AABB getBoundingBoxForCulling() {
        return super.getBoundingBoxForCulling().inflate(200.0);
    }

    @Override
    public boolean shouldRenderAtSqrDistance(double distance) {
        return distance < 65536.0;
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
