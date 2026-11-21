package com.speedforce.registry;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.item.crafting.Ingredient;
import net.neoforged.neoforge.common.brewing.BrewingRecipe;
import net.neoforged.neoforge.common.crafting.DataComponentIngredient;
import net.neoforged.neoforge.event.brewing.RegisterBrewingRecipesEvent;

/** Brewing stand recipes. Registered on the game bus from {@link com.speedforce.power.Velocity9Handler}. */
public final class ModBrewing {
    /** Potion of Swiftness II + echo shard = Velocity 9. */
    public static void onRegisterBrewingRecipes(RegisterBrewingRecipesEvent event) {
        // Matches the potion contents exactly, so plain or long Swiftness (or any other potion) does not work.
        Ingredient strongSwiftness = DataComponentIngredient.of(false,
                PotionContents.createItemStack(Items.POTION, Potions.STRONG_SWIFTNESS));
        event.getBuilder().addRecipe(new BrewingRecipe(strongSwiftness, Ingredient.of(Items.ECHO_SHARD),
                new ItemStack(ModItems.VELOCITY_9.get())));
    }

    private ModBrewing() {}
}
