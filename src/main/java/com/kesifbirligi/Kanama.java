package com.kesifbirligi;

import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.network.PacketDistributor;

/**
 * Bıçakla el kesme: Farmer's Delight bıçakları (forge:tools/knives etiketi) elde, eğilip sağ tık. Avuç kesilir, 3 dakika
 * kanar. İlk kesişte 1 kalp gider; kanarken yeniden kesmek sadece süreyi yeniler. Kanarken X'e basan titan kullanıcısı
 * elini ısırmadan hemen dönüşür. Farmer's Delight yoksa etiket boş kalır, hiçbir şey olmaz.
 */
@Mod.EventBusSubscriber(modid = KesifBirligi.MODID)
public final class Kanama extends MobEffect {
    public static final TagKey<Item> KNIVES = ItemTags.create(new ResourceLocation("forge", "tools/knives"));
    public static int duration() {
        return Math.max(20, KbConfig.ticks(KbConfig.BLEED_TIME));
    }
    private static final String COOLDOWN = "kb_kesme_bekleme";

    public Kanama() {
        super(MobEffectCategory.HARMFUL, 0x8A0303);
    }

    public static boolean bleeding(LivingEntity e) {
        return e.hasEffect(KesifBirligi.KANAMA.get());
    }

    @Override
    public boolean isDurationEffectTick(int duration, int amplifier) {
        return duration % 8 == 0;
    }

    /** Kanayan elden damlalar (can götürmez). */
    @Override
    public void applyEffectTick(LivingEntity e, int amplifier) {
        if (!(e.level() instanceof ServerLevel sl)) return;
        double yaw = Math.toRadians(e.yBodyRot);
        // Sol el: gövdenin solunda, bel hizasının biraz üstü
        double x = e.getX() + Math.cos(yaw) * 0.38, z = e.getZ() + Math.sin(yaw) * 0.38;
        sl.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.REDSTONE_BLOCK.defaultBlockState()),
                x, e.getY() + e.getBbHeight() * 0.42, z, 2, 0.04, 0.02, 0.04, 0.0);
        if (e.getRandom().nextInt(2) == 0) sl.sendParticles(new net.minecraft.core.particles.DustParticleOptions(new org.joml.Vector3f(0.55F, 0.0F, 0.0F), 0.7F),
                x, e.getY() + e.getBbHeight() * 0.4, z, 1, 0.02, 0.0, 0.02, 0.0);
    }

    @SubscribeEvent
    public static void use(PlayerInteractEvent.RightClickItem event) {
        Player player = event.getEntity();
        if (event.getHand() != InteractionHand.MAIN_HAND || !player.isShiftKeyDown()) return;
        ItemStack stack = event.getItemStack();
        if (!stack.is(KNIVES)) return;
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.SUCCESS);
        if (!(player instanceof ServerPlayer p) || p.isPassenger() || Titans.inTitanForm(p) || Titans.isTransforming(p)) return;
        long now = p.level().getGameTime();
        if (now - p.getPersistentData().getLong(COOLDOWN) < 30) return;
        p.getPersistentData().putLong(COOLDOWN, now);
        cut(p);
    }

    private static void cut(ServerPlayer p) {
        boolean first = !bleeding(p);
        Net.CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> p), new Net.KnifeCut(p.getId()));
        // Bıçak avucun üstünden çekilince (animasyonun ortası) kesik açılır
        PENDING.put(p.getUUID(), new int[]{13, first ? 1 : 0});
    }

    private static final java.util.Map<java.util.UUID, int[]> PENDING = new java.util.HashMap<>();

    @SubscribeEvent
    public static void tick(net.minecraftforge.event.TickEvent.ServerTickEvent event) {
        if (event.phase != net.minecraftforge.event.TickEvent.Phase.END || PENDING.isEmpty()) return;
        PENDING.entrySet().removeIf(e -> {
            if (--e.getValue()[0] > 0) return false;
            ServerPlayer p = event.getServer().getPlayerList().getPlayer(e.getKey());
            if (p != null && p.isAlive()) open(p, e.getValue()[1] == 1);
            return true;
        });
    }

    /** Titan bedenindeyken (titan kullanıcısı ya da saf titan oyuncu) kanama olmaz: dönüşünce silinir, yenisi bulaşmaz. */
    private static boolean inTitan(net.minecraft.world.entity.LivingEntity e) {
        return e instanceof ServerPlayer p && (p.getVehicle() instanceof ShifterTitan t && t.isShifter(p) || Titans.inTitanForm(p));
    }

    @SubscribeEvent
    public static void playerTick(net.minecraftforge.event.TickEvent.PlayerTickEvent event) {
        if (event.phase != net.minecraftforge.event.TickEvent.Phase.END || event.player.level().isClientSide()) return;
        if (bleeding(event.player) && inTitan(event.player)) event.player.removeEffect(KesifBirligi.KANAMA.get());
    }

    /** Sunucu tarafı önlem: titandayken atılan eşya yere düşmez, envantere geri döner (silinmez). */
    @SubscribeEvent
    public static void toss(net.minecraftforge.event.entity.item.ItemTossEvent event) {
        if (!(event.getPlayer() instanceof ServerPlayer p) || !inTitan(p)) return;
        if (p.getVehicle() instanceof ShifterTitan st && st.isDismounting()) return; // ense halinde atılabilir
        net.minecraft.world.item.ItemStack stack = event.getEntity().getItem().copy();
        p.getInventory().add(stack);
        if (stack.isEmpty()) event.setCanceled(true);
        else event.getEntity().setItem(stack); // sığmayan kısım yere düşer, kaybolmaz
        p.inventoryMenu.broadcastChanges();
    }

    @SubscribeEvent
    public static void applicable(net.minecraftforge.event.entity.living.MobEffectEvent.Applicable event) {
        if (event.getEffectInstance().getEffect() == KesifBirligi.KANAMA.get() && inTitan(event.getEntity())) {
            event.setResult(net.minecraftforge.eventbus.api.Event.Result.DENY);
        }
    }

    private static void open(ServerPlayer p, boolean first) {
            ServerLevel sl = p.serverLevel();
            sl.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.PLAYER_HURT_SWEET_BERRY_BUSH, SoundSource.PLAYERS, 1.0F, 0.8F);
            sl.playSound(null, p.getX(), p.getY(), p.getZ(), Titans.sound("shift.handbite"), SoundSource.PLAYERS, 0.5F, 1.4F);
            double yaw = Math.toRadians(p.yBodyRot);
            double x = p.getX() - Math.sin(yaw) * 0.4 + Math.cos(yaw) * 0.25, z = p.getZ() + Math.cos(yaw) * 0.4 + Math.sin(yaw) * 0.25;
            sl.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.REDSTONE_BLOCK.defaultBlockState()),
                    x, p.getY() + 1.1, z, 18, 0.1, 0.05, 0.1, 0.08);
            if (first) p.hurt(p.damageSources().generic(), 2.0F);
            p.addEffect(new MobEffectInstance(KesifBirligi.KANAMA.get(), duration(), 0, false, false, true));
            if (ShifterStamina.isShifter(p)) {
                p.displayClientMessage(Component.literal("§4🩸 Elin kanıyor. §7Kanarken dönüşürsen ısırmana gerek kalmaz."), true);
            } else {
                p.displayClientMessage(Component.literal("§4🩸 Elin kanıyor."), true);
            }
    }
}
