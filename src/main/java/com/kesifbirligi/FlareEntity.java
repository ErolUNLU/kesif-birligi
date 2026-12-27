package com.kesifbirligi;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.ThrowableItemProjectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.network.NetworkHooks;

public class FlareEntity extends ThrowableItemProjectile {
    private static final EntityDataAccessor<Integer> COLOR =
            SynchedEntityData.defineId(FlareEntity.class, EntityDataSerializers.INT);
    private int life = 0;

    public FlareEntity(EntityType<? extends FlareEntity> type, Level level) {
        super(type, level);
    }

    public FlareEntity(Level level, LivingEntity owner, FlareColor color) {
        super(KesifBirligi.FLARE.get(), owner, level);
        entityData.set(COLOR, color.ordinal());
    }

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        entityData.define(COLOR, 0);
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("FlareColorId", entityData.get(COLOR));
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        entityData.set(COLOR, tag.getInt("FlareColorId"));
    }

    @Override
    protected Item getDefaultItem() {
        return Items.FIREWORK_ROCKET;
    }

    @Override
    protected float getGravity() {
        return life < 30 ? 0.018F : 0.005F;
    }

    @Override
    public Packet<ClientGamePacketListener> getAddEntityPacket() {
        return NetworkHooks.getEntitySpawningPacket(this);
    }

    @Override
    public void tick() {
        super.tick();
        life++;
        Vec3 v = getDeltaMovement();
        if (life > 30) {
            setDeltaMovement(v.x * 0.96, Math.max(-0.025, v.y * 0.95), v.z * 0.96);
        } else {
            setDeltaMovement(v.scale(0.99));
        }

        if (level().isClientSide()) {
            FlareColor c = FlareColor.byId(entityData.get(COLOR));
            for (int i = 0; i < 3; i++) {
                double t = i / 3.0;
                // Bu parçacıkta son üç değer hız değil, renktir
                level().addAlwaysVisibleParticle(KesifBirligi.SIGNAL_SMOKE.get(), true,
                        xo + (getX() - xo) * t, yo + (getY() - yo) * t, zo + (getZ() - zo) * t,
                        c.r, c.g, c.b);
            }
        } else if (life >= 190) {
            discard();
        }
    }

    @Override
    protected void onHitEntity(EntityHitResult hit) {
        super.onHitEntity(hit);
        if (!level().isClientSide()) {
            hit.getEntity().setSecondsOnFire(4);
            hit.getEntity().hurt(damageSources().thrown(this, getOwner()), KbConfig.f(KbConfig.FLARE_DAMAGE));
            boom();
            discard();
        }
    }

    @Override
    protected void onHitBlock(BlockHitResult hit) {
        super.onHitBlock(hit);
        if (!level().isClientSide()) {
            boom();
            if (life < 30) {
                discard();
            }
        }
    }

    private void boom() {
        level().playSound(null, getX(), getY(), getZ(), SoundEvents.FIREWORK_ROCKET_BLAST, SoundSource.PLAYERS, 1.2F, 1.0F);
    }
}
