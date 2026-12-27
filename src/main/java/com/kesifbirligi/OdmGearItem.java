package com.kesifbirligi;

import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import software.bernie.geckolib.animatable.GeoItem;
import software.bernie.geckolib.core.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.core.animation.AnimationController;
import software.bernie.geckolib.core.object.PlayState;
import software.bernie.geckolib.util.GeckoLibUtil;

import javax.annotation.Nullable;
import java.util.List;

/** Manevra Teçhizatı (3D Manevra): koşum takımına takılır. Gaz taşır, iki elde Manevra Kabzası ile kanca atılır. */
public class OdmGearItem extends Item implements GeoItem {
    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);

    public OdmGearItem(Properties properties) {
        super(properties);
    }

    @Override
    public Component getName(ItemStack stack) {
        return Component.literal(Odm.durability(stack) <= 0 ? "§8Hurda Manevra" : "Manevra Teçhizatı");
    }

    /** Sağ tık: taktığın koşum takımına yerleştirir (içindekiyle yer değiştirir). */
    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        ItemStack harness = Odm.harness(player);
        if (harness.isEmpty()) {
            if (!level.isClientSide()) {
                player.displayClientMessage(Component.literal("§c✖ Önce bir Manevra Koşum Takımı giymelisin."), true);
            }
            return InteractionResultHolder.fail(stack);
        }
        if (!level.isClientSide()) {
            ItemStack old = Odm.gearOf(harness);
            Odm.setGear(harness, stack.copyWithCount(1));
            stack.shrink(1);
            level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.ARMOR_EQUIP_IRON, SoundSource.PLAYERS, 1.0F, 1.0F);
            player.displayClientMessage(Component.literal("§a✔ Manevra Teçhizatı koşum takımına takıldı."), true);
            if (!old.isEmpty()) {
                if (stack.isEmpty()) return InteractionResultHolder.success(old);
                if (!player.getInventory().add(old)) player.drop(old, false);
            }
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tip, TooltipFlag flag) {
        int gas = Odm.gas(stack);
        String color = gas > 250 ? "§b" : gas > 100 ? "§e" : "§c";
        tip.add(Component.literal("§7Gaz: " + color + gas + "§7/" + Odm.maxGas()));
        int dur = Odm.durability(stack);
        float f = dur / (float) Odm.maxDurability();
        String dc = f > 0.5F ? "§a" : f > 0.25F ? "§e" : f > 0.0F ? "§c" : "§8";
        tip.add(Component.literal("§7Dayanıklılık: " + dc + dur + "§7/" + Odm.maxDurability()));
        if (dur <= 0) tip.add(Component.literal("§8Hurda: artık kullanılamaz, tamir edilemez."));
        else if (f < 0.5F) tip.add(Component.literal("§7Yıprandı: teller ara ara dolanabilir."));
        tip.add(Component.literal("§7Koşum takımını giyip bununla sağ tıkla: Teçhizatı takar."));
        tip.add(Keys.key(Keys.LEFT_HOOK).append(Component.literal(" §7/ ")).append(Keys.key(Keys.RIGHT_HOOK)).append(Component.literal("§7: Sol / sağ kanca")));
        tip.add(Keys.line("§7Gaz (hızlanma): ", Keys.JUMP, ""));
        tip.add(Keys.key(Keys.FORWARD).append(Component.literal(" §7/ ")).append(Keys.key(Keys.BACK)).append(Component.literal("§7: Yüksel / alçal  ")).append(Keys.key(Keys.LEFT)).append(Component.literal(" §7/ ")).append(Keys.key(Keys.RIGHT)).append(Component.literal("§7: Etrafında dön")));
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "controller", 20, state -> PlayState.CONTINUE));
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return cache;
    }
}
