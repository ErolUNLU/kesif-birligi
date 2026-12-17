package com.kesifbirligi;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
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

/** Kapüşonlu pelerin: göğüs slotuna takılır, emir çarkından kapüşon açılıp kapanır. */
public class CloakItem extends ArmorItem implements GeoItem {
    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
    public final boolean gold;
    /** Doku adı (textures/armor/<ad>.png ve <ad>_down.png). */
    public final String texture;

    public CloakItem(ArmorMaterial material, Type type, Properties properties, boolean gold) {
        this(material, type, properties, gold, gold ? "cloak_gold" : "cloak_green");
    }

    public CloakItem(ArmorMaterial material, Type type, Properties properties, boolean gold, String texture) {
        super(material, type, properties);
        this.gold = gold;
        this.texture = texture;
    }

    @Override
    public void initializeClient(Consumer<IClientItemExtensions> consumer) {
        consumer.accept(new IClientItemExtensions() {
            private CloakRenderer renderer;

            @Override
            public HumanoidModel<?> getHumanoidArmorModel(LivingEntity entity, ItemStack stack,
                                                          EquipmentSlot slot, HumanoidModel<?> original) {
                if (renderer == null) renderer = new CloakRenderer();
                CloakModel.hoodUp = Net.HOODED.contains(entity.getUUID());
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

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tip, TooltipFlag flag) {
        if (gold) tip.add(Component.literal("§6§lAs Ymir Gave, So Shall We."));
        tip.add(Keys.line("§7Kapüşonu emir çarkından ", Keys.WHEEL, " §7takıp indirebilirsin."));
        tip.add(Component.literal("§8Kapüşon takılıyken isim etiketin kimseye görünmez."));
    }
}
