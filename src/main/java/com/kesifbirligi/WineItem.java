package com.kesifbirligi;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUtils;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;

import javax.annotation.Nullable;
import java.util.List;

/**
 * DAoT WineItem: içince 20 saniye mide bulantısı.
 * Marley Şarabı yenilme yorgunluğunu hemen giderir; Eski Şarap 1 saniye sonra titan izlerini siler.
 */
public class WineItem extends Item {
    private final boolean curesDefeat;

    public WineItem(Properties properties, boolean curesDefeat) {
        super(properties);
        this.curesDefeat = curesDefeat;
    }

    @Override
    public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity user) {
        if (!level.isClientSide()) {
            user.addEffect(new MobEffectInstance(MobEffects.CONFUSION, 400, 0));
            if (user instanceof ServerPlayer sp) {
                if (curesDefeat) {
                    if (Cuffs.recover(sp)) sp.displayClientMessage(Component.literal("§a✔ Yorgunluğun geçti."), true);
                } else {
                    ShifterMarks.clearAfterDelay(sp, 20);
                }
            }
        }
        if (user instanceof Player player) {
            player.awardStat(Stats.ITEM_USED.get(this));
            if (!player.getAbilities().instabuild) stack.shrink(1);
        }
        return stack;
    }

    @Override
    public int getUseDuration(ItemStack stack) {
        return 32;
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        return UseAnim.DRINK;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        return ItemUtils.startUsingInstantly(level, player, hand);
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tip, TooltipFlag flag) {
        tip.add(Component.literal(curesDefeat ? "§7Yenilme yorgunluğunu hemen giderir." : "§7Yüzdeki titan izlerini siler."));
        tip.add(Component.literal("§820 saniye mide bulantısı verir."));
    }
}
