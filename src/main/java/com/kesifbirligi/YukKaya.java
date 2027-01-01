package com.kesifbirligi;

import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/**
 * Yük Titanı'nın bıraktığı kaya (DAoT CartBoulderEntity): 3 blokluk, üstüne çıkılabilen katı bir engel.
 * 3 dakika sonra ya da oyuncu 5 kez vurunca veya patlamada ufalanır. Yük Titanı yanına gelip 2'ye basarak geri alabilir.
 */
public class YukKaya extends Entity {
    private static final EntityDataAccessor<Float> ROLL = SynchedEntityData.defineId(YukKaya.class, EntityDataSerializers.FLOAT);
    private static final int LIFETIME_TICKS = 3600, HITS_TO_BREAK = 5;
    private int age, hits;

    public YukKaya(EntityType<? extends YukKaya> type, Level level) {
        super(type, level);
    }

    public YukKaya(Level level, double x, double y, double z, float yaw, float roll) {
        this(KesifBirligi.CART_BOULDER.get(), level);
        setPos(x, y, z);
        setYRot(yaw);
        yRotO = yaw;
        entityData.set(ROLL, roll);
    }

    @Override
    protected void defineSynchedData() {
        entityData.define(ROLL, 0.0F);
    }

    public float roll() {
        return entityData.get(ROLL);
    }

    @Override
    public void tick() {
        super.tick();
        Vec3 motion = getDeltaMovement();
        if (!isNoGravity()) motion = motion.add(0.0, -0.08, 0.0);
        setDeltaMovement(motion);
        move(MoverType.SELF, motion);
        double friction = onGround() ? 0.5 : 0.98;
        setDeltaMovement(getDeltaMovement().multiply(friction, 0.98, friction));
        if (!level().isClientSide() && ++age >= LIFETIME_TICKS) crumble();
    }

    public void crumble() {
        if (level() instanceof ServerLevel sl) {
            double half = getBbHeight() * 0.5;
            sl.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.STONE.defaultBlockState()), getX(), getY() + half, getZ(),
                    120, half * 0.8, half * 0.5, half * 0.8, 0.15);
            level().playSound(null, getX(), getY(), getZ(), SoundEvents.STONE_BREAK, SoundSource.BLOCKS, 4.0F, 0.5F);
        }
        discard();
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (level().isClientSide() || isRemoved() || isInvulnerableTo(source)) return false;
        if (source.is(DamageTypeTags.IS_EXPLOSION)) {
            crumble();
            return true;
        }
        if (source.getEntity() instanceof Player) {
            level().playSound(null, getX(), getY(), getZ(), SoundEvents.STONE_HIT, SoundSource.BLOCKS, 2.0F, 0.6F);
            if (++hits >= HITS_TO_BREAK) crumble();
            return true;
        }
        return false;
    }

    @Override
    public boolean canBeCollidedWith() {
        return true;
    }

    @Override
    public boolean isPickable() {
        return !isRemoved();
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        age = tag.getInt("Age");
        hits = tag.getInt("Hits");
        entityData.set(ROLL, tag.getFloat("Roll"));
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        tag.putInt("Age", age);
        tag.putInt("Hits", hits);
        tag.putFloat("Roll", roll());
    }

    @Override
    public Packet<ClientGamePacketListener> getAddEntityPacket() {
        return new ClientboundAddEntityPacket(this);
    }
}
