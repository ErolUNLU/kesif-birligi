package com.kesifbirligi;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.network.chat.Component;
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

/** Manevra Botları: düşme hasarını %90 azaltır. */
public class OdmBootsItem extends ArmorItem implements GeoItem {
    public static final float FALL_DAMAGE_REDUCTION = 0.9F;
    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);

    public OdmBootsItem(Properties properties) {
        super(CloakMaterial.BOOTS, Type.BOOTS, properties);
    }

    public static boolean wears(LivingEntity e) {
        return e.getItemBySlot(EquipmentSlot.FEET).getItem() instanceof OdmBootsItem;
    }

    @Override
    public Component getName(ItemStack stack) {
        return Component.literal("Manevra Botları");
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tip, TooltipFlag flag) {
        tip.add(Component.literal("§a%90 düşme hasarı azaltma"));
    }

    @Override
    public void initializeClient(Consumer<IClientItemExtensions> consumer) {
        consumer.accept(new IClientItemExtensions() {
            private KbArmorRenderer<OdmBootsItem> renderer;

            @Override
            public HumanoidModel<?> getHumanoidArmorModel(LivingEntity entity, ItemStack stack, EquipmentSlot slot, HumanoidModel<?> original) {
                if (renderer == null) renderer = new KbArmorRenderer<>("geo/odm/odm_boots.geo.json", "textures/armor/odm_boots.png");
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
