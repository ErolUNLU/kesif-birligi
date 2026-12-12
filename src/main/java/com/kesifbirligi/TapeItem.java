package com.kesifbirligi;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

public class TapeItem extends Item {
    public TapeItem(Properties properties) {
        super(properties);
    }

    private static void measure(ServerPlayer viewer, ServerPlayer target) {
        int cm = IdentityData.get(viewer.server).of(target.getUUID()).height();
        viewer.sendSystemMessage(Component.literal("§e📏 ").append(target.getDisplayName())
                .append(Component.literal("§7: §a" + cm + " cm §8(" + AoTSurnames.imperial(cm) + ")")));
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player user, InteractionHand hand) {
        if (user instanceof ServerPlayer p) measure(p, p);
        return InteractionResultHolder.sidedSuccess(user.getItemInHand(hand), level.isClientSide());
    }

    @Override
    public InteractionResult interactLivingEntity(ItemStack stack, Player user, LivingEntity target, InteractionHand hand) {
        if (!(target instanceof Player)) return InteractionResult.PASS;
        if (user instanceof ServerPlayer p && target instanceof ServerPlayer t) measure(p, t);
        return InteractionResult.sidedSuccess(user.level().isClientSide());
    }
}
