package com.kesifbirligi;

import com.mojang.logging.LogUtils;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameRules;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** keepInventory açıkken modun zırhları (ODM koşum takımı, botlar, pelerin, gözlük) ölünce kesinlikle kaybolmaz. */
@Mod.EventBusSubscriber(modid = KesifBirligi.MODID)
public class KeepGear {
    private static final EquipmentSlot[] ARMOR = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
    private static final Map<UUID, Map<EquipmentSlot, ItemStack>> SAVED = new HashMap<>();

    private static boolean ours(ItemStack stack) {
        ResourceLocation id = ForgeRegistries.ITEMS.getKey(stack.getItem());
        return !stack.isEmpty() && id != null && id.getNamespace().equals(KesifBirligi.MODID);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void death(LivingDeathEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer p) || event.isCanceled()) return;
        if (!p.serverLevel().getGameRules().getBoolean(GameRules.RULE_KEEPINVENTORY)) return;
        Map<EquipmentSlot, ItemStack> map = new EnumMap<>(EquipmentSlot.class);
        for (EquipmentSlot slot : ARMOR) {
            ItemStack s = p.getItemBySlot(slot);
            if (ours(s)) map.put(slot, s.copy());
        }
        if (map.isEmpty()) SAVED.remove(p.getUUID());
        else SAVED.put(p.getUUID(), map);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void clone(PlayerEvent.Clone event) {
        if (event.isWasDeath()) restore(event.getEntity(), false);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void respawn(PlayerEvent.PlayerRespawnEvent event) {
        if (!event.isEndConquered()) restore(event.getEntity(), true);
    }

    private static void restore(Player p, boolean last) {
        Map<EquipmentSlot, ItemStack> map = last ? SAVED.remove(p.getUUID()) : SAVED.get(p.getUUID());
        if (map == null || !(p instanceof ServerPlayer sp)) return;
        if (!sp.serverLevel().getGameRules().getBoolean(GameRules.RULE_KEEPINVENTORY)) return;
        for (Map.Entry<EquipmentSlot, ItemStack> e : map.entrySet()) {
            ItemStack want = e.getValue();
            if (has(p, want)) continue;
            if (p.getItemBySlot(e.getKey()).isEmpty()) p.setItemSlot(e.getKey(), want.copy());
            else if (!p.getInventory().add(want.copy())) p.drop(want.copy(), false);
            LogUtils.getLogger().warn("[Keşif Birliği] {} ölünce kaybolan {} geri verildi (keepInventory açık).",
                    p.getGameProfile().getName(), ForgeRegistries.ITEMS.getKey(want.getItem()));
        }
    }

    private static boolean has(Player p, ItemStack want) {
        for (EquipmentSlot slot : ARMOR) if (p.getItemBySlot(slot).is(want.getItem())) return true;
        for (ItemStack s : p.getInventory().items) if (s.is(want.getItem())) return true;
        return p.getOffhandItem().is(want.getItem());
    }
}
