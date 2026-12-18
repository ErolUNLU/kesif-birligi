package com.kesifbirligi.mixin;

import com.kesifbirligi.ShifterView;
import net.minecraft.client.Camera;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * DAoT ShifterThirdPersonHeadCameraMixin + TestShifterFirstPersonCameraMixin: titan halindeyken kamera oyuncunun bedenini
 * değil titanın başını takip eder. Hesap ShifterView'da, burada sadece kameranın yeri değiştirilir.
 */
@Mixin(Camera.class)
public abstract class CameraMixin {
    @Shadow
    protected abstract void setPosition(double x, double y, double z);

    @Inject(method = "setup", at = @At("TAIL"))
    private void kesif_birligi$shifterCamera(BlockGetter level, Entity entity, boolean detached, boolean mirrored, float partialTick,
                                             CallbackInfo ci) {
        Vec3 pos = ShifterView.cameraPosition((Camera) (Object) this, detached, partialTick);
        if (pos != null) setPosition(pos.x, pos.y, pos.z);
    }
}
