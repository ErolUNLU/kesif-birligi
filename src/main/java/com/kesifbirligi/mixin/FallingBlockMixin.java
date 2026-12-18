package com.kesifbirligi.mixin;

import com.kesifbirligi.CosmeticDebris;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.item.FallingBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * DAoT FallingBlockCosmeticMixin: titan koşarken ayağının altından fırlayan bloklar yere yerleşmez, toprağa gömülüp
 * (3 blok aşağı ya da 5 saniye sonra) kaybolur.
 */
@Mixin(FallingBlockEntity.class)
public abstract class FallingBlockMixin implements CosmeticDebris {
    @Unique
    private static final EntityDataAccessor<Boolean> KESIF_BIRLIGI$COSMETIC =
            SynchedEntityData.defineId(FallingBlockEntity.class, EntityDataSerializers.BOOLEAN);

    @Inject(method = "defineSynchedData", at = @At("TAIL"))
    private void kesif_birligi$defineCosmetic(CallbackInfo ci) {
        ((FallingBlockEntity) (Object) this).getEntityData().define(KESIF_BIRLIGI$COSMETIC, false);
    }

    @Override
    public void kesif_birligi$setCosmetic(boolean cosmetic) {
        ((FallingBlockEntity) (Object) this).getEntityData().set(KESIF_BIRLIGI$COSMETIC, cosmetic);
    }

    @Override
    public boolean kesif_birligi$isCosmetic() {
        return ((FallingBlockEntity) (Object) this).getEntityData().get(KESIF_BIRLIGI$COSMETIC);
    }

    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void kesif_birligi$cosmeticTick(CallbackInfo ci) {
        if (!kesif_birligi$isCosmetic()) return;
        FallingBlockEntity self = (FallingBlockEntity) (Object) this;
        self.noPhysics = true;
        if (!self.level().isClientSide() && (self.getY() < self.getStartPos().getY() - 3 || self.time > 100)) {
            self.discard();
            ci.cancel();
        }
    }
}
