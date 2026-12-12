package com.kesifbirligi;

import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** 192 cm üstü oyuncular 2 blokluk boşluktan ayakta geçemez. */
@Mod.EventBusSubscriber(modid = KesifBirligi.MODID)
public class TallPlayers {
    public static final int LIMIT_CM = 192;

    @SubscribeEvent
    public static void tick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Player p = event.player;
        int cm = p.level().isClientSide() ? Net.own(p.getUUID()).height()
                : IdentityData.get(p.getServer()).of(p.getUUID()).height();
        boolean blocked = false;
        if (cm > LIMIT_CM && !p.isSpectator() && !p.getAbilities().flying && !p.isPassenger()
                && !p.isSwimming() && !p.isSleeping()) {
            AABB standing = new AABB(p.getX() - 0.3, p.getY(), p.getZ() - 0.3,
                    p.getX() + 0.3, p.getY() + 2.05, p.getZ() + 0.3).deflate(1.0E-4);
            blocked = !p.level().noCollision(p, standing);
        }
        // Alçak yerde zorla eğil
        if (blocked) p.setForcedPose(Pose.CROUCHING);
        else if (p.getForcedPose() == Pose.CROUCHING) p.setForcedPose(null);
    }
}
