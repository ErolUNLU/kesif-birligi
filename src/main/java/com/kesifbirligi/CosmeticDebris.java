package com.kesifbirligi;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import javax.annotation.Nullable;

/** Düşen blokları DAoT'taki gibi fırlatır (FallingBlockMixin bu arayüzü FallingBlockEntity'ye ekler). */
public interface CosmeticDebris {
    void kesif_birligi$setCosmetic(boolean cosmetic);

    boolean kesif_birligi$isCosmetic();

    /**
     * Verilen bloğun bir kopyasını fırlatır (yerdeki bloğu gerekiyorsa çağıran kaldırır). Kozmetik değilse yere düşünce
     * yeniden blok olur, eşya düşmez; kozmetikse toprağa gömülüp kaybolur.
     */
    @Nullable
    static FallingBlockEntity fling(ServerLevel level, BlockPos pos, BlockState state, double vx, double vy, double vz, int time, boolean cosmetic) {
        FallingBlockEntity block = EntityType.FALLING_BLOCK.create(level);
        if (block == null) return null;
        // Blok durumu kayıt verisinden yüklenir (alanı dışarıya kapalı)
        CompoundTag tag = block.saveWithoutId(new CompoundTag());
        tag.put("BlockState", NbtUtils.writeBlockState(state));
        block.load(tag);
        block.setPos(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5);
        block.setStartPos(pos);
        block.setDeltaMovement(vx, vy, vz);
        block.time = time;
        block.dropItem = false;
        if (cosmetic) ((CosmeticDebris) block).kesif_birligi$setCosmetic(true);
        level.addFreshEntity(block);
        return block;
    }
}
