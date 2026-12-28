package com.kesifbirligi;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;

/** Moda gömülü, düzenlenemeyen hazır kitap. Metni assets/kesif_birligi/books/<key>.md içinden okunur. */
public class PresetBookItem extends Item {
    private final String key;

    public PresetBookItem(String key, Properties props) {
        super(props);
        this.key = key;
    }

    public String key() {
        return key;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player instanceof ServerPlayer sp) Journal.open(sp, stack, null);
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    @Override
    public InteractionResult useOn(UseOnContext ctx) {
        return JournalItem.placeOnLectern(ctx);
    }
}
