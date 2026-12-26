package com.kesifbirligi;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import top.theillusivec4.curios.api.CuriosApi;
import top.theillusivec4.curios.api.SlotContext;
import top.theillusivec4.curios.api.type.capability.ICurioItem;

/** Kol bantları (Marley): Curios'taki Kol Bandı slotuna takılır, üniformanın üstünde görünür (göğüs zırhı yerine takılmaz). */
@Mod.EventBusSubscriber(modid = KesifBirligi.MODID)
public class ArmbandItem extends WearableItem implements ICurioItem {
    /** Curios slotu (data/kesif_birligi/curios/slots/kolbandi.json). */
    public static final String SLOT = "kolbandi";

    public ArmbandItem(Material material, Type type, Properties properties, String geo, String texture) {
        super(material, type, properties, geo, texture, null);
    }

    /** Göğüs zırhı yerine takılmaz. */
    @Override
    public boolean canEquip(ItemStack stack, EquipmentSlot armorType, Entity entity) {
        return false;
    }

    /** Sağ tık: zırh yerine değil, Kol Bandı slotuna takılır (Curios). */
    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        return InteractionResultHolder.pass(player.getItemInHand(hand));
    }

    @Override
    public boolean canEquipFromUse(SlotContext slotContext, ItemStack stack) {
        return true;
    }

    /** Eskiden göğüs zırhı yerine takılmış kol bandı Kol Bandı slotuna taşınır (slot doluysa envantere, o da doluysa yere). */
    private static void migrate(ServerPlayer p) {
        ItemStack chest = p.getItemBySlot(EquipmentSlot.CHEST);
        if (!(chest.getItem() instanceof ArmbandItem)) return;
        ItemStack stack = chest.copy();
        p.setItemSlot(EquipmentSlot.CHEST, ItemStack.EMPTY);
        boolean placed = CuriosApi.getCuriosInventory(p).resolve().flatMap(h -> h.getStacksHandler(SLOT)).map(sh -> {
            if (sh.getStacks().getSlots() > 0 && sh.getStacks().getStackInSlot(0).isEmpty()) {
                sh.getStacks().setStackInSlot(0, stack);
                return true;
            }
            return false;
        }).orElse(false);
        if (!placed && !p.getInventory().add(stack)) p.drop(stack, false);
    }

    @SubscribeEvent
    public static void tick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || event.getServer().getTickCount() % 20 != 7) return;
        for (ServerPlayer p : event.getServer().getPlayerList().getPlayers()) migrate(p);
    }
}
