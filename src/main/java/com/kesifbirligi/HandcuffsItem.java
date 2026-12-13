package com.kesifbirligi;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;

import javax.annotation.Nullable;
import java.util.List;

/** Kelepçe: oyuncuya veya köylüye sağ tık basılı tutulunca takılır. Asıl iş Cuffs sınıfında. */
public class HandcuffsItem extends Item {
    public HandcuffsItem(Properties properties) {
        super(properties);
    }

    @Override
    public int getUseDuration(ItemStack stack) {
        return 72000;
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        return UseAnim.BOW;
    }

    @Override
    public void onUseTick(Level level, LivingEntity user, ItemStack stack, int remaining) {
        if (!level.isClientSide() && user instanceof ServerPlayer p) Cuffs.tickSession(p, stack);
    }

    @Override
    public void releaseUsing(ItemStack stack, Level level, LivingEntity user, int timeLeft) {
        if (!level.isClientSide() && user instanceof ServerPlayer p) Cuffs.cancelSession(p, true);
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tip, TooltipFlag flag) {
        tip.add(Component.literal("§7Bir oyuncuya veya köylüye sağ tık basılı tut: kelepçelenir."));
        tip.add(Component.literal("§8Eğilip sağ tıkla: kelepçeli kişiyi taşı / bırak."));
    }
}
