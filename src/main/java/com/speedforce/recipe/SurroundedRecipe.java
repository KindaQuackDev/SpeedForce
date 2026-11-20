package com.speedforce.recipe;

import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.speedforce.registry.ModRecipes;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.common.util.RecipeMatcher;

import java.util.ArrayList;
import java.util.List;

/**
 * 3x3 crafting recipe with a fixed centre item and eight surrounding ingredients that may be arranged in any order.
 * JSON: {@code {"type": "speedforce:surrounded", "center": <ingredient>, "surrounding": [8 ingredients], "result": <stack>}}.
 */
public class SurroundedRecipe implements CraftingRecipe {
    private static final int CENTER = 4;

    private final CraftingBookCategory category;
    private final Ingredient center;
    private final List<Ingredient> surrounding;
    private final ItemStack result;

    public SurroundedRecipe(CraftingBookCategory category, Ingredient center, List<Ingredient> surrounding, ItemStack result) {
        this.category = category;
        this.center = center;
        this.surrounding = List.copyOf(surrounding);
        this.result = result;
    }

    @Override
    public boolean matches(CraftingInput input, Level level) {
        if (input.width() != 3 || input.height() != 3) return false;
        if (!center.test(input.getItem(CENTER))) return false;
        List<ItemStack> ring = new ArrayList<>(8);
        for (int i = 0; i < 9; i++) {
            if (i == CENTER) continue;
            ItemStack stack = input.getItem(i);
            if (stack.isEmpty()) return false;
            ring.add(stack);
        }
        return RecipeMatcher.findMatches(ring, surrounding) != null;
    }

    @Override
    public ItemStack assemble(CraftingInput input, HolderLookup.Provider registries) {
        return result.copy();
    }

    @Override
    public boolean canCraftInDimensions(int width, int height) {
        return width >= 3 && height >= 3;
    }

    @Override
    public ItemStack getResultItem(HolderLookup.Provider registries) {
        return result;
    }

    /**
     * Laid out as a 3x3 grid with the centre ingredient in the middle; the recipe book fills a 3x3 grid in this order,
     * so auto-placement puts the egg in the centre.
     */
    @Override
    public NonNullList<Ingredient> getIngredients() {
        NonNullList<Ingredient> list = NonNullList.withSize(9, Ingredient.EMPTY);
        int ring = 0;
        for (int i = 0; i < 9; i++) {
            list.set(i, i == CENTER ? center : surrounding.get(ring++));
        }
        return list;
    }

    @Override
    public CraftingBookCategory category() {
        return category;
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return ModRecipes.SURROUNDED.get();
    }

    public static class Serializer implements RecipeSerializer<SurroundedRecipe> {
        private static final MapCodec<SurroundedRecipe> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                CraftingBookCategory.CODEC.fieldOf("category").orElse(CraftingBookCategory.MISC).forGetter(r -> r.category),
                Ingredient.CODEC_NONEMPTY.fieldOf("center").forGetter(r -> r.center),
                Ingredient.CODEC_NONEMPTY.listOf().fieldOf("surrounding")
                        .validate(list -> list.size() == 8 ? DataResult.success(list)
                                : DataResult.error(() -> "'surrounding' must have exactly 8 ingredients, got " + list.size()))
                        .forGetter(r -> r.surrounding),
                ItemStack.STRICT_CODEC.fieldOf("result").forGetter(r -> r.result)
        ).apply(i, SurroundedRecipe::new));

        private static final StreamCodec<RegistryFriendlyByteBuf, SurroundedRecipe> STREAM_CODEC = StreamCodec.composite(
                CraftingBookCategory.STREAM_CODEC, r -> r.category,
                Ingredient.CONTENTS_STREAM_CODEC, r -> r.center,
                Ingredient.CONTENTS_STREAM_CODEC.apply(ByteBufCodecs.list()), r -> r.surrounding,
                ItemStack.STREAM_CODEC, r -> r.result,
                SurroundedRecipe::new);

        @Override
        public MapCodec<SurroundedRecipe> codec() {
            return CODEC;
        }

        @Override
        public StreamCodec<RegistryFriendlyByteBuf, SurroundedRecipe> streamCodec() {
            return STREAM_CODEC;
        }
    }
}
