package com.kesifbirligi;

import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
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
import net.minecraftforge.client.extensions.common.IClientItemExtensions;
import software.bernie.geckolib.animatable.GeoItem;
import software.bernie.geckolib.core.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.util.GeckoLibUtil;

import javax.annotation.Nullable;
import java.util.List;
import java.util.function.Consumer;

/** Gaz Tüpü: Buz Patlaması Kristali ile dolar, eğilip sağ tıklayınca Manevra Teçhizatı'na gaz aktarır. */
public class GasCanisterItem extends Item implements GeoItem {
    private static final String KEY = "CanisterGas";
    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);

    public GasCanisterItem(Properties properties) {
        super(properties);
    }

    public static int getGas(ItemStack stack) {
        return stack.hasTag() ? Math.min(Odm.maxGas(), stack.getTag().getInt(KEY)) : 0;
    }

    public static void setGas(ItemStack stack, int amount) {
        stack.getOrCreateTag().putInt(KEY, Math.max(0, Math.min(Odm.maxGas(), amount)));
    }

    @Override
    public Component getName(ItemStack stack) {
        return Component.literal("Gaz Tüpü");
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player.isShiftKeyDown()) {
            if (!Odm.wearsGear(player)) return InteractionResultHolder.pass(stack);
            int canister = getGas(stack);
            int missing = Odm.maxGas() - Odm.gas(Odm.gear(player));
            if (canister <= 0 || missing <= 0) return InteractionResultHolder.pass(stack);
            if (!level.isClientSide()) {
                int transfer = Math.min(canister, missing);
                Odm.setGas(player, Odm.gas(Odm.gear(player)) + transfer);
                setGas(stack, canister - transfer);
                level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.BUCKET_FILL_LAVA, SoundSource.PLAYERS, 1.0F, 2.0F);
                player.displayClientMessage(Component.literal("§a✔ Manevra Teçhizatı'na §f" + transfer + "§a gaz aktarıldı."), true);
            }
            return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
        }
        int current = getGas(stack);
        if (current >= Odm.maxGas()) {
            if (!level.isClientSide()) player.displayClientMessage(Component.literal("§c✖ Gaz tüpü zaten dolu."), true);
            return InteractionResultHolder.fail(stack);
        }
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            ItemStack inv = player.getInventory().getItem(i);
            if (!(inv.getItem() == KesifBirligi.ICE_BURST.get())) continue;
            if (!level.isClientSide()) {
                if (!player.isCreative()) inv.shrink(1);
                setGas(stack, Math.min(current + KbConfig.i(KbConfig.ICE_GAS), Odm.maxGas()));
                level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.BUCKET_FILL_LAVA, SoundSource.PLAYERS, 1.0F, 2.0F);
            }
            return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
        }
        if (!level.isClientSide()) player.displayClientMessage(Component.literal("§c✖ Envanterinde Buz Patlaması Kristali yok."), true);
        return InteractionResultHolder.fail(stack);
    }

    @Override
    public boolean isBarVisible(ItemStack stack) {
        return getGas(stack) > 0;
    }

    @Override
    public int getBarWidth(ItemStack stack) {
        return Math.round(getGas(stack) * 13.0F / Odm.maxGas());
    }

    @Override
    public int getBarColor(ItemStack stack) {
        float ratio = getGas(stack) / (float) Odm.maxGas();
        return ((int) (255 * (1 - ratio)) << 16) | ((int) (255 * ratio) << 8);
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tip, TooltipFlag flag) {
        int gas = getGas(stack);
        String color = gas > 250 ? "§b" : gas > 100 ? "§e" : "§c";
        tip.add(Component.literal("§7Gaz: " + color + gas + "§7/" + Odm.maxGas()));
        tip.add(Component.literal("§8Sağ tık: Buz Patlaması Kristali ile doldurur."));
        tip.add(Component.literal("§8Eğilip sağ tık: Manevra Teçhizatı'na gaz aktarır."));
    }

    @Override
    public void initializeClient(Consumer<IClientItemExtensions> consumer) {
        consumer.accept(new IClientItemExtensions() {
            private BlockEntityWithoutLevelRenderer renderer;

            @Override
            public BlockEntityWithoutLevelRenderer getCustomRenderer() {
                if (renderer == null) renderer = new GasCanisterRenderer();
                return renderer;
            }
        });
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return cache;
    }
}
