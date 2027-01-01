package com.kesifbirligi;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.network.PacketDistributor;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * DAoT'un şifter yenilenmesi ve dayanıklılığı (ModNetworking.tickShifterRegeneration / tickShifterStamina):
 * titan gücü taşıyan oyuncular görünmez Yenilenme I alır, iyileşirken buhar çıkar ve dayanıklılık harcanır.
 * Dayanıklılık kendiliğinden dolar (Canavar 3 kat hızlı, kraliyet kanı %15 hızlı). Gizlilik modunda yenilenme durur.
 */
@Mod.EventBusSubscriber(modid = KesifBirligi.MODID)
public class ShifterStamina {
    public static final String STEALTH_TAG = "titan_stealth";
    private static final Map<UUID, Float> STAMINA = new HashMap<>();

    /** Dokuz gücün hepsi titan kullanıcısı yapar (Kurucu dahil: kraliyet kanı yoksa 15 blokluk Kurucu Titan'a dönüşür). */
    public static boolean isShifter(ServerPlayer p) {
        return !Titans.powersOf(p.server, p.getUUID()).isEmpty();
    }

    private static boolean has(List<TitanPowers.Power> powers, TitanPowers.Power pw) {
        return powers.contains(pw);
    }

    /** Zırhlı 4000, Savaş Çekici 3000, Saldırı ve Kurucu 2000, Çene 1500 (Canavar 6000). */
    public static float maxStamina(ServerPlayer p) {
        TitanPowers.Power body = p.getVehicle() instanceof ShifterTitan t && t.isShifter(p) ? t.bodyPowerOf() : AbilityLoadout.effectiveBody(p);
        if (body == null) body = Titans.bodyPower(p.server, p.getUUID());
        List<TitanPowers.Power> powers = body != null ? List.of(body) : Titans.powersOf(p.server, p.getUUID());
        if (has(powers, TitanPowers.Power.SALDIRI)) return KbConfig.f(KbConfig.ST_SALDIRI);
        if (has(powers, TitanPowers.Power.ZIRHLI)) return KbConfig.f(KbConfig.ST_ZIRHLI);
        if (has(powers, TitanPowers.Power.SAVAS_CEKICI)) return KbConfig.f(KbConfig.ST_SAVAS);
        if (has(powers, TitanPowers.Power.CENE)) return KbConfig.f(KbConfig.ST_CENE);
        if (has(powers, TitanPowers.Power.YUK)) return KbConfig.f(KbConfig.ST_YUK);
        if (has(powers, TitanPowers.Power.KURUCU)) return KbConfig.f(KbConfig.ST_KURUCU);
        if (has(powers, TitanPowers.Power.MUAZZAM) || has(powers, TitanPowers.Power.DISI)) return KbConfig.f(KbConfig.ST_DISI);
        if (has(powers, TitanPowers.Power.CANAVAR)) return KbConfig.f(KbConfig.ST_CANAVAR);
        return KbConfig.f(KbConfig.ST_SALDIRI);
    }

    public static float get(ServerPlayer p) {
        return STAMINA.getOrDefault(p.getUUID(), maxStamina(p));
    }

    public static void set(ServerPlayer p, float value) {
        // Kurucu: bar görünür ama hiç azalmaz (dönüşüm, vuruşlar, yetenekler dahil)
        if (infinite(p)) value = maxStamina(p);
        STAMINA.put(p.getUUID(), Math.max(0.0F, Math.min(maxStamina(p), value)));
    }

    /** Kurucu Titan gücü: dayanıklılık hep dolu. */
    public static boolean infinite(ServerPlayer p) {
        // Sadece uyanmış Kurucu: hangi titana dönüşürse dönüşsün dayanıklılık sonsuz
        return Titans.powersOf(p.server, p.getUUID()).contains(TitanPowers.Power.KURUCU) && KurucuEmir.isRoyal(p);
    }

    public static boolean stealth(ServerPlayer p) {
        return p.getTags().contains(STEALTH_TAG);
    }

    /** Çarktaki Gizlilik: DAoT'taki gibi açılıp kapanır. */
    public static void toggleStealth(ServerPlayer p) {
        if (!isShifter(p)) {
            p.displayClientMessage(Component.literal("§c✖ Titan gücün yok."), true);
            return;
        }
        if (stealth(p)) {
            p.removeTag(STEALTH_TAG);
            p.displayClientMessage(Component.literal("§cTitan gizliliği kapandı"), true);
        } else {
            p.addTag(STEALTH_TAG);
            p.displayClientMessage(Component.literal("§aTitan gizliliği açıldı"), true);
        }
    }

    @SubscribeEvent
    public static void tick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        MinecraftServer server = event.getServer();
        int now = server.getTickCount();
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            boolean shifter = isShifter(p);
            regenerate(p, shifter, now);
            if (!shifter) {
                if (STAMINA.remove(p.getUUID()) != null || now % 100 == 0) {
                    Net.CHANNEL.send(PacketDistributor.PLAYER.with(() -> p), new Net.StaminaSync(-1.0F, 0.0F, false));
                }
                continue;
            }
            List<TitanPowers.Power> powers = Titans.powersOf(server, p.getUUID());
            float max = maxStamina(p);
            float stamina = get(p);
            MobEffectInstance regen = p.getEffect(MobEffects.REGENERATION);
            boolean healing = regen != null && regen.isAmbient() && p.getHealth() < p.getMaxHealth();
            // Kendi titanı: içindeyse o, başka titanı kontrol ediyorsa boş bekleyen bedeni
            ShifterTitan body = p.getVehicle() instanceof ShifterTitan ridden && ridden.isShifter(p) && !ridden.isPuppet(p)
                    ? ridden : ShifterTitan.awayBody(p);
            boolean puppeting = p.getVehicle() instanceof ShifterTitan pt && pt.isPuppet(p);
            if (body != null) {
                // Titan halinde dayanıklılık erir (eğilince yarısı); bitince titan yenik düşer (DAoT)
                float drain = ShifterTitan.staminaDrain();
                if (body.isTitanCrouching()) drain *= 0.5F;
                stamina = Math.max(0.0F, stamina - drain);
                if (stamina <= 0.0F && !body.isDefeated()) body.defeat();
            } else if (puppeting) {
                // Köylü titanını kontrol ederken kendi dayanıklılığı değişmez
            } else if (healing) {
                stamina = Math.max(0.0F, stamina - 0.12F);
            } else {
                float rate = has(powers, TitanPowers.Power.CANAVAR) ? KbConfig.f(KbConfig.ST_REGEN_CANAVAR) / 20.0F : KbConfig.f(KbConfig.ST_REGEN) / 20.0F;
                if (IdentityData.get(server).of(p.getUUID()).blood() == Bloodline.ROYAL) rate *= 1.15F;
                stamina = Math.min(max, stamina + rate);
            }
            if (infinite(p)) stamina = max;
            STAMINA.put(p.getUUID(), stamina);
            if (now % 10 == 0) {
                float s = stamina;
                Net.CHANNEL.send(PacketDistributor.PLAYER.with(() -> p), new Net.StaminaSync(s, max, has(powers, TitanPowers.Power.CANAVAR)));
            }
        }
    }

    private static void regenerate(ServerPlayer p, boolean shifter, int now) {
        if (p.getVehicle() instanceof ShifterTitan) {
            removeOurRegen(p);
            return;
        }
        if (shifter && p.isAlive() && p.getHealth() < p.getMaxHealth()) {
            // Dayanıklılık %10'un altındayken hiç iyileşme yok
            if (stealth(p) || !infinite(p) && get(p) < maxStamina(p) * 0.1F) {
                removeOurRegen(p);
                return;
            }
            MobEffectInstance existing = p.getEffect(MobEffects.REGENERATION);
            if (existing == null || existing.getDuration() < 40) {
                p.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 100, 0, true, false, true));
            }
            if (IdentityData.get(p.server).of(p.getUUID()).blood() == Bloodline.ROYAL) p.heal(0.15F / 50.0F);
            // İyileşirken buhar ve hafif tıslama
            double x = p.getX() + (p.getRandom().nextDouble() - 0.5) * 0.8;
            double y = p.getY() + p.getBbHeight() * 0.5 + (p.getRandom().nextDouble() - 0.5) * 0.6;
            double z = p.getZ() + (p.getRandom().nextDouble() - 0.5) * 0.8;
            p.serverLevel().sendParticles(ParticleTypes.CLOUD, x, y, z, 1, 0.0, 0.02, 0.0, 0.01);
            if (now % 10 == 0) {
                p.serverLevel().playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.FIRE_EXTINGUISH, SoundSource.PLAYERS, 0.15F, 1.0F);
            }
            return;
        }
        removeOurRegen(p);
    }

    /** Sadece bizim verdiğimiz (ambient) yenilenmeyi kaldırır, iksirlerinkine dokunmaz. */
    private static void removeOurRegen(ServerPlayer p) {
        MobEffectInstance existing = p.getEffect(MobEffects.REGENERATION);
        if (existing != null && existing.isAmbient()) p.removeEffect(MobEffects.REGENERATION);
    }

    @SubscribeEvent
    public static void logout(PlayerEvent.PlayerLoggedOutEvent event) {
        STAMINA.remove(event.getEntity().getUUID());
    }
}
