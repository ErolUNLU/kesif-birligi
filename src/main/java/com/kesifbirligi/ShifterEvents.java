package com.kesifbirligi;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.entity.EntityMountEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingFallEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Şifter titanların oyuncu tarafı kuralları (DAoT EntityDismountMixin, ShifterRiderInvulnerabilityMixin, düşme koruması). */
@Mod.EventBusSubscriber(modid = KesifBirligi.MODID)
public class ShifterEvents {
    /** Shift ile inme sadece çıkış duruşunda (ya da yenik düşünce); titan halindeyken Shift inmez (eğilir). */
    @SubscribeEvent
    public static void mount(EntityMountEvent event) {
        if (!event.isDismounting() || !(event.getEntityBeingMounted() instanceof ShifterTitan titan)) return;
        // Sadece sunucu karar verir: istemcide iptal edilirse binicilik paketleriyle uyuşmazlık çıkar
        if (titan.level().isClientSide()) return;
        Entity rider = event.getEntityMounting();
        // Ağızda tutulan kendi kendine kurtulamaz, titan bırakana kadar (DAoT grab)
        if (titan.isGrabbed(rider) && !titan.releasingGrab() && !titan.isRemoved() && titan.isAlive() && rider.isAlive()
                && !(rider instanceof ServerPlayer gone && gone.hasDisconnected())) {
            event.setCanceled(true);
            return;
        }
        if (!(rider instanceof Player p) || !titan.isShifter(p) || titan.isRemoved() || !titan.isAlive() || !p.isAlive()) return;
        if (p instanceof ServerPlayer sp && sp.hasDisconnected()) return;
        if (p.isShiftKeyDown() && !titan.dismountAllowed()) event.setCanceled(true);
    }

    /** Titanın içindeki hasar almaz; enseden dışarıdayken alabilir. */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void attacked(LivingAttackEvent event) {
        if (!(event.getEntity() instanceof Player p) || !(p.getVehicle() instanceof ShifterTitan titan) || !titan.isShifter(p)) return;
        if (event.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return;
        // Kendi titanının yetenekleri (patlama vb.) içindekine hiç değmez
        if (!titan.isDismounting() || event.getSource().getEntity() == titan) event.setCanceled(true);
    }

    /** Enseden inişte bir kez düşme hasarı yok. */
    @SubscribeEvent
    public static void fall(LivingFallEvent event) {
        if (!(event.getEntity() instanceof Player p)) return;
        if (p.getVehicle() instanceof ShifterTitan) {
            event.setCanceled(true);
            return;
        }
        if (p.getTags().contains(ShifterTitan.FALL_IMMUNE_TAG)) {
            p.removeTag(ShifterTitan.FALL_IMMUNE_TAG);
            event.setCanceled(true);
        }
    }

    /** Oyundan çıkarken titandan iner; beden boş kalır. */
    @SubscribeEvent
    public static void logout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer p && p.getVehicle() instanceof ShifterTitan) p.stopRiding();
    }

    /** Dönüşüm patlaması oyuncuyu ve köylüyü öldüremez: patlama ve savrulup düşme canı 1'in altına indiremez. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void blastSafe(net.minecraftforge.event.entity.living.LivingHurtEvent event) {
        net.minecraft.world.entity.LivingEntity e = event.getEntity();
        if (e.level().isClientSide() || !ShifterTitan.blastSafe(e)) return;
        var source = event.getSource();
        boolean blast = source.is(DamageTypeTags.IS_EXPLOSION) || source.is(DamageTypeTags.IS_FALL);
        if (!blast) return;
        float max = Math.max(0.0F, e.getHealth() + e.getAbsorptionAmount() - 1.0F);
        if (event.getAmount() > max) event.setAmount(max);
    }
}
