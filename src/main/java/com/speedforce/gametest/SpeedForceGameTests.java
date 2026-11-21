package com.speedforce.gametest;

import com.speedforce.SpeedForce;
import com.speedforce.power.LightningColor;
import com.speedforce.power.SpeedAbility;
import com.speedforce.power.SpeedData;
import com.speedforce.power.SpeedPowerHandler;
import com.speedforce.power.SpeedStates;
import com.speedforce.registry.ModItems;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.MoverType;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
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

    // ------------------------------------------------------------------ lightning-strike origin

    private static ServerPlayer playerWithEffects(GameTestHelper helper, int effects) {
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.setGameMode(GameType.SURVIVAL);
        Vec3 pos = helper.absoluteVec(new Vec3(0.5, 1, 0.5));
        player.teleportTo(pos.x, pos.y, pos.z);
        List<Holder<MobEffect>> pool = List.of(MobEffects.MOVEMENT_SPEED, MobEffects.DAMAGE_BOOST, MobEffects.REGENERATION,
                MobEffects.FIRE_RESISTANCE);
        for (int i = 0; i < effects; i++) player.addEffect(new MobEffectInstance(pool.get(i), 600));
        return player;
    }

    private static void strike(GameTestHelper helper, ServerPlayer player) {
        LightningBolt bolt = EntityType.LIGHTNING_BOLT.create(helper.getLevel());
        bolt.moveTo(player.getX(), player.getY(), player.getZ());
        helper.getLevel().addFreshEntity(bolt);
    }

    @GameTest(template = "empty", timeoutTicks = 60)
    public static void lightningWithThreeEffectsGrantsYellow(GameTestHelper helper) {
        ServerPlayer player = playerWithEffects(helper, 3);
        helper.assertFalse(SpeedStates.get(player).speedster(), "Mock player should start without powers");
        strike(helper, player);
        helper.runAfterDelay(10, () -> {
            SpeedData data = SpeedStates.get(player);
            helper.assertTrue(data.speedster(), "3 effects + lightning should grant the Speed Force");
            helper.assertTrue(data.color() == LightningColor.YELLOW, "Lightning origin should be yellow, was " + data.color());
            player.discard();
            helper.succeed();
        });
    }

    @GameTest(template = "empty", timeoutTicks = 60)
    public static void lightningWithTwoEffectsDoesNothing(GameTestHelper helper) {
        ServerPlayer player = playerWithEffects(helper, 2);
        strike(helper, player);
        helper.runAfterDelay(10, () -> {
            helper.assertFalse(SpeedStates.get(player).speedster(), "Only 2 effects must not grant the Speed Force");
            player.discard();
            helper.succeed();
        });
    }

    // ------------------------------------------------------------------ Velocity 9

    private static float inject(GameTestHelper helper, ServerPlayer player) {
        ItemStack vial = new ItemStack(ModItems.VELOCITY_9.get());
        player.setItemInHand(InteractionHand.MAIN_HAND, vial);
        float before = player.getHealth();
        // Drunk like a potion: the effect lands when drinking finishes, leaving an empty bottle.
        ItemStack left = vial.finishUsingItem(helper.getLevel(), player);
        helper.assertTrue(left.is(Items.GLASS_BOTTLE), "Drinking Velocity 9 should leave a glass bottle, got " + left);
        return before - player.getHealth();
    }

    /** Freshly joined players are immune to damage for 60 ticks (spawn protection); inject after that. */
    private static final int AFTER_SPAWN_PROTECTION = 70;

    @GameTest(template = "empty", timeoutTicks = 120)
    public static void velocity9TurnsSpeedsterBlueAndCostsQuarterHealth(GameTestHelper helper) {
        ServerPlayer player = playerWithEffects(helper, 0);
        SpeedPowerHandler.grantPowers(player, LightningColor.WHITE);
        helper.runAfterDelay(AFTER_SPAWN_PROTECTION, () -> {
            float damage = inject(helper, player);
            helper.assertTrue(Math.abs(damage - player.getMaxHealth() / 4f) < 0.01f,
                    "Expected " + player.getMaxHealth() / 4f + " damage, took " + damage);
            helper.assertTrue(SpeedStates.get(player).color() == LightningColor.BLUE,
                    "Velocity 9 should turn lightning blue, was " + SpeedStates.get(player).color());
            player.discard();
            helper.succeed();
        });
    }

    @GameTest(template = "empty", timeoutTicks = 120)
    public static void velocity9WithoutSpeedForceOnlyHurts(GameTestHelper helper) {
        ServerPlayer player = playerWithEffects(helper, 0);
        helper.runAfterDelay(AFTER_SPAWN_PROTECTION, () -> {
            float damage = inject(helper, player);
            helper.assertTrue(Math.abs(damage - player.getMaxHealth() / 4f) < 0.01f,
                    "Expected " + player.getMaxHealth() / 4f + " damage, took " + damage);
            helper.assertFalse(SpeedStates.get(player).speedster(), "Velocity 9 alone must not grant the Speed Force");
            player.discard();
            helper.succeed();
        });
    }

    // ------------------------------------------------------------------ abilities

    @GameTest(template = "empty")
    public static void vibrationAbilityTogglesForSpeedstersOnly(GameTestHelper helper) {
        ServerPlayer outsider = playerWithEffects(helper, 0);
        SpeedPowerHandler.toggleAbility(outsider, SpeedAbility.VIBRATION);
        helper.assertFalse(SpeedStates.get(outsider).has(SpeedAbility.VIBRATION), "Non-speedsters must not get abilities");

        ServerPlayer player = playerWithEffects(helper, 0);
        SpeedPowerHandler.grantPowers(player, LightningColor.WHITE);
        helper.assertFalse(SpeedStates.get(player).has(SpeedAbility.VIBRATION), "Vibration should start off");
        SpeedPowerHandler.toggleAbility(player, SpeedAbility.VIBRATION);
        helper.assertTrue(SpeedStates.get(player).has(SpeedAbility.VIBRATION), "First toggle should enable vibration");
        SpeedPowerHandler.toggleAbility(player, SpeedAbility.VIBRATION);
        helper.assertFalse(SpeedStates.get(player).has(SpeedAbility.VIBRATION), "Second toggle should disable it");
        outsider.discard();
        player.discard();
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 40)
    public static void vibratingSpeedstersPhaseThroughWallsButNotFloors(GameTestHelper helper) {
        // A 1-thick stone wall across +X at x=3, and a floor under the whole lane.
        for (int x = 0; x <= 6; x++) helper.setBlock(new BlockPos(x, 0, 1), Blocks.STONE.defaultBlockState());
        for (int y = 1; y <= 3; y++) {
            for (int z = 0; z <= 2; z++) helper.setBlock(new BlockPos(3, y, z), Blocks.STONE.defaultBlockState());
        }
        Vec3 start = helper.absoluteVec(new Vec3(1.5, 1.0, 1.5));

        ServerPlayer blocked = playerWithEffects(helper, 0);
        SpeedPowerHandler.grantPowers(blocked, LightningColor.WHITE);      // powered, but Vibration off
        blocked.setPos(start.x, start.y, start.z);
        blocked.move(MoverType.SELF, new Vec3(4, 0, 0));
        helper.assertTrue(blocked.getX() < start.x + 1.5,
                "Without Vibration the wall must stop the player; moved to x+" + (blocked.getX() - start.x));

        ServerPlayer phaser = playerWithEffects(helper, 0);
        SpeedPowerHandler.grantPowers(phaser, LightningColor.WHITE);
        SpeedPowerHandler.toggleAbility(phaser, SpeedAbility.VIBRATION);
        phaser.setPos(start.x, start.y, start.z);
        phaser.move(MoverType.SELF, new Vec3(4, 0, 0));
        helper.assertTrue(Math.abs(phaser.getX() - (start.x + 4)) < 1.0E-6,
                "Vibrating speedster should phase through the wall; moved to x+" + (phaser.getX() - start.x));
        phaser.move(MoverType.SELF, new Vec3(0, -2, 0));
        helper.assertTrue(Math.abs(phaser.getY() - start.y) < 1.0E-6,
                "Phasing must not go through floors; y changed by " + (phaser.getY() - start.y));
        blocked.discard();
        phaser.discard();
        helper.succeed();
    }

    /** Runs a command as {@code player} with operator permission; returns false if it was refused. */
    private static boolean runAs(ServerPlayer player, String command) {
        try {
            player.server.getCommands().getDispatcher().execute(command, player.createCommandSourceStack().withPermission(2));
            return true;
        } catch (com.mojang.brigadier.exceptions.CommandSyntaxException e) {
            return false;
        }
    }

    @GameTest(template = "empty")
    public static void giveCommandOnlyTargetsOnePlayerOrSelf(GameTestHelper helper) {
        ServerPlayer player = playerWithEffects(helper, 0);
        for (String selector : List.of("@a", "@e", "@p", "@r", "@a[limit=1]", "@e[type=player,limit=1]", "@s[distance=..5]")) {
            helper.assertFalse(runAs(player, "speedforce give " + selector), "give must refuse " + selector);
            helper.assertFalse(SpeedStates.get(player).speedster(), selector + " must not grant powers");
        }
        helper.assertTrue(runAs(player, "speedforce give @s purple_red"), "give @s should work");
        SpeedData data = SpeedStates.get(player);
        helper.assertTrue(data.speedster() && data.active(), "give should grant and power up");
        helper.assertTrue(data.color() == LightningColor.PURPLE_RED, "give should use the requested colour");
        helper.assertFalse(runAs(player, "speedforce give @s"), "give should refuse an existing speedster");
        player.discard();
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void abilitiesSurviveSaveAndLoad(GameTestHelper helper) {
        SpeedData data = new SpeedData(true, true, 12, LightningColor.BLUE, 0).withAbility(SpeedAbility.VIBRATION, true);
        var json = SpeedData.CODEC.encodeStart(com.mojang.serialization.JsonOps.INSTANCE, data).getOrThrow();
        SpeedData loaded = SpeedData.CODEC.parse(com.mojang.serialization.JsonOps.INSTANCE, json).getOrThrow();
        helper.assertTrue(loaded.equals(data), "Round trip changed the data: " + json + " -> " + loaded);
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
