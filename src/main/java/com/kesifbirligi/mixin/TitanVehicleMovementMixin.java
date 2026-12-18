package com.kesifbirligi.mixin;

import com.kesifbirligi.ShifterTitan;
import net.minecraft.network.protocol.game.ServerboundMoveVehiclePacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * DAoT TitanVehicleMovementMixin: şifter titanını süren oyuncunun bildirdiği konum olduğu gibi kabul edilir. Vanilla'nın
 * "çok hızlı gitti" denetimi atılma gibi hızlı hareketlerde titanı geri çekiyordu. Düşme hasarı da buradan işlenir.
 */
@Mixin(ServerGamePacketListenerImpl.class)
public abstract class TitanVehicleMovementMixin {
    @Inject(method = "handleMoveVehicle", at = @At("HEAD"), cancellable = true)
    private void kesif_birligi$titanVehicle(ServerboundMoveVehiclePacket packet, CallbackInfo ci) {
        ServerPlayer player = ((ServerGamePacketListenerImpl) (Object) this).player;
        if (player == null || !player.serverLevel().getServer().isSameThread()) return;
        Entity root = player.getRootVehicle();
        if (root == player || root.getControllingPassenger() != player || !(root instanceof ShifterTitan)) return;
        double px = packet.getX(), py = packet.getY(), pz = packet.getZ();
        float yaw = packet.getYRot(), pitch = packet.getXRot();
        if (!Double.isFinite(px) || !Double.isFinite(py) || !Double.isFinite(pz) || Float.isNaN(yaw) || Float.isNaN(pitch)) return;
        double x = Mth.clamp(px, -3.0E7, 3.0E7), y = Mth.clamp(py, -2.0E7, 2.0E7), z = Mth.clamp(pz, -3.0E7, 3.0E7);
        double oldY = root.getY();
        root.absMoveTo(x, y, z, Mth.wrapDegrees(yaw), Mth.wrapDegrees(pitch));
        root.hasImpulse = true;
        AABB box = root.getBoundingBox();
        boolean onGround = !root.level().noCollision(root, box.move(0.0, -0.04, 0.0));
        root.setOnGround(onGround);
        if (root instanceof LivingEntity living) {
            if (onGround) {
                if (living.fallDistance > 0.0F) {
                    living.causeFallDamage(living.fallDistance, 1.0F, living.damageSources().fall());
                    living.resetFallDistance();
                }
            } else if (y - oldY < 0.0) {
                living.fallDistance -= (float) (y - oldY);
            }
        }
        player.serverLevel().getChunkSource().move(player);
        ci.cancel();
    }
}
