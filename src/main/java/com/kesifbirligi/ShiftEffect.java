package com.kesifbirligi;

import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.network.PacketDistributor;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * DAoT'un şifter dönüşümü (ModNetworking.handleTitanShift / firePreshiftAndQueueSpawn / spawnShiftLightning),
 * şimdilik sadece deneme: el ısırma, ön dönüşüm (elektrik, kan, ses), sonra şimşek, patlama ve kükreme.
 * Titan bedeni çıkmaz; dayanıklılık yine harcanır. Güce göre maliyet: Muazzam bir kez dönüşebilir.
 */
@Mod.EventBusSubscriber(modid = KesifBirligi.MODID)
public class ShiftEffect {
    /** DAoT: ısırmadan ön dönüşüme 21 tick, ön dönüşümden dönüşüme 40 tick. */
    private static final int BITE_TICKS = 21, PRESHIFT_TICKS = 40;

    private static final class Pending {
        final int type;
        final boolean nuke;
        final Vec3 anchor;
        int ticks = BITE_TICKS;
        boolean preshifted;

        Pending(int type, boolean nuke, Vec3 anchor) {
            this.type = type;
            this.nuke = nuke;
            this.anchor = anchor;
        }
    }

    private static final Map<UUID, Pending> PENDING = new HashMap<>();

    /** Güce göre dönüşüm maliyeti (en fazla dayanıklılığın oranı). Dönüşmek için en az %50 ya da maliyet kadar gerekir. */
    /** Dönüşümün dayanıklılık payı (tam dayanıklılıkla: Savaş Çekici 1, Zırhlı 2, Saldırı/Kurucu/Çene 3 dönüşüm). */
    public static float cost(List<TitanPowers.Power> powers) {
        if (powers.contains(TitanPowers.Power.MUAZZAM)) return 0.6F;
        if (powers.contains(TitanPowers.Power.SAVAS_CEKICI)) return 0.6F;
        if (powers.contains(TitanPowers.Power.ZIRHLI) || powers.contains(TitanPowers.Power.DISI)) return 0.4F;
        if (powers.contains(TitanPowers.Power.SALDIRI) || powers.contains(TitanPowers.Power.CANAVAR)
                || powers.contains(TitanPowers.Power.KURUCU) || powers.contains(TitanPowers.Power.CENE)) return 0.3F;
        return 0.1F; // Yük
    }

    /** İkinci güç olarak Kurucu taşıyan başka bir bedene dönüşürken %25 daha az harcar. */
    public static float cost(ServerPlayer p, List<TitanPowers.Power> body) {
        float c = cost(body);
        if (!body.contains(TitanPowers.Power.KURUCU) && Titans.powersOf(p.server, p.getUUID()).contains(TitanPowers.Power.KURUCU)) c *= 0.75F;
        return c;
    }

    /** DAoT'taki ses tipleri: 1 Saldırı, 2 Zırhlı, 3 Dişi, 4 Canavar, 5 Savaş Çekici, 6 Muazzam, 0 diğerleri. */
    private static int type(List<TitanPowers.Power> powers) {
        if (powers.contains(TitanPowers.Power.CENE)) return 0;
        if (powers.contains(TitanPowers.Power.YUK)) return 0;
        if (powers.contains(TitanPowers.Power.SALDIRI) || powers.contains(TitanPowers.Power.KURUCU)) return 1;
        if (powers.contains(TitanPowers.Power.DISI)) return 3;
        if (powers.contains(TitanPowers.Power.ZIRHLI)) return 2;
        if (powers.contains(TitanPowers.Power.CANAVAR)) return 4;
        if (powers.contains(TitanPowers.Power.SAVAS_CEKICI)) return 5;
        return 6;
    }

    /** Birden fazla güç varsa dönüşüm (beden, maliyet, ses) sadece ilk alınan bedenli güce göre. */
    private static List<TitanPowers.Power> bodyList(ServerPlayer p) {
        // Uyanmış Kurucu yetenek ekranından başka bir titan bedeni seçmiş olabilir
        TitanPowers.Power body = AbilityLoadout.effectiveBody(p);
        return body != null ? List.of(body) : Titans.powersOf(p.server, p.getUUID());
    }

    /** X tuşu. */
    public static void request(@Nullable ServerPlayer p) {
        if (p == null || !p.isAlive() || PENDING.containsKey(p.getUUID())) return;
        // Titan halindeyken X: enseden çıkış duruşu / geri girme (DAoT)
        if (p.getVehicle() instanceof ShifterTitan titan) {
            // Köylü titanını oynayan admin: X ile çıkar, köylü içeride kalır
            if (titan.isPuppet(p)) titan.endPuppet();
            else if (titan.isShifter(p)) titan.toggleDismount(p);
            return;
        }
        if (p.isPassenger()) return;
        if (!ShifterStamina.isShifter(p)) {
            p.displayClientMessage(Component.literal("§c✖ Dönüşebileceğin bir titan gücün yok."), true);
            return;
        }
        if (Titans.inTitanForm(p) || Titans.isTransforming(p)) return;
        if (Paths.inPaths(p)) {
            p.displayClientMessage(Component.literal("§c✖ Ymir'in Konağı'nda titana dönüşülemez."), true);
            return;
        }
        MobEffectInstance weak = p.getEffect(MobEffects.WEAKNESS);
        if (weak != null && weak.getAmplifier() >= 4) {
            p.displayClientMessage(Component.literal("§c✖ Dönüşemeyecek kadar yorgunsun."), true);
            return;
        }
        List<TitanPowers.Power> powers = bodyList(p);
        float max = ShifterStamina.maxStamina(p), stamina = ShifterStamina.get(p), cost = cost(p, powers);
        if (stamina < max * cost) {
            p.displayClientMessage(Component.literal("§c✖ Dönüşmek için yeterli dayanıklılığın yok."), true);
            return;
        }
        ShifterStamina.set(p, stamina - max * cost);
        int type = type(powers);
        boolean nuke = type == 6 && !ShifterStamina.stealth(p);
        Pending pending = new Pending(type, nuke, p.position());
        PENDING.put(p.getUUID(), pending);
        if (Kanama.bleeding(p)) {
            // Bıçakla kesilmiş el zaten kanıyor: ısırma ve ön dönüşüm yok, bir sonraki tickte titan çıkar (sessiz, sadece kamera)
            p.removeEffect(KesifBirligi.KANAMA.get());
            Net.CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> p), new Net.ShiftPreshift(p.getId(), false, true));
            pending.preshifted = true;
            pending.ticks = 1;
            return;
        }
        // El ısırma animasyonu: kendisi ve çevresindekiler görür
        Net.CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> p), new Net.ShiftBite(p.getId()));
    }

    /** Dönüşüm sürerken (ısırmadan patlamaya kadar) hareket serbest ama hasar yok; /kill ve boşluk gibi kesin ölümler hariç. */
    @SubscribeEvent
    public static void attacked(net.minecraftforge.event.entity.living.LivingAttackEvent event) {
        if (event.getEntity() instanceof ServerPlayer p && PENDING.containsKey(p.getUUID())
                && !event.getSource().is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            event.setCanceled(true);
        }
    }

    /** Ölümcül hasar: titan gücü ve o gücün dönüşüm maliyeti kadar enerjisi olan ölmez, istemsiz dönüşür (el ısırmadan). */
    @SubscribeEvent(priority = net.minecraftforge.eventbus.api.EventPriority.HIGH)
    public static void death(net.minecraftforge.event.entity.living.LivingDeathEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer p) || event.isCanceled()) return;
        if (event.getSource().is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY)) return;
        if (PENDING.containsKey(p.getUUID()) || !ShifterStamina.isShifter(p) || !AbilityLoadout.involuntary(p)) return;
        if (Titans.inTitanForm(p) || Titans.isTransforming(p)) return;
        // Yenik düşüp yorgun kalmışsa istemsiz dönüşemez (bu haldeyken bir titan kullanıcısı onu yiyip güçlerini alabilir)
        MobEffectInstance tired = p.getEffect(MobEffects.WEAKNESS);
        if (tired != null && tired.getAmplifier() >= 4) return;
        if (Paths.inPaths(p)) return; // Yollar'da titana dönüşülemez
        List<TitanPowers.Power> powers = bodyList(p);
        float max = ShifterStamina.maxStamina(p), stamina = ShifterStamina.get(p), cost = cost(p, powers);
        if (stamina < max * cost) return;
        event.setCanceled(true);
        p.setHealth(Math.min(p.getMaxHealth(), 4.0F));
        p.clearFire();
        p.fallDistance = 0.0F;
        ShifterStamina.set(p, stamina - max * cost);
        int type = type(powers);
        Pending s = new Pending(type, type == 6 && !ShifterStamina.stealth(p), p.position());
        PENDING.put(p.getUUID(), s);
        p.displayClientMessage(Component.literal("§c§l⚡ İstemsiz dönüşüm!"), true);
        // Ön dönüşüm yok: bir sonraki tickte titan çıkar (sessiz, sadece kamera)
        Net.CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> p), new Net.ShiftPreshift(p.getId(), false, true));
        s.preshifted = true;
        s.ticks = 1;
    }

    @SubscribeEvent
    public static void tick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || PENDING.isEmpty()) return;
        PENDING.entrySet().removeIf(e -> {
            ServerPlayer p = event.getServer().getPlayerList().getPlayer(e.getKey());
            Pending s = e.getValue();
            if (p == null || !p.isAlive()) return true;
            if (--s.ticks > 0) return false;
            if (!s.preshifted) {
                preshift(p, s);
                s.preshifted = true;
                s.ticks = PRESHIFT_TICKS;
                return false;
            }
            shift(p, s);
            return true;
        });
    }

    private static void preshift(ServerPlayer p, Pending s) {
        Net.CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> p), new Net.ShiftPreshift(p.getId(), s.nuke, false));
        ServerLevel level = p.serverLevel();
        BlockParticleOption blood = new BlockParticleOption(ParticleTypes.BLOCK, Blocks.REDSTONE_BLOCK.defaultBlockState());
        double x = p.getX(), y = p.getY() + 1.0, z = p.getZ();
        level.sendParticles(blood, x, y, z, 30, 0.3, 0.4, 0.3, 0.1);
        level.sendParticles(blood, x, y + 0.5, z, 20, 0.1, 0.1, 0.1, 0.15);
    }

    private static void shift(ServerPlayer p, Pending s) {
        ServerLevel level = p.serverLevel();
        double x = p.getX(), y = p.getY(), z = p.getZ();
        // DAoT spawnShiftLightning: sadece görüntü olan şimşek
        ShiftBoltClient.strike(level, x, y, z);
        // Kelepçeli titan kullanıcısı dönüşünce kelepçeler parçalanır (geri düşmez)
        if (Cuffs.isCuffed(p)) {
            Cuffs.uncuff(p, null);
            level.sendParticles(new net.minecraft.core.particles.ItemParticleOption(ParticleTypes.ITEM, new net.minecraft.world.item.ItemStack(KesifBirligi.HANDCUFFS.get())),
                    x, y + 1.0, z, 12, 0.3, 0.3, 0.3, 0.1);
        }
        Net.ShiftBoom boom = new Net.ShiftBoom(p.getId(), x, y, z, s.type);
        for (ServerPlayer other : level.players()) {
            if (other.distanceToSqr(x, y, z) <= 1000.0 * 1000.0) Net.CHANNEL.send(PacketDistributor.PLAYER.with(() -> other), boom);
        }
        List<TitanPowers.Power> powers = bodyList(p);
        boolean founding = AbilityLoadout.foreignBody(p);
        if (powers.contains(TitanPowers.Power.CENE)) {
            // Çene Titanı: beden çıkar, oyuncu içine girer (DAoT spawnTestShifterTitan)
            JawTitan titan = KesifBirligi.JAW_TITAN.get().create(level);
            if (titan != null) {
                float yaw = p.getYRot();
                titan.moveTo(x, y, z, yaw, 0.0F);
                titan.yBodyRot = yaw;
                titan.setYHeadRot(yaw);
                titan.setTransformTicks(80);
                if (founding) titan.setCrossFlag(ShifterTitan.FOUNDING_BODY, true);
                titan.setVariant(JawTitan.variantOf(p));
                level.addFreshEntity(titan);
                p.stopRiding();
                titan.enter(p);
                p.addEffect(new net.minecraft.world.effect.MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 100, 4, false, false));
                return;
            }
        }
        if (powers.contains(TitanPowers.Power.YUK)) {
            // Yük Titanı (DAoT CartShifterTitanEntity): beden çıkar, oyuncu ensesine girer
            YukTitan titan = KesifBirligi.CART_TITAN.get().create(level);
            if (titan != null) {
                float yaw = p.getYRot();
                titan.moveTo(x, y, z, yaw, 0.0F);
                titan.yBodyRot = yaw;
                titan.setYHeadRot(yaw);
                titan.setTransformTicks(80);
                if (founding) titan.setCrossFlag(ShifterTitan.FOUNDING_BODY, true);
                level.addFreshEntity(titan);
                p.stopRiding();
                titan.enter(p);
                p.addEffect(new net.minecraft.world.effect.MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 100, 4, false, false));
                return;
            }
        }
        if (powers.contains(TitanPowers.Power.SALDIRI)) {
            // Saldırı Titanı (DAoT onPlayerShift)
            SaldiriTitan titan = KesifBirligi.ATTACK_TITAN.get().create(level);
            if (titan != null) {
                float yaw = p.getYRot();
                titan.moveTo(x, y, z, yaw, 0.0F);
                titan.yBodyRot = yaw;
                titan.setYHeadRot(yaw);
                titan.setTransformTicks(80);
                titan.setAttackVariant(SaldiriTitan.variantOf(p));
                if (founding) titan.setCrossFlag(ShifterTitan.FOUNDING_BODY, true);
                level.addFreshEntity(titan);
                p.stopRiding();
                titan.enter(p);
                p.addEffect(new net.minecraft.world.effect.MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 100, 4, false, false));
                return;
            }
        }
        if (powers.contains(TitanPowers.Power.DISI)) {
            // Dişi Titan (DAoT spawnFemaleTitan)
            DisiTitan titan = KesifBirligi.FEMALE_TITAN.get().create(level);
            if (titan != null) {
                float yaw = p.getYRot();
                titan.moveTo(x, y, z, yaw, 0.0F);
                titan.yBodyRot = yaw;
                titan.setYHeadRot(yaw);
                titan.setTransformTicks(80);
                if (founding) titan.setCrossFlag(ShifterTitan.FOUNDING_BODY, true);
                level.addFreshEntity(titan);
                p.stopRiding();
                titan.enter(p);
                p.addEffect(new net.minecraft.world.effect.MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 100, 4, false, false));
                return;
            }
        }
        if (powers.contains(TitanPowers.Power.ZIRHLI)) {
            // Zırhlı Titan (DAoT spawnArmoredTitan)
            ZirhliTitan titan = KesifBirligi.ARMORED_TITAN.get().create(level);
            if (titan != null) {
                float yaw = p.getYRot();
                titan.moveTo(x, y, z, yaw, 0.0F);
                titan.yBodyRot = yaw;
                titan.setYHeadRot(yaw);
                titan.setTransformTicks(80);
                titan.setVariant(ZirhliTitan.variantOf(p));
                if (founding) titan.setCrossFlag(ShifterTitan.FOUNDING_BODY, true);
                level.addFreshEntity(titan);
                p.stopRiding();
                titan.enter(p);
                p.addEffect(new net.minecraft.world.effect.MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 100, 4, false, false));
                return;
            }
        }
        if (powers.contains(TitanPowers.Power.SAVAS_CEKICI)) {
            // Savaş Çekici Titanı (DAoT spawnWarhammerTitan): titan kullanıcısı dönüştüğü yerde kristalde kalır
            SavasCekiciTitan titan = KesifBirligi.WARHAMMER_TITAN.get().create(level);
            if (titan != null) {
                float yaw = p.getYRot();
                titan.moveTo(x, y, z, yaw, 0.0F);
                titan.yBodyRot = yaw;
                titan.setYHeadRot(yaw);
                titan.setTransformTicks(80);
                // Kurucu gücü olan (nasıl alınmış olursa olsun): koza yok, ensede durur
                // Uyanmış Kurucu (ya da panelden "Ense" seçilen Kurucu sahibi): koza yok, ense bedende
                boolean founder = founding || SavasCekiciTitan.napeInBody(p);
                if (founder) titan.setCrossFlag(ShifterTitan.FOUNDING_BODY, true);
                titan.setVariant(SavasCekiciTitan.bodyVariant(p));
                level.addFreshEntity(titan);
                p.stopRiding();
                titan.enter(p);
                if (!founder) titan.spawnCrystal(level, new net.minecraft.world.phys.Vec3(x, y, z), p.getUUID());
                p.addEffect(new net.minecraft.world.effect.MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 100, 4, false, false));
                return;
            }
        }
        if (powers.contains(TitanPowers.Power.KURUCU)) {
            // Kurucu (Spring DAoT eklentisi): kraliyet kanı yoksa 15 blokluk Kurucu Titan, varsa seçilen form (Eren ya da Ymir)
            boolean royal = KurucuEmir.isRoyal(p);
            EntityType<? extends ShifterTitan> type = !royal ? KesifBirligi.FOUNDING_TITAN.get()
                    : p.getTags().contains(KurucuEmir.YMIR_TAG) ? KesifBirligi.YMIR_TITAN.get() : KesifBirligi.FOUNDING2_TITAN.get();
            ShifterTitan titan = type.create(level);
            if (titan != null) {
                float yaw = p.getYRot();
                titan.moveTo(x, y, z, yaw, 0.0F);
                titan.yBodyRot = yaw;
                titan.setYHeadRot(yaw);
                titan.setTransformTicks(80);
                // Uyanmamış Kurucu: Frieda görünümü seçiliyse
                if (!royal && titan instanceof KurucuTitan kt) kt.setAttackVariant(KurucuTitan.friedaOf(p));
                if (founding) titan.setCrossFlag(ShifterTitan.FOUNDING_BODY, true);
                level.addFreshEntity(titan);
                p.stopRiding();
                titan.enter(p);
                p.addEffect(new net.minecraft.world.effect.MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 100, 4, false, false));
                if (royal && !ShifterStamina.stealth(p)) foundingShiftVisual(level, x, y, z);
                return;
            }
        }
        p.displayClientMessage(Component.literal("§6⚡ Dönüşüm denemesi §7(bu titanın bedeni henüz yok)"), true);
    }

    /**
     * Kraliyet kanlı Kurucu'nun dönüşümü (Eren, Ymir): sadece görsel. Etrafa ek şimşekler, çok büyük patlama bulutu ve
     * gökyüzüne yükselen Yollar ışığı (yukarıda dört bir yana açılan ışık çizgileri). Hasar normal dönüşümle aynı.
     */
    private static void foundingShiftVisual(ServerLevel level, double x, double y, double z) {
        for (int i = 0; i < 6; i++) {
            double a = Math.PI * 2.0 * i / 6.0 + level.random.nextDouble() * 0.5;
            double d = 8.0 + level.random.nextDouble() * 17.0;
            ShiftBoltClient.strike(level, x + Math.cos(a) * d, y, z + Math.sin(a) * d);
        }
        level.playSound(null, x, y, z, net.minecraft.sounds.SoundEvents.GENERIC_EXPLODE, net.minecraft.sounds.SoundSource.HOSTILE, 20.0F, 0.4F);
        level.playSound(null, x, y + 30.0, z, Titans.sound("shifter.attack_roar"), net.minecraft.sounds.SoundSource.HOSTILE, 12.0F, 0.3F);
        for (ServerPlayer other : level.players()) {
            if (other.distanceToSqr(x, y, z) > 600.0 * 600.0) continue;
            level.sendParticles(other, ParticleTypes.EXPLOSION_EMITTER, true, x, y + 15.0, z, 20, 15.0, 12.0, 15.0, 0.0);
            level.sendParticles(other, ParticleTypes.CLOUD, true, x, y + 20.0, z, 300, 20.0, 25.0, 20.0, 0.1);
            // Yollar ışığı: göğe yükselen sütun
            for (int h = 0; h < 200; h += 3) {
                level.sendParticles(other, ParticleTypes.END_ROD, true, x, y + h, z, 2, 0.6, 1.0, 0.6, 0.01);
            }
            // Yukarıda dört bir yana açılan ışık çizgileri
            for (int line = 0; line < 12; line++) {
                double a = Math.PI * 2.0 * line / 12.0;
                for (int d = 4; d <= 80; d += 4) {
                    level.sendParticles(other, ParticleTypes.END_ROD, true, x + Math.cos(a) * d, y + 180.0 + d * 0.15,
                            z + Math.sin(a) * d, 1, 0.2, 0.2, 0.2, 0.0);
                }
            }
        }
    }
}
