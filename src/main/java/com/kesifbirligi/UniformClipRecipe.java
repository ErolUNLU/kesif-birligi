package com.kesifbirligi;

import net.minecraft.core.NonNullList;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;

/** DAoT UniformClipRecipe / UniformUnclipRecipe: üniforma + makas = kesilmiş üniforma (ve tersi). Makas geri verilir. */
public class UniformClipRecipe extends CustomRecipe {
    private final boolean clip;

    public UniformClipRecipe(ResourceLocation id, CraftingBookCategory category, boolean clip) {
        super(id, category);
        this.clip = clip;
    }

    private ItemStack find(CraftingContainer input) {
        ItemStack uniform = ItemStack.EMPTY;
        int shears = 0;
        for (int i = 0; i < input.getContainerSize(); i++) {
            ItemStack s = input.getItem(i);
            if (s.isEmpty()) continue;
            if (s.getItem() instanceof WearableItem w && w.clippable() && WearableItem.clipped(s) != clip) {
                if (!uniform.isEmpty()) return ItemStack.EMPTY;
                uniform = s;
            } else if (s.is(Items.SHEARS)) {
                shears++;
            } else {
                return ItemStack.EMPTY;
            }
        }
        return shears == 1 ? uniform : ItemStack.EMPTY;
    }

    @Override
    public boolean matches(CraftingContainer input, Level level) {
        return !find(input).isEmpty();
    }

    @Override
    public ItemStack assemble(CraftingContainer input, RegistryAccess access) {
        ItemStack uniform = find(input);
        if (uniform.isEmpty()) return ItemStack.EMPTY;
        ItemStack result = uniform.copy();
        result.setCount(1);
        if (clip) result.getOrCreateTag().putBoolean(WearableItem.CLIPPED, true);
        else if (result.getTag() != null) {
            result.getTag().remove(WearableItem.CLIPPED);
            if (result.getTag().isEmpty()) result.setTag(null);
        }
        return result;
    }

    @Override
    public NonNullList<ItemStack> getRemainingItems(CraftingContainer input) {
        NonNullList<ItemStack> remaining = NonNullList.withSize(input.getContainerSize(), ItemStack.EMPTY);
        for (int i = 0; i < input.getContainerSize(); i++) {
            ItemStack s = input.getItem(i);
            if (s.is(Items.SHEARS)) remaining.set(i, s.copy());
        }
        return remaining;
    }

    @Override
    public boolean canCraftInDimensions(int width, int height) {
        return width * height >= 2;
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return clip ? KesifBirligi.UNIFORM_CLIP.get() : KesifBirligi.UNIFORM_UNCLIP.get();
    }
}
