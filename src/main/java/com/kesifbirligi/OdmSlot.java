package com.kesifbirligi;

import com.mojang.logging.LogUtils;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.util.ObfuscationReflectionHelper;

import java.lang.reflect.Method;

/**
 * DAoT'taki gibi envanterde ODM teçhizatı yuvası (oyuncu modelinin sağında, yedek elin üstünde).
 * Yuva sadece ODM Koşum Takımı giyiliyken görünür; içindeki teçhizat koşum takımının içinde saklanır.
 */
@Mod.EventBusSubscriber(modid = KesifBirligi.MODID)
public class OdmSlot {
    public static final int X = 77, Y = 44;
    private static Method addSlot;

    @SubscribeEvent
    public static void join(EntityJoinLevelEvent event) {
        if (!(event.getEntity() instanceof Player p)) return;
        InventoryMenu menu = p.inventoryMenu;
        for (Slot s : menu.slots) if (s instanceof GearSlot) return;
        try {
            if (addSlot == null) addSlot = ObfuscationReflectionHelper.findMethod(AbstractContainerMenu.class, "m_38897_", Slot.class);
            addSlot.invoke(menu, new GearSlot(p));
        } catch (Exception e) {
            LogUtils.getLogger().error("[Keşif Birliği] ODM yuvası eklenemedi", e);
        }
    }

    public static class GearSlot extends Slot {
        private final Player player;

        public GearSlot(Player player) {
            super(new GearContainer(player), 0, X, Y);
            this.player = player;
        }

        @Override
        public boolean mayPlace(ItemStack stack) {
            return stack.getItem() instanceof OdmGearItem && !Odm.harness(player).isEmpty();
        }

        @Override
        public boolean mayPickup(Player who) {
            return !Odm.harness(player).isEmpty();
        }

        @Override
        public boolean isActive() {
            if (Odm.harness(player).isEmpty()) return false;
            // Yaratıcı envanterde vanilla yuva yerleşimi bozulmasın diye gizlenir
            return !player.level().isClientSide() || !OdmSlotClient.inCreativeInventory();
        }

        @Override
        public int getMaxStackSize() {
            return 1;
        }
    }

    /** Koşum takımının içindeki teçhizatı tek yuvalık bir kap gibi gösterir. */
    private static class GearContainer implements Container {
        private final Player player;

        GearContainer(Player player) {
            this.player = player;
        }

        @Override
        public int getContainerSize() {
            return 1;
        }

        @Override
        public boolean isEmpty() {
            return Odm.gear(player).isEmpty();
        }

        @Override
        public ItemStack getItem(int slot) {
            return Odm.gear(player);
        }

        @Override
        public ItemStack removeItem(int slot, int amount) {
            ItemStack gear = Odm.gear(player);
            if (gear.isEmpty() || amount <= 0) return ItemStack.EMPTY;
            Odm.setGear(Odm.harness(player), ItemStack.EMPTY);
            return gear;
        }

        @Override
        public ItemStack removeItemNoUpdate(int slot) {
            return removeItem(slot, 1);
        }

        @Override
        public void setItem(int slot, ItemStack stack) {
            Odm.setGear(Odm.harness(player), stack);
        }

        @Override
        public int getMaxStackSize() {
            return 1;
        }

        @Override
        public void setChanged() {
        }

        @Override
        public boolean stillValid(Player who) {
            return who == player;
        }

        @Override
        public void clearContent() {
            Odm.setGear(Odm.harness(player), ItemStack.EMPTY);
        }
    }
}
