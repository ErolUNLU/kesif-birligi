package com.kesifbirligi;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.entity.living.LivingFallEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.network.PacketDistributor;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * ODM (3D Manevra Teçhizatı) ortak kısmı: koşum takımı içindeki teçhizat, gaz, sunucu tarafı kanca durumu.
 * Uçuş fiziği DAoT'taki gibi istemcide (OdmClient) hesaplanır.
 */
@Mod.EventBusSubscriber(modid = KesifBirligi.MODID)
public class Odm {
    public static int maxGas() {
        return KbConfig.i(KbConfig.GAS_CAPACITY);
    }

    private static final String GEAR = "Gear", GAS = "Gas", DURABILITY = "Durability";
    /** Manevra dayanıklılığı: kanca atışında 1, gazla uçarken saniyede 1 azalır; 0'da hurda (kırılmaz, kullanılamaz). */
    public static int maxDurability() {
        return KbConfig.i(KbConfig.ODM_DURABILITY);
    }

    /** Sunucu: kancası takılı oyuncular (düşme hasarı almazlar). */
    private static final Map<UUID, Boolean> HOOKED = new ConcurrentHashMap<>();
    /** Sunucu: oyuncunun kancalarının en son takıldığı canlılar. */
    private static final Map<UUID, int[]> HOOKED_ENTITIES = new ConcurrentHashMap<>();

    // ---------- Koşum takımı ve teçhizat ----------

    public static ItemStack harness(LivingEntity e) {
        ItemStack legs = e.getItemBySlot(EquipmentSlot.LEGS);
        return legs.getItem() instanceof OdmHarnessItem ? legs : ItemStack.EMPTY;
    }

    public static ItemStack gearOf(ItemStack harness) {
        if (harness.isEmpty() || !harness.hasTag() || !harness.getTag().contains(GEAR)) return ItemStack.EMPTY;
        return ItemStack.of(harness.getTag().getCompound(GEAR));
    }

    public static void setGear(ItemStack harness, ItemStack gear) {
        if (harness.isEmpty()) return;
        if (gear.isEmpty()) harness.removeTagKey(GEAR);
        else harness.getOrCreateTag().put(GEAR, gear.save(new CompoundTag()));
    }

    /** Oyuncunun taktığı koşum takımındaki ODM teçhizatı (yoksa boş). */
    public static ItemStack gear(LivingEntity e) {
        return gearOf(harness(e));
    }

    public static boolean wearsGear(LivingEntity e) {
        return gear(e).getItem() instanceof OdmGearItem;
    }

    /** Kanca atmak için o elde Manevra Kabzası olmalı (DAoT'taki gibi). */
    public static boolean isGrip(ItemStack hand) {
        return hand.getItem() instanceof BladeItem;
    }

    // ---------- Gaz ----------

    public static int gas(ItemStack gear) {
        if (!gear.hasTag() || !gear.getTag().contains(GAS)) return maxGas();
        return Math.min(maxGas(), gear.getTag().getInt(GAS));
    }

    public static void setGasOnGear(ItemStack gear, int amount) {
        gear.getOrCreateTag().putInt(GAS, Math.max(0, Math.min(maxGas(), amount)));
    }

    public static int gas(Player p) {
        return p.isCreative() ? maxGas() : gas(gear(p));
    }

    /** Koşum takımının içindeki teçhizatın gazını değiştirir. */
    public static void setGas(LivingEntity e, int amount) {
        ItemStack harness = harness(e);
        ItemStack gear = gearOf(harness);
        if (gear.isEmpty()) return;
        setGasOnGear(gear, amount);
        setGear(harness, gear);
    }

    // ---------- Dayanıklılık ----------

    public static int durability(ItemStack gear) {
        if (!gear.hasTag() || !gear.getTag().contains(DURABILITY)) return maxDurability();
        return Math.min(maxDurability(), gear.getTag().getInt(DURABILITY));
    }

    public static void setDurabilityOnGear(ItemStack gear, int amount) {
        gear.getOrCreateTag().putInt(DURABILITY, Math.max(0, Math.min(maxDurability(), amount)));
    }

    public static int durability(Player p) {
        return p.isCreative() ? maxDurability() : durability(gear(p));
    }

    /** Koşum takımının içindeki teçhizatın dayanıklılığını değiştirir. */
    public static void setDurability(LivingEntity e, int amount) {
        ItemStack harness = harness(e);
        ItemStack gear = gearOf(harness);
        if (gear.isEmpty()) return;
        setDurabilityOnGear(gear, amount);
        setGear(harness, gear);
    }

    /** İstemci aşındırınca sunucudaki teçhizata yazar (sadece azaltabilir). */
    public static void onWearSync(ServerPlayer p, int value) {
        if (p == null || !wearsGear(p) || p.isCreative()) return;
        setDurability(p, Math.min(durability(gear(p)), value));
    }

    /** Manevrayla uçarken çarpılan camlar kırılır (istemci bildirir, sunucu doğrular). */
    public static void onGlassBreak(ServerPlayer p, long[] positions) {
        if (p == null || !wearsGear(p) || p.isSpectator()) return;
        int n = 0;
        for (long l : positions) {
            if (++n > 8) break;
            net.minecraft.core.BlockPos pos = net.minecraft.core.BlockPos.of(l);
            if (p.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) > 6.0 * 6.0) continue;
            if (!isGlass(p.level().getBlockState(pos))) continue;
            p.level().destroyBlock(pos, false, p);
        }
    }

    public static boolean isGlass(net.minecraft.world.level.block.state.BlockState st) {
        return st.is(net.minecraftforge.common.Tags.Blocks.GLASS) || st.is(net.minecraftforge.common.Tags.Blocks.GLASS_PANES);
    }

    /** Kükremeyle donan (Yavaşlık X): kıpırdayamaz, Manevra kullanamaz. */
    public static final int FREEZE_AMPLIFIER = 9;

    public static boolean frozen(Player p) {
        net.minecraft.world.effect.MobEffectInstance slow = p.getEffect(net.minecraft.world.effect.MobEffects.MOVEMENT_SLOWDOWN);
        return slow != null && slow.getAmplifier() >= FREEZE_AMPLIFIER;
    }

    /** Titanı yenik düşmüş, yorgun (Halsizlik V): Manevra kullanamaz. */
    public static boolean exhausted(Player p) {
        net.minecraft.world.effect.MobEffectInstance weak = p.getEffect(net.minecraft.world.effect.MobEffects.WEAKNESS);
        return weak != null && weak.getAmplifier() >= 4;
    }

    public static boolean hasGas(Player p) {
        return p.isCreative() || gas(gear(p)) > 0;
    }

    // ---------- Sunucu ----------

    /** İstemciden gelen kanca durumu: diğer oyunculara iletilir. */
    public static void onHookUpdate(ServerPlayer p, Net.HookUpdate m) {
        if (p == null) return;
        boolean hooked = (m.leftActive() && !m.leftExtending() && !m.leftRetracting())
                || (m.rightActive() && !m.rightExtending() && !m.rightRetracting());
        if (p.isPassenger() || !wearsGear(p)) hooked = false;
        if (hooked) HOOKED.put(p.getUUID(), true);
        else HOOKED.remove(p.getUUID());
        hookDamage(p, m);
        Net.HookSync sync = new Net.HookSync(p.getId(), m);
        Net.CHANNEL.send(PacketDistributor.TRACKING_ENTITY.with(() -> p), sync);
    }

    /** Kanca bir canlıya yeni saplanınca 1 hasar ve hafif çekme (titanlar hariç, DAoT'taki gibi). */
    private static void hookDamage(ServerPlayer p, Net.HookUpdate m) {
        int left = m.leftActive() && !m.leftExtending() && !m.leftRetracting() ? m.leftEntity() : -1;
        int right = m.rightActive() && !m.rightExtending() && !m.rightRetracting() ? m.rightEntity() : -1;
        int[] prev = HOOKED_ENTITIES.getOrDefault(p.getUUID(), new int[]{-1, -1});
        if (left != -1 && left != prev[0]) stab(p, left);
        if (right != -1 && right != prev[1]) stab(p, right);
        HOOKED_ENTITIES.put(p.getUUID(), new int[]{left, right});
    }

    private static void stab(ServerPlayer p, int id) {
        net.minecraft.world.entity.Entity e = p.level().getEntity(id);
        if (!(e instanceof LivingEntity target) || target == p || target instanceof PureTitan) return;
        if (p.distanceTo(target) > 260.0) return;
        target.hurt(p.damageSources().playerAttack(p), 1.0F);
        // DAoT ODMTickHandler: kanca canlıya saplanınca kan efekti
        AaaFx.blood(p.level(), target.getX(), target.getY() + target.getBbHeight() * 0.6, target.getZ(), 1.0F);
        net.minecraft.world.phys.Vec3 push = target.position().subtract(p.position()).normalize().scale(0.4).add(0, 0.15, 0);
        target.setDeltaMovement(target.getDeltaMovement().add(push));
        target.hurtMarked = true;
    }

    /** İstemci gaz harcayınca sunucudaki teçhizata yazar. */
    public static void onGasSync(ServerPlayer p, int gas) {
        if (p == null || !wearsGear(p) || p.isCreative()) return;
        int current = gas(gear(p));
        setGas(p, Math.min(current, gas));
    }

    /** Bu titana (ya da ensesine, gözüne) kanca atmış oyuncular (Dişi Titan'ın tel koparması). */
    public static java.util.List<net.minecraft.server.level.ServerPlayer> hookedOn(ShifterTitan titan) {
        java.util.Set<Integer> ids = new java.util.HashSet<>();
        ids.add(titan.getId());
        for (net.minecraftforge.entity.PartEntity<?> part : titan.getParts()) ids.add(part.getId());
        java.util.List<net.minecraft.server.level.ServerPlayer> out = new java.util.ArrayList<>();
        if (!(titan.level() instanceof net.minecraft.server.level.ServerLevel sl)) return out;
        for (net.minecraft.server.level.ServerPlayer p : sl.players()) {
            int[] hooked = HOOKED_ENTITIES.get(p.getUUID());
            if (hooked == null || !isHooked(p)) continue;
            if (ids.contains(hooked[0]) || ids.contains(hooked[1])) out.add(p);
        }
        return out;
    }

    /** Telleri koparılan oyuncu bir süre Manevra kullanamaz (istemciye bildirilir). */
    public static void jam(net.minecraft.server.level.ServerPlayer p, int ticks) {
        Net.CHANNEL.send(PacketDistributor.PLAYER.with(() -> p), new Net.OdmJam(ticks));
    }

    public static boolean isHooked(Player p) {
        return HOOKED.containsKey(p.getUUID());
    }

    @SubscribeEvent
    public static void fall(LivingFallEvent event) {
        if (event.getEntity() instanceof Player p && wearsGear(p) && isHooked(p)) {
            event.setCanceled(true);
            return;
        }
        // ODM Botları: düşme hasarı %90 azalır
        if (OdmBootsItem.wears(event.getEntity())) event.setDistance(event.getDistance() * (1.0F - KbConfig.f(KbConfig.BOOT_FALL)));
    }

    /** Sunucu ayarlarını girişte istemciye gönderir. */
    @SubscribeEvent
    public static void login(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer sp) {
            Net.CHANNEL.send(PacketDistributor.PLAYER.with(() -> sp), new Net.ConfigSync(KbConfig.snapshot()));
        }
    }

    @SubscribeEvent
    public static void logout(PlayerEvent.PlayerLoggedOutEvent event) {
        HOOKED.remove(event.getEntity().getUUID());
        HOOKED_ENTITIES.remove(event.getEntity().getUUID());
    }
}
