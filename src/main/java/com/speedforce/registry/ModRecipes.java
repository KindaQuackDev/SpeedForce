package com.speedforce.registry;

import com.speedforce.SpeedForce;
import com.speedforce.recipe.SurroundedRecipe;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModRecipes {
    public static final DeferredRegister<RecipeSerializer<?>> SERIALIZERS = DeferredRegister.create(Registries.RECIPE_SERIALIZER, SpeedForce.MODID);

    public static final DeferredHolder<RecipeSerializer<?>, SurroundedRecipe.Serializer> SURROUNDED =
            SERIALIZERS.register("surrounded", SurroundedRecipe.Serializer::new);

    private ModRecipes() {}
}
