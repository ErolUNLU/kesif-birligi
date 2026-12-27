package com.kesifbirligi;

import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import javax.annotation.Nullable;
import java.util.List;

/** Köylü Mührü: bir MCA köylüsüne sağ tıklayınca kısıt paneli açılır (sadece yaratıcı moddan). */
public class VillagerSealItem extends Item {
    public VillagerSealItem(Properties properties) {
        super(properties);
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tip, TooltipFlag flag) {
        tip.add(Component.literal("§7Bir köylüye sağ tıkla: evlilik, meslek, el eşyası ve büyüme kısıtları."));
    }
}
