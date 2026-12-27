package com.kesifbirligi;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ArmorItem;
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

/** Manevra Koşum Takımı: pantolon yuvasına takılır, içine ODM teçhizatı yerleştirilir. */
public class OdmHarnessItem extends ArmorItem implements GeoItem {
    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);

    public OdmHarnessItem(Properties properties) {
        super(CloakMaterial.HARNESS, Type.LEGGINGS, properties);
    }

    @Override
    public Component getName(ItemStack stack) {
        return Component.literal("Manevra Koşum Takımı");
    }

    /** Eğilip sağ tık: içindeki teçhizatı çıkarır. */
    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player.isShiftKeyDown()) {
            ItemStack gear = Odm.gearOf(stack);
            if (gear.isEmpty()) return InteractionResultHolder.pass(stack);
            if (!level.isClientSide()) {
                Odm.setGear(stack, ItemStack.EMPTY);
                if (!player.getInventory().add(gear)) player.drop(gear, false);
                level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.ARMOR_EQUIP_IRON, SoundSource.PLAYERS, 1.0F, 1.2F);
            }
            return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
        }
        return super.use(level, player, hand);
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tip, TooltipFlag flag) {
        ItemStack gear = Odm.gearOf(stack);
        if (gear.isEmpty()) {
            tip.add(Component.literal("§7Boş. Taktıktan sonra elinde Manevra Teçhizatı ile sağ tıklayarak yerleştir."));
        } else {
            tip.add(Component.literal("§7Takılı: §b").append(gear.getHoverName()));
            tip.add(Component.literal("§7Gaz: §f" + Odm.gas(gear) + "§7/" + Odm.maxGas()));
            tip.add(Component.literal("§8Elindeyken eğilip sağ tık: Teçhizatı çıkarır."));
        }
    }

    @Override
    public void initializeClient(Consumer<IClientItemExtensions> consumer) {
        consumer.accept(new IClientItemExtensions() {
            private OdmHarnessRenderer renderer;

            @Override
            public HumanoidModel<?> getHumanoidArmorModel(LivingEntity entity, ItemStack stack, EquipmentSlot slot, HumanoidModel<?> original) {
                if (renderer == null) renderer = new OdmHarnessRenderer();
                renderer.prepForRender(entity, stack, slot, original);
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
