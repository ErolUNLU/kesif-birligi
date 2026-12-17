package com.kesifbirligi;

import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;

public enum CloakMaterial implements ArmorMaterial {
    GREEN("cloak_green", 220, 3),
    GOLD("cloak_gold", 480, 6),
    BLACK("cloak_black", 220, 3),
    HARNESS("odm_harness", 300, 2),
    BOOTS("odm_boots", 300, 2),
    GLASSES("zeke_glasses", 120, 1);

    private final String name;
    private final int durability;
    private final int defense;

    CloakMaterial(String name, int durability, int defense) {
        this.name = name;
        this.durability = durability;
        this.defense = defense;
    }

    @Override
    public int getDurabilityForType(ArmorItem.Type type) {
        return durability;
    }

    @Override
    public int getDefenseForType(ArmorItem.Type type) {
        return defense;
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
