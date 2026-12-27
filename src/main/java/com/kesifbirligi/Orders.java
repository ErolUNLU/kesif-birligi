package com.kesifbirligi;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Mod.EventBusSubscriber(modid = KesifBirligi.MODID)
public class Orders {
    public static final String[] NAMES = {"Sasageyo!", "Hücum!", "Erwin'in Konuşması", "Kraliyet Çığlığı",
            "Fişek Rengi", "Savaş İçgüdüsü", "Adrenalin Patlaması", "Kapüşon",
            "Titan: Dur", "Titan: Takip", "Titan: Saldır", "Titan: Serbest", "Titanlarım", "Titan Gizliliği", "Kurucu Emirleri",
            "Ymir'in Konağı", "Konağa Götür", "Herkesi Götür",
            "Kan Yemini İste", "Kan Yeminini Kabul Et", "Kraliyet Emirleri"};
    // Erwin'in konuşması sırasında zamanlı bildirimler (tick cinsinden)
    private static final int[] LINE_TICKS = {0, 80, 160, 240, 320, 380, 440, 560};
    private static final String[] LINES = {
            "Ölecek olsak bile hayatlarımızın bir anlamı yok mu?",
            "Düşen yoldaşlarımızın hayatı boşuna mıydı?",
            "Hayır! Biz onları unutmadıkça anlamlılar!",
            "Ölüme giderken bile ileri!",
            "Askerlerim, esip gürleyin!",
            "Askerlerim, haykırın!",
            "Askerlerim, İleri!!",
            "§lİleriiiiiiiiiiiiii!!!"};
    private static final int[] COOLDOWN_SECONDS = {8, 8, 60, 8, 0, 0, 600, 1, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0};

    /** Bekleme süresi (saniye): Sasageyo, Hücum, Erwin, Kraliyet Çığlığı ve Adrenalin ayardan gelir. */
    private static double cooldownSeconds(int id) {
        return switch (id) {
            case 0 -> KbConfig.d(KbConfig.CD_SASAGEYO);
            case 1 -> KbConfig.d(KbConfig.CD_HUCUM);
            case 2 -> KbConfig.d(KbConfig.CD_ERWIN);
            case 3 -> KbConfig.d(KbConfig.CD_ROYAL_SCREAM);
            case 6 -> KbConfig.d(KbConfig.CD_ADRENALINE);
            default -> COOLDOWN_SECONDS[id];
        };
    }

    /** Savaş İçgüdüsü gücü (tick, varsayılan 30 saniye). */
    private static int maxPower() {
        return Math.max(20, KbConfig.ticks(KbConfig.ADRENALINE_TIME));
    }

    private static final Map<String, Long> COOLDOWN = new HashMap<>();
    private static final Map<UUID, Instinct> INSTINCTS = new HashMap<>();

    private static class Instinct {
        int power = maxPower();
        boolean active;
    }

    private static int secondsLeft(ServerPlayer p, int id) {
        long left = COOLDOWN.getOrDefault(p.getUUID() + ":" + id, 0L) - System.currentTimeMillis();
        return (int) Math.max(0, (left + 999) / 1000);
    }
    private static final List<Speech> SPEECHES = new ArrayList<>();

    private static class Speech {
        final ServerPlayer speaker;
        int age = 0;
        int next = 0;
        boolean applied = false;

        Speech(ServerPlayer speaker) {
            this.speaker = speaker;
        }
    }

    private static int allowed(ServerPlayer p) {
        int mask = 0;
        if (JobData.get(p.server).getJob(p.getUUID()) == Job.SCOUT_COMMANDER) mask |= 0b00111;
        Bloodline blood = IdentityData.get(p.server).of(p.getUUID()).blood();
        if (blood == Bloodline.ROYAL) mask |= 0b01000;
        if (blood == Bloodline.ACKERMAN) mask |= 0b1100000;
        if (p.getMainHandItem().getItem() instanceof FlareGunItem) mask |= 0b10000;
        if (p.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.HEAD).getItem() instanceof CloakItem) mask |= 1 << 7;
        // Kurucu'da bu beşi Kurucu emirlerinin içinde; başka bir Kurucu emir verirken de titanlar dinlemez
        // Titanların emirleri (8-12) kısayol tuşları için açık kalır; çarkta tek "Kraliyet Emirleri" (20) görünür
        if (!Titans.owned(p).isEmpty() && !KurucuEmir.canCommand(p) && !KurucuEmir.otherCommanding(p)) mask |= 0b11111 << 8 | 1 << 20;
        if (ShifterStamina.isShifter(p)) mask |= 1 << 13;
        if (KurucuEmir.canCommand(p)) mask |= 0b11 << 14; // Kurucu emirleri + Konak (16 ve 17 artık Konak ekranında)
        // Kan yemini: sadece kraliyet kanlı birine (ya da teklif eden Kurucu'ya) bakarken çıkar
        if (BloodOath.canRequest(p)) mask |= 1 << 18;
        if (BloodOath.canAccept(p)) mask |= 1 << 19;
        return mask;
    }

    public static void handle(ServerPlayer p, int id) {
        if (p == null) return;
        int mask = allowed(p);
        if (id < 0) {
            if (mask == 0) {
                p.displayClientMessage(Component.literal("§c✖ Kullanabileceğin bir emir yok."), true);
            } else {
                int[] cd = new int[NAMES.length];
                for (int i = 0; i < cd.length; i++) cd[i] = secondsLeft(p, i);
                Instinct instinct = INSTINCTS.get(p.getUUID());
                Net.CHANNEL.send(PacketDistributor.PLAYER.with(() -> p),
                        new Net.Wheel(mask, cd, instinct != null && instinct.active, Titans.anyFollowing(p), TitanControl.wheelState(p)));
            }
            return;
        }
        if (id >= NAMES.length) return;
        if (id >= 8 && id <= 12) {
            if (KurucuEmir.canCommand(p)) {
                KurucuEmir.shortcut(p, id);
                return;
            }
            if (KurucuEmir.otherCommanding(p) && !Titans.owned(p).isEmpty()) {
                p.displayClientMessage(Component.literal("§c✖ Kurucu emir veriyor, titanların seni dinlemiyor."), true);
                return;
            }
        }
        if ((mask & (1 << id)) == 0) {
            // Kısayol tuşundan gelir (çark zaten izinli olmayanı göstermez)
            p.displayClientMessage(Component.literal("§c✖ " + NAMES[id] + " emrini şu an kullanamazsın."), true);
            return;
        }

        if (id == 4) {
            ItemStack gun = p.getMainHandItem();
            FlareColor next = FlareColor.byId(FlareGunItem.getColor(gun).ordinal() + 1);
            gun.getOrCreateTag().putInt("FlareColor", next.ordinal());
            p.displayClientMessage(Component.literal("§7🎆 Fişek: " + next.label + " §8» §f" + next.meaning), true);
            return;
        }

        if (id == 7) {
            Hood.toggle(p);
            return;
        }
        if (id == 13) {
            ShifterStamina.toggleStealth(p);
            return;
        }
        if (id == 14) {
            KurucuEmir.toggleHud(p);
            return;
        }
        if (id == 15) {
            Paths.openList(p);
            return;
        }
        if (id == 18) {
            BloodOath.request(p);
            return;
        }
        if (id == 20) {
            KraliyetEmir.toggle(p);
            return;
        }
        if (id == 19) {
            BloodOath.accept(p);
            return;
        }
        if (id >= 8) {
            Titans.order(p, id);
            return;
        }
        if (id == 5) {
            toggle(p);
            return;
        }
        if (secondsLeft(p, id) > 0) {
            p.displayClientMessage(Component.literal("§c✖ " + NAMES[id] + " için " + secondsLeft(p, id) + " saniye beklemelisin."), true);
            return;
        }
        COOLDOWN.put(p.getUUID() + ":" + id, System.currentTimeMillis() + Math.round(cooldownSeconds(id) * 1000.0));

        if (id == 0) {
            play(p, sound("commander.sasageyo"));
            announce(p, "Kalplerinizi adayın!");
        } else if (id == 1) {
            play(p, sound("commander.susume"));
            announce(p, "İlerleyin! Geri adım yok!");
        } else if (id == 2) {
            play(p, sound("commander.erwin_speech"));
            SPEECHES.add(new Speech(p));
        } else if (id == 3) {
            play(p, sound("commander.royal_scream"));
            shakeAround(p);
            weakenAround(p);
            Titans.royalScream(p);
        } else if (id == 6) {
            Instinct instinct = INSTINCTS.computeIfAbsent(p.getUUID(), u -> new Instinct());
            instinct.power = maxPower();
            play(p, sound("commander.kenny_scream"));
            send(p, instinct);
        }
    }

    /** Çığlığın menzilindeki herkes (atan hariç) 3 saniye zayıflar. */
    private static void weakenAround(ServerPlayer p) {
        double range = KbConfig.d(KbConfig.ROYAL_SCREAM_RANGE);
        Settings cfg = Settings.get(p.server);
        int weak = cfg.get(p.getUUID(), 0), mine = cfg.get(p.getUUID(), 1), slow = cfg.get(p.getUUID(), 2);
        for (LivingEntity e : p.serverLevel().getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(range))) {
            if (e == p || e.distanceToSqr(p) > range * range) continue;
            if (e instanceof ServerPlayer sp && sp.isSpectator()) continue;
            if (weak > 0) e.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, weak * 20, 0));
            if (mine > 0) e.addEffect(new MobEffectInstance(MobEffects.DIG_SLOWDOWN, mine * 20, 0));
            if (slow > 0) e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, slow * 20, 0));
        }
    }

    public static void resetCooldowns(ServerPlayer p) {
        COOLDOWN.keySet().removeIf(key -> key.startsWith(p.getUUID() + ":"));
    }

    /** Çığlığı duyan herkesin ekranı sallanır, uzaklaştıkça zayıflar. */
    private static void shakeAround(ServerPlayer p) {
        double full = 36.0, max = 120.0;
        for (ServerPlayer other : p.serverLevel().players()) {
            double dist = Math.sqrt(other.distanceToSqr(p));
            if (dist > max) continue;
            float intensity = dist <= full ? 1.0F : (float) (1.0 - (dist - full) / (max - full));
            Net.CHANNEL.send(PacketDistributor.PLAYER.with(() -> other), new Net.Shake(120, intensity));
        }
    }

    /** Komutanın emrini, adı ve rengiyle birlikte yakındakilere bildirim olarak gösterir. */
    private static void announce(ServerPlayer p, String text) {
        IdentityData.Identity i = IdentityData.get(p.server).of(p.getUUID());
        Component name = i.registered() ? NameStyle.of(i) : Component.literal(p.getGameProfile().getName());
        Component msg = Component.literal("§6§l⚔ KOMUTAN EMRİ §8» ").append(name)
                .append(Component.literal(" §8» §f§o" + text));
        for (ServerPlayer other : p.serverLevel().players()) {
            if (other.distanceToSqr(p) <= 96.0 * 96.0) other.sendSystemMessage(msg);
        }
    }

    /** Uyanan Ackerman'ın yanındakiler fark etsin: duman, titreme ve kararma. */
    private static void awaken(ServerPlayer p) {
        p.serverLevel().sendParticles(ParticleTypes.LARGE_SMOKE, p.getX(), p.getY() + 1.0, p.getZ(), 40, 0.5, 0.8, 0.5, 0.03);
        for (ServerPlayer other : p.serverLevel().players()) {
            double dist = Math.sqrt(other.distanceToSqr(p));
            if (dist > 24.0) continue;
            boolean self = other == p;
            float falloff = self ? 1.0F : (float) (1.0 - dist / 24.0);
            Net.CHANNEL.send(PacketDistributor.PLAYER.with(() -> other), new Net.Shake(50, (self ? 0.7F : 0.5F) * falloff));
            Net.CHANNEL.send(PacketDistributor.PLAYER.with(() -> other), new Net.Dark(50, (self ? 0.75F : 0.45F) * falloff));
        }
    }

    private static void applyHealthBoost(ServerPlayer p) {
        int hearts = Settings.get(p.server).get(p.getUUID(), 6);
        if (hearts > 0 && p.getEffect(MobEffects.HEALTH_BOOST) == null) {
            p.addEffect(new MobEffectInstance(MobEffects.HEALTH_BOOST, maxPower() + 100, hearts - 1, true, false, true));
        }
    }

    private static void toggle(ServerPlayer p) {
        Instinct instinct = INSTINCTS.computeIfAbsent(p.getUUID(), u -> new Instinct());
        if (instinct.active) {
            stop(p, instinct);
        } else if (instinct.power < maxPower() / 6) {
            p.displayClientMessage(Component.literal("§c✖ Gücün henüz yeterince dolmadı."), true);
        } else {
            instinct.active = true;
            p.level().playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.WARDEN_HEARTBEAT, SoundSource.PLAYERS, 1.6F, 0.8F);
            // Uyanırken kalpler (ekstra kalpler dahil) tamamen dolar
            applyHealthBoost(p);
            p.setHealth(p.getMaxHealth());
            awaken(p);
            send(p, instinct);
        }
    }

    private static void stop(ServerPlayer p, Instinct instinct) {
        instinct.active = false;
        p.addEffect(new MobEffectInstance(MobEffects.HUNGER, 600, 3));
        p.removeEffect(MobEffects.HEALTH_BOOST);
        send(p, instinct);
    }

    private static void send(ServerPlayer p, Instinct instinct) {
        Net.CHANNEL.send(PacketDistributor.PLAYER.with(() -> p),
                new Net.Power(instinct.power * 100 / maxPower(), instinct.active));
    }

    @SubscribeEvent
    public static void instinct(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer p)) return;
        boolean ackerman = IdentityData.get(p.server).of(p.getUUID()).blood() == Bloodline.ACKERMAN;
        if (!ackerman) {
            // Kan değişti: güç ve bar tamamen kalkar
            Instinct gone = INSTINCTS.remove(p.getUUID());
            if (gone != null) {
                if (gone.active) p.removeEffect(MobEffects.HEALTH_BOOST);
                Net.CHANNEL.send(PacketDistributor.PLAYER.with(() -> p), new Net.Power(-1, false));
            }
            return;
        }
        Instinct instinct = INSTINCTS.computeIfAbsent(p.getUUID(), u -> new Instinct());
        if (instinct.active) {
            instinct.power--;
            if (instinct.power <= 0 || !p.isAlive()) {
                instinct.power = Math.max(0, instinct.power);
                stop(p, instinct);
                return;
            }
            if (p.tickCount % 4 == 0) {
                p.serverLevel().sendParticles(ParticleTypes.SMOKE, p.getX(), p.getY() + 1.0, p.getZ(), 4, 0.35, 0.7, 0.35, 0.01);
            }
            Settings cfg = Settings.get(p.server);
            int speed = cfg.get(p.getUUID(), 3), strength = cfg.get(p.getUUID(), 4);
            int resist = cfg.get(p.getUUID(), 5), hearts = cfg.get(p.getUUID(), 6);
            if (speed > 0) p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 15, speed - 1, true, false, true));
            if (strength > 0) p.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, 15, strength - 1, true, false, true));
            if (resist > 0) p.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 15, resist - 1, true, false, true));
            if (hearts > 0) {
                // Kalp artışı her tick yenilenirse can sürekli kırpılır, bu yüzden uzun süreli bir kez verilir
                MobEffectInstance cur = p.getEffect(MobEffects.HEALTH_BOOST);
                if (cur == null || cur.getDuration() < 5) {
                    p.addEffect(new MobEffectInstance(MobEffects.HEALTH_BOOST, maxPower() + 100, hearts - 1, true, false, true));
                }
            }
        } else if (instinct.power < maxPower() && p.tickCount % 4 == 0) {
            instinct.power++; // yaklaşık 2 dakikada dolar
        }
        if (p.tickCount % 5 == 0) send(p, instinct);
    }

    private static SoundEvent sound(String name) {
        return ForgeRegistries.SOUND_EVENTS.getValue(new ResourceLocation(KesifBirligi.MODID, name));
    }

    private static void play(ServerPlayer p, SoundEvent sound) {
        p.level().playSound(null, p.getX(), p.getY(), p.getZ(), sound, SoundSource.PLAYERS, 6.0F, 1.0F);
    }

    @SubscribeEvent
    public static void tick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        SPEECHES.removeIf(speech -> {
            if (speech.speaker.hasDisconnected()) return true;
            while (speech.next < LINES.length && speech.age >= LINE_TICKS[speech.next]) {
                announce(speech.speaker, LINES[speech.next++]);
            }
            if (!speech.applied && speech.age >= 164) {
                speech.applied = true;
                for (ServerPlayer other : speech.speaker.serverLevel().players()) {
                    if (other.distanceToSqr(speech.speaker) <= KbConfig.d(KbConfig.ERWIN_RANGE) * KbConfig.d(KbConfig.ERWIN_RANGE)) {
                        other.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, KbConfig.ticks(KbConfig.ERWIN_TIME), 1));
                        other.playNotifySound(sound("commander.erwin_speech_ost"), SoundSource.PLAYERS, 1.0F, 1.0F);
                    }
                }
            }
            speech.age++;
            return speech.next >= LINES.length && speech.applied;
        });
    }
}
