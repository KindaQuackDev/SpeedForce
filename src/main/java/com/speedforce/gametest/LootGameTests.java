package com.speedforce.gametest;

import com.speedforce.SpeedForce;
import com.speedforce.registry.ModItems;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** The Philosopher's Stone is a very rare desert temple find (0.1% per chest), added by a global loot modifier. */
@GameTestHolder(SpeedForce.MODID)
@PrefixGameTestTemplate(false)
public final class LootGameTests {
    private static final int ROLLS = 40000;

    /** How many of {@link #ROLLS} chest rolls of {@code table} contain a Philosopher's Stone. */
    private static int stonesIn(GameTestHelper helper, String table) {
        LootTable lootTable = helper.getLevel().getServer().reloadableRegistries()
                .getLootTable(ResourceKey.create(Registries.LOOT_TABLE, ResourceLocation.parse(table)));
        LootParams params = new LootParams.Builder(helper.getLevel())
                .withParameter(LootContextParams.ORIGIN, helper.absoluteVec(net.minecraft.world.phys.Vec3.ZERO))
                .create(LootContextParamSets.CHEST);
        int found = 0;
        for (int i = 0; i < ROLLS; i++) {
            boolean hasStone = false;
            for (ItemStack stack : lootTable.getRandomItems(params)) {
                if (stack.is(ModItems.PHILOSOPHERS_STONE.get())) hasStone = true;
            }
            if (hasStone) found++;
        }
        return found;
    }

    @GameTest(template = "empty", timeoutTicks = 200)
    public static void stoneIsAVeryRareDesertTempleFind(GameTestHelper helper) {
        int found = stonesIn(helper, "minecraft:chests/desert_pyramid");
        // 0.1% per chest: ~40 of 40000; generous bounds so the test isn't flaky.
        helper.assertTrue(found >= 10 && found <= 100,
                "Expected about 0.1% of desert temple chests to hold a stone, got " + found + " of " + ROLLS);
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 200)
    public static void stoneOnlyInDesertTemples(GameTestHelper helper) {
        int found = stonesIn(helper, "minecraft:chests/simple_dungeon");
        helper.assertTrue(found == 0, "Dungeon chests must not hold the stone, got " + found);
        helper.succeed();
    }
}
