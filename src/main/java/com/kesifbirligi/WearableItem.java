package com.kesifbirligi;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.Level;
import net.minecraftforge.client.extensions.common.IClientItemExtensions;
import software.bernie.geckolib.animatable.GeoItem;
import software.bernie.geckolib.core.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.util.GeckoLibUtil;

import javax.annotation.Nullable;
import java.util.List;
import java.util.function.Consumer;

/**
 * DAoT kıyafetleri (üniformalar, trençkotlar, Marley seti, kol bantları, kızıl atkı, Kenny'nin şapkası, tarikat cübbesi):
 * GeckoLib zırh modeli, kendi geo ve dokusuyla. Üniformalar makasla "kesilebilir" (DAoT Clipped).
 */
public class WearableItem extends ArmorItem implements GeoItem {
    /** DAoT zırh değerleri (kask, göğüs, pantolon, bot). */
    public enum Material implements ArmorMaterial {
        LEATHER("daot_leather", 1, 3, 2, 1),
        CULTIST("cultist_robe", 0, 4, 0, 0),
        RED_SCARF("red_scarf", 3, 0, 0, 0),
        MARLEY("marley_uniform", 2, 6, 4, 2),
        KENNY("kennyhat", 2, 0, 0, 0);

        private final String name;
        private final int[] defense;

        Material(String name, int helmet, int chest, int legs, int boots) {
            this.name = name;
            this.defense = new int[]{helmet, chest, legs, boots};
        }

        @Override
        public int getDurabilityForType(ArmorItem.Type type) {
            return new int[]{55, 80, 75, 65}[type.ordinal()];
        }

        @Override
        public int getDefenseForType(ArmorItem.Type type) {
            return defense[type.ordinal()];
        }

        @Override
        public int getEnchantmentValue() {
            return 15;
        }

        @Override
        public SoundEvent getEquipSound() {
            return SoundEvents.ARMOR_EQUIP_LEATHER;
        }

        @Override
        public Ingredient getRepairIngredient() {
            return Ingredient.of(Items.LEATHER);
        }

        @Override
        public String getName() {
            return KesifBirligi.MODID + ":" + name;
        }

        @Override
        public float getToughness() {
            return 0.0F;
        }

        @Override
        public float getKnockbackResistance() {
            return 0.0F;
        }
    }

    public static final String CLIPPED = "Clipped";
    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
    public final String geo, texture;
    /** Kesilmiş (kolsuz) doku; null ise kesilemez. */
    @Nullable
    public final String clippedTexture;

    public WearableItem(Material material, Type type, Properties properties, String geo, String texture, @Nullable String clippedTexture) {
        super(material, type, properties);
        this.geo = "geo/wear/" + geo + ".geo.json";
        this.texture = "textures/armor/" + texture + ".png";
        this.clippedTexture = clippedTexture == null ? null : "textures/armor/" + clippedTexture + ".png";
    }

    public static boolean clipped(ItemStack stack) {
        return stack.getTag() != null && stack.getTag().getBoolean(CLIPPED);
    }

    public boolean clippable() {
        return clippedTexture != null;
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tip, TooltipFlag flag) {
        if (clipped(stack)) tip.add(Component.literal("§7Kesilmiş"));
        else if (clippable()) tip.add(Component.literal("§8Makasla birleştirip kollarını kesebilirsin."));
    }

    @Override
    public void initializeClient(Consumer<IClientItemExtensions> consumer) {
        consumer.accept(new IClientItemExtensions() {
            private WearableRenderer renderer;

            @Override
            public HumanoidModel<?> getHumanoidArmorModel(LivingEntity entity, ItemStack stack, EquipmentSlot slot, HumanoidModel<?> original) {
                if (renderer == null) renderer = new WearableRenderer();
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
