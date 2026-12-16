package com.kesifbirligi;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.Pose;
import net.minecraftforge.entity.PartEntity;

/** Titanın ensesi veya gözü. Vurulunca titana iletilir (Ender Ejderhası parçaları gibi). */
public class TitanPart extends PartEntity<PureTitan> {
    public final boolean nape;
    private EntityDimensions size;

    public TitanPart(PureTitan parent, boolean nape, float size) {
        super(parent);
        this.nape = nape;
        this.size = EntityDimensions.scalable(size, size);
        refreshDimensions();
    }

    public void resize(float s) {
        size = EntityDimensions.scalable(s, s);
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
        return !isInvulnerableTo(source) && getParent().hurtPart(this, source, amount);
    }

    @Override
    public boolean is(Entity entity) {
        return this == entity || getParent() == entity;
    }

    @Override
    public EntityDimensions getDimensions(Pose pose) {
        return size;
    }

    @javax.annotation.Nullable
    @Override
    public net.minecraft.world.item.ItemStack getPickResult() {
        return null;
    }

    @Override
    public boolean shouldBeSaved() {
        return false;
    }
}
