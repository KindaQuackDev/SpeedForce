package com.speedforce.gametest;

import com.speedforce.SpeedForce;
import com.speedforce.registry.ModItems;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;

/**
 * Automated checks run with {@code ./gradlew runGameTestServer}. Only active when the {@code speedforce} namespace is
 * enabled for game tests (the dev runs enable it), so they never run in normal play.
 */
@GameTestHolder(SpeedForce.MODID)
@PrefixGameTestTemplate(false)
public final class SpeedForceGameTests {
    private static final List<Item> RING = List.of(Items.NETHERITE_INGOT, Items.DIAMOND, Items.EMERALD, Items.AMETHYST_SHARD,
            Items.ECHO_SHARD, Items.NETHER_STAR, Items.PRISMARINE_CRYSTALS, Items.HEART_OF_THE_SEA);

    /** Builds a 3x3 grid: {@code center} in the middle, {@code ring} around it in reading order. */
    private static CraftingInput grid(Item center, List<Item> ring) {
        List<ItemStack> stacks = new ArrayList<>(9);
        int r = 0;
        for (int i = 0; i < 9; i++) {
            stacks.add(new ItemStack(i == 4 ? center : ring.get(r++)));
        }
        return CraftingInput.of(3, 3, stacks);
    }

    private static ItemStack craft(GameTestHelper helper, CraftingInput input) {
        return helper.getLevel().getRecipeManager().getRecipeFor(RecipeType.CRAFTING, input, helper.getLevel())
                .map(holder -> holder.value().assemble(input, helper.getLevel().registryAccess()))
                .orElse(ItemStack.EMPTY);
    }

    @GameTest(template = "empty")
    public static void stoneRecipeAcceptsAnyRingOrder(GameTestHelper helper) {
        // Two different arrangements of the outer ring must both work.
        List<Item> reversed = new ArrayList<>(RING);
        java.util.Collections.reverse(reversed);
        List<Item> shuffled = List.of(Items.ECHO_SHARD, Items.HEART_OF_THE_SEA, Items.DIAMOND, Items.NETHER_STAR,
                Items.NETHERITE_INGOT, Items.PRISMARINE_CRYSTALS, Items.AMETHYST_SHARD, Items.EMERALD);
        for (List<Item> ring : List.of(RING, reversed, shuffled)) {
            ItemStack result = craft(helper, grid(Items.DRAGON_EGG, ring));
            helper.assertTrue(result.is(ModItems.PHILOSOPHERS_STONE.get()),
                    "Expected a Philosopher's Stone for ring " + ring + " but got " + result);
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void stoneRecipeNeedsEggInCentre(GameTestHelper helper) {
        // Egg swapped into a corner, diamond in the middle: same items, wrong layout.
        List<Item> ring = new ArrayList<>(RING);
        ring.set(ring.indexOf(Items.DIAMOND), Items.DRAGON_EGG);
        ItemStack result = craft(helper, grid(Items.DIAMOND, ring));
        helper.assertTrue(result.isEmpty(), "Recipe must not match without the dragon egg in the centre, got " + result);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void stoneRecipeNeedsEveryRingItem(GameTestHelper helper) {
        List<Item> ring = new ArrayList<>(RING);
        ring.set(ring.indexOf(Items.NETHER_STAR), Items.DIAMOND); // two diamonds, no nether star
        ItemStack result = craft(helper, grid(Items.DRAGON_EGG, ring));
        helper.assertTrue(result.isEmpty(), "Recipe must not match with a missing ring ingredient, got " + result);
        helper.succeed();
    }
}
