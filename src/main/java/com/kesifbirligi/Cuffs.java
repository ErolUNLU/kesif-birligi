package com.kesifbirligi;

import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.item.ItemTossEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingEntityUseItemEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.player.AttackEntityEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.network.PacketDistributor;

import javax.annotation.Nullable;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Kelepçe sistemi: takma, çözme, kaçma, taşıma ve kısıtlamalar. */
@Mod.EventBusSubscriber(modid = KesifBirligi.MODID)
public class Cuffs {
    public static final String TAG = "ss_cuffed";
    private static int cuffTicks() {
        return Math.max(1, KbConfig.ticks(KbConfig.CUFF_TIME));
    }

    private static int breakFreeSeconds() {
        return (int) Math.max(1, Math.round(KbConfig.d(KbConfig.CUFF_BREAK)));
    }

    private static class Session {
        final UUID target;
        int ticks = 0;

        Session(UUID target) {
            this.target = target;
        }
    }

    private static final Set<UUID> CUFFED = ConcurrentHashMap.newKeySet();
    private static final Map<UUID, Integer> BREAK_FREE = new ConcurrentHashMap<>();
    private static final Map<UUID, Session> SESSIONS = new ConcurrentHashMap<>();
    private static final Map<UUID, UUID> CARRIED = new ConcurrentHashMap<>(); // kelepçeli -> taşıyan
    private static final Map<UUID, Long> COOLDOWN = new ConcurrentHashMap<>();
    /** DAoT DefeatedCarryTracker: titanı yenilen kullanıcı 45 saniye kelepçesiz taşınabilir. */
    private static final Map<UUID, Integer> DEFEATED = new ConcurrentHashMap<>();
    public static int defeatTicks() {
        return KbConfig.ticks(KbConfig.DEFEAT_TIME);
    }

    public static void markDefeated(ServerPlayer p) {
        int t = defeatTicks();
        if (t > 0) DEFEATED.put(p.getUUID(), t);
    }

    /** DAoT DefeatedCarryTracker.recover (Marley Şarabı): yenilme yorgunluğu hemen geçer. Bir şey değiştiyse true. */
    public static boolean recover(ServerPlayer p) {
        boolean was = DEFEATED.remove(p.getUUID()) != null;
        was |= removeAtLeast(p, net.minecraft.world.effect.MobEffects.WEAKNESS, 4);
        was |= removeAtLeast(p, net.minecraft.world.effect.MobEffects.MOVEMENT_SLOWDOWN, 2);
        was |= removeAtLeast(p, net.minecraft.world.effect.MobEffects.DIG_SLOWDOWN, 4);
        if (was && !isCuffed(p)) stopCarry(p.getUUID());
        return was;
    }

    private static boolean removeAtLeast(ServerPlayer p, net.minecraft.world.effect.MobEffect effect, int amplifier) {
        net.minecraft.world.effect.MobEffectInstance active = p.getEffect(effect);
        return active != null && active.getAmplifier() >= amplifier && p.removeEffect(effect);
    }

    public static boolean isDefeated(Entity e) {
        return DEFEATED.containsKey(e.getUUID());
    }

    /** Taşınabilir: kelepçeli ya da titanı yeni yenilmiş. */
    private static boolean carryable(Entity e) {
        return isCuffed(e) || isDefeated(e);
    }

    public static boolean isCuffed(Entity e) {
        return CUFFED.contains(e.getUUID()) || e.getTags().contains(TAG);
    }

    private static boolean cuffedPlayer(Player p) {
        return !p.level().isClientSide() && CUFFED.contains(p.getUUID());
    }

    private static boolean cooling(Player p) {
        long now = System.currentTimeMillis();
        if (now < COOLDOWN.getOrDefault(p.getUUID(), 0L)) return true;
        COOLDOWN.put(p.getUUID(), now + 250L);
        return false;
    }

    private static void sound(Entity e, boolean lock, float volume, float pitch) {
        e.level().playSound(null, e.getX(), e.getY(), e.getZ(),
                lock ? KesifBirligi.HANDCUFF_LOCK.get() : KesifBirligi.HANDCUFF_UNLOCK.get(),
                SoundSource.PLAYERS, volume, pitch);
    }

    private static void sync(ServerPlayer target, boolean cuffed) {
        Net.CHANNEL.send(PacketDistributor.ALL.noArg(), new Net.CuffSync(target.getUUID(), cuffed));
    }

    // ---------- Takma ve çözme ----------

    public static void cuff(Entity target) {
        CUFFED.add(target.getUUID());
        target.addTag(TAG);
        if (target instanceof ServerPlayer sp) {
            sp.sendSystemMessage(Component.literal("§c⛓ Kelepçelendin! §7Kurtulmak için §f" + breakFreeSeconds()
                    + " saniye§7 eğilip bekle. Oyundan çıksan da kelepçeli kalırsın."));
            sync(sp, true);
        }
        if (target instanceof Villager v) {
            v.getNavigation().stop();
            v.setNoAi(true);
        }
        sound(target, true, 1.0F, 1.0F);
    }

    public static void uncuff(Entity target, @Nullable Player receiver) {
        CUFFED.remove(target.getUUID());
        BREAK_FREE.remove(target.getUUID());
        CARRIED.remove(target.getUUID());
        target.removeTag(TAG);
        if (target instanceof ServerPlayer sp) {
            sp.displayClientMessage(Component.literal("§a✔ Kelepçelerden kurtuldun!"), true);
            sync(sp, false);
        }
        if (target instanceof Villager v) v.setNoAi(false);
        sound(target, false, 1.0F, 1.0F);
        if (receiver != null && !receiver.level().isClientSide()) {
            ItemStack cuffs = new ItemStack(KesifBirligi.HANDCUFFS.get());
            if (!receiver.getInventory().add(cuffs)) receiver.drop(cuffs, false);
        }
    }

    // ---------- Kelepçeleme süreci ----------

    public static void beginSession(ServerPlayer p, Entity target) {
        SESSIONS.put(p.getUUID(), new Session(target.getUUID()));
    }

    public static void cancelSession(ServerPlayer p, boolean notify) {
        if (SESSIONS.remove(p.getUUID()) != null && notify) {
            p.displayClientMessage(Component.literal("§7Kelepçeleme iptal edildi."), true);
        }
    }

    public static void tickSession(ServerPlayer p, ItemStack stack) {
        Session s = SESSIONS.get(p.getUUID());
        if (s == null) return;
        Entity target = p.serverLevel().getEntity(s.target);
        if (target == null || !target.isAlive() || p.distanceToSqr(target) > 16.0 || isCuffed(target)) {
            cancelSession(p, true);
            p.stopUsingItem();
            return;
        }
        s.ticks++;
        p.displayClientMessage(Component.literal(String.format("§e⛓ Kelepçeleniyor... §f%.1f sn", (cuffTicks() - s.ticks) / 20.0F)), true);
        if (s.ticks >= cuffTicks()) {
            SESSIONS.remove(p.getUUID());
            cuff(target);
            if (!p.getAbilities().instabuild) stack.shrink(1);
            p.displayClientMessage(Component.literal("§a✔ Kelepçelendi."), true);
            p.stopUsingItem();
        }
    }

    // ---------- Taşıma ----------

    private static UUID carriedBy(UUID carrier) {
        for (Map.Entry<UUID, UUID> e : CARRIED.entrySet()) {
            if (e.getValue().equals(carrier)) return e.getKey();
        }
        return null;
    }

    private static void stopCarry(UUID cuffed) {
        CARRIED.remove(cuffed);
    }

    // ---------- Sunucu döngüsü ----------

    @SubscribeEvent
    public static void tick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        MinecraftServer server = event.getServer();

        for (UUID id : CUFFED) {
            ServerPlayer p = server.getPlayerList().getPlayer(id);
            if (p == null) continue;
            p.zza = 0.0F;
            p.xxa = 0.0F;
            Vec3 v = p.getDeltaMovement();
            p.setDeltaMovement(0.0, Math.min(v.y, 0.0), 0.0);
            if (p.isShiftKeyDown()) {
                int t = BREAK_FREE.merge(id, 1, Integer::sum);
                float left = breakFreeSeconds() - t / 20.0F;
                if (left <= 0.0F) {
                    uncuff(p, p);
                    continue;
                }
                p.displayClientMessage(Component.literal(String.format("§e⛓ Kelepçeyi kırıyorsun... §f%.1f sn", left)), true);
                if (t % 10 == 0) {
                    sound(p, true, 0.5F, 1.3F + p.getRandom().nextFloat() * 0.2F);
                    p.serverLevel().sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.IRON_BLOCK.defaultBlockState()),
                            p.getX(), p.getY() + 0.8, p.getZ(), 8, 0.3, 0.2, 0.3, 0.05);
                }
            } else {
                BREAK_FREE.remove(id);
            }
        }

        // DAoT DefeatedCarryTracker.tick: süre boyunca halsizlik, yavaşlık ve kazma yorgunluğu sürer; bitince bırakılır
        for (UUID id : new java.util.ArrayList<>(DEFEATED.keySet())) {
            int remaining = DEFEATED.getOrDefault(id, 0) - 1;
            ServerPlayer p = server.getPlayerList().getPlayer(id);
            if (remaining > 0) {
                DEFEATED.put(id, remaining);
                if (p == null) continue;
                net.minecraft.world.effect.MobEffectInstance weakness = p.getEffect(net.minecraft.world.effect.MobEffects.WEAKNESS);
                if (weakness != null && weakness.getAmplifier() >= 4) continue;
                p.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.WEAKNESS, remaining, 4, false, false, true));
                p.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.MOVEMENT_SLOWDOWN, remaining, 2, false, false, true));
                p.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.DIG_SLOWDOWN, remaining, 4, false, false, true));
                continue;
            }
            DEFEATED.remove(id);
            if (p == null || !isCuffed(p)) stopCarry(id);
        }

        for (Map.Entry<UUID, UUID> entry : CARRIED.entrySet()) {
            UUID cuffedId = entry.getKey();
            ServerPlayer carrier = server.getPlayerList().getPlayer(entry.getValue());
            Entity cuffed = carrier == null ? null : carrier.serverLevel().getEntity(cuffedId);
            if (carrier == null || !carrier.isAlive() || cuffed == null || !cuffed.isAlive() || !carryable(cuffed)) {
                CARRIED.remove(cuffedId);
                continue;
            }
            double yaw = Math.toRadians(carrier.getYRot());
            double x = carrier.getX() + Math.sin(yaw) * 1.3;
            double z = carrier.getZ() - Math.cos(yaw) * 1.3;
            double y = carrier.getY();
            if (!cuffed.level().noCollision(cuffed, cuffed.getBoundingBox().move(x - cuffed.getX(), y - cuffed.getY(), z - cuffed.getZ()))) {
                x = carrier.getX();
                z = carrier.getZ();
            }
            if (cuffed instanceof ServerPlayer sp) sp.connection.teleport(x, y, z, carrier.getYRot(), 0.0F);
            else cuffed.moveTo(x, y, z);
            cuffed.setDeltaMovement(Vec3.ZERO);
        }
    }

    // ---------- Etkileşimler ----------

    @SubscribeEvent
    public static void interactEntity(PlayerInteractEvent.EntityInteract event) {
        Player p = event.getEntity();
        if (cuffedPlayer(p)) {
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.FAIL);
            return;
        }
        if (p.level().isClientSide() || event.getHand() != InteractionHand.MAIN_HAND) return;
        if (!(p instanceof ServerPlayer sp)) return;
        Entity target = event.getTarget();
        if (!(target instanceof Player || target instanceof Villager)) return;
        ItemStack held = p.getItemInHand(event.getHand());

        if (held.getItem() instanceof HandcuffsItem) {
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.SUCCESS);
            if (isCuffed(target)) {
                sp.displayClientMessage(Component.literal("§c✖ Bu kişi zaten kelepçeli."), true);
            } else if (target instanceof Player tp && (tp.isCreative() || tp.isSpectator())) {
                sp.displayClientMessage(Component.literal("§c✖ Bu oyuncu kelepçelenemez."), true);
            } else {
                beginSession(sp, target);
                p.startUsingItem(event.getHand());
            }
            return;
        }
        if (!carryable(target)) return;
        boolean defeatedOnly = !isCuffed(target);
        // Kelepçesiz yenik titan kullanıcısını sadece eğilip sağ tıklayınca taşırsın (DAoT)
        if (defeatedOnly && !p.isShiftKeyDown()) return;

        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.SUCCESS);
        if (!defeatedOnly && held.getItem() instanceof HandcuffsKeyItem) {
            uncuff(target, p);
            sp.displayClientMessage(Component.literal("§a✔ Kelepçeler çözüldü."), true);
        } else if (p.isShiftKeyDown() && !cooling(p)) {
            UUID carrier = CARRIED.get(target.getUUID());
            if (carrier != null && !carrier.equals(p.getUUID())) {
                sp.displayClientMessage(Component.literal("§c✖ Bu mahkumu zaten başkası taşıyor."), true);
            } else if (carrier != null) {
                stopCarry(target.getUUID());
                sp.displayClientMessage(Component.literal(defeatedOnly ? "§7Titan kullanıcısını bıraktın." : "§7Mahkumu bıraktın."), true);
            } else if (carriedBy(p.getUUID()) != null) {
                sp.displayClientMessage(Component.literal("§c✖ Zaten birini taşıyorsun."), true);
            } else {
                // Hâlâ titanının ensesindeyse oradan alınır
                if (target.getVehicle() instanceof ShifterTitan) target.stopRiding();
                CARRIED.put(target.getUUID(), p.getUUID());
                sp.displayClientMessage(Component.literal(defeatedOnly ? "§7Yenilen titan kullanıcısını taşıyorsun. Bırakmak için eğilip sağ tıkla."
                        : "§7⛓ Mahkumu taşıyorsun. Bırakmak için eğilip sağ tıkla."), true);
            }
        }
    }

    /** Taşıyan kişi eğilip sağ tıklarsa bırakır, anahtarla sağ tıklarsa kelepçeyi çözer. */
    private static boolean carrierUse(Player p, InteractionHand hand) {
        if (p.level().isClientSide() || !(p instanceof ServerPlayer sp)) return false;
        UUID carried = carriedBy(p.getUUID());
        if (carried == null) return false;
        if (p.getItemInHand(hand).getItem() instanceof HandcuffsKeyItem) {
            Entity target = sp.serverLevel().getEntity(carried);
            if (target != null && isCuffed(target)) {
                uncuff(target, p);
                return true;
            }
        }
        if (p.isShiftKeyDown() && !cooling(p)) {
            stopCarry(carried);
            sp.displayClientMessage(Component.literal("§7Mahkumu bıraktın."), true);
            return true;
        }
        return false;
    }

    @SubscribeEvent
    public static void rightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        if (cuffedPlayer(event.getEntity()) || carrierUse(event.getEntity(), event.getHand())) {
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.SUCCESS);
        }
    }

    @SubscribeEvent
    public static void rightClickItem(PlayerInteractEvent.RightClickItem event) {
        if (cuffedPlayer(event.getEntity()) || carrierUse(event.getEntity(), event.getHand())) {
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.SUCCESS);
        }
    }

    @SubscribeEvent
    public static void leftClickBlock(PlayerInteractEvent.LeftClickBlock event) {
        if (cuffedPlayer(event.getEntity())) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void attack(AttackEntityEvent event) {
        if (cuffedPlayer(event.getEntity())) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void breakBlock(BlockEvent.BreakEvent event) {
        if (cuffedPlayer(event.getPlayer())) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void placeBlock(BlockEvent.EntityPlaceEvent event) {
        if (event.getEntity() instanceof Player p && cuffedPlayer(p)) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void toss(ItemTossEvent event) {
        if (cuffedPlayer(event.getPlayer())) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void useItem(LivingEntityUseItemEvent.Start event) {
        if (event.getEntity() instanceof Player p && cuffedPlayer(p)) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void hurt(LivingHurtEvent event) {
        // Kelepçeyi kırmaya çalışırken vurulursa sayaç baştan başlar (ayardan kapatılabilir)
        if (!KbConfig.bool(KbConfig.CUFF_HIT_RESET)) return;
        if (BREAK_FREE.remove(event.getEntity().getUUID()) != null && event.getEntity() instanceof ServerPlayer sp) {
            sp.displayClientMessage(Component.literal("§c⛓ Kırma bölündü! §7Baştan başlaman gerek."), true);
        }
    }

    @SubscribeEvent
    public static void death(LivingDeathEvent event) {
        DEFEATED.remove(event.getEntity().getUUID());
        if (isCuffed(event.getEntity())) uncuff(event.getEntity(), null);
    }

    @SubscribeEvent
    public static void login(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer joiner)) return;
        if (joiner.getTags().contains(TAG)) {
            CUFFED.add(joiner.getUUID());
            sync(joiner, true);
        }
        for (UUID id : CUFFED) {
            if (!id.equals(joiner.getUUID())) {
                Net.CHANNEL.send(PacketDistributor.PLAYER.with(() -> joiner), new Net.CuffSync(id, true));
            }
        }
    }

    @SubscribeEvent
    public static void logout(PlayerEvent.PlayerLoggedOutEvent event) {
        UUID id = event.getEntity().getUUID();
        // Etiket kalır: oyuncu tekrar girince hâlâ kelepçeli olur
        CUFFED.remove(id);
        BREAK_FREE.remove(id);
        SESSIONS.remove(id);
        CARRIED.remove(id);
        CARRIED.values().removeIf(carrier -> carrier.equals(id));
    }
}
