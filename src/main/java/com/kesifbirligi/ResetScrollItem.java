package com.kesifbirligi;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

public class ResetScrollItem extends Item {
    public ResetScrollItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player user, InteractionHand hand) {
        ItemStack stack = user.getItemInHand(hand);
        if (user instanceof ServerPlayer p) {
            // Eğilerek kullanınca sıfırlar, böylece yanlışlıkla silinmez
            if (!p.isShiftKeyDown()) {
                p.sendSystemMessage(Component.literal("§eKimliğini sıfırlamak için eğilip sağ tıkla."));
            } else {
                IdentityData data = IdentityData.get(p.server);
                IdentityData.Identity old = data.of(p.getUUID());
                data.put(p.getUUID(), new IdentityData.Identity("", old.surname(), old.height(), old.blood()));
                Net.syncAll(p.server);
                if (!p.getAbilities().instabuild) stack.shrink(1);
                IdentityEvents.open(p, false);
            }
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
    }
}
