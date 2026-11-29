package com.speedforce.gametest;

import com.speedforce.SpeedForce;
import com.speedforce.power.LightningColor;
import com.speedforce.power.SpeedData;
import com.speedforce.power.SpeedPowerHandler;
import com.speedforce.power.SpeedStates;
import com.speedforce.power.Velocity9Data;
import com.speedforce.power.Velocity9Handler;
import com.speedforce.registry.ModAttachments;
import com.speedforce.registry.ModItems;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionBrewing;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Velocity 9: brewing, temporary Speed Force, escalating damage. Mock players are not ticked through
 * {@code PlayerTickEvent}, so timer tests drive {@link Velocity9Handler#tick} directly.
 */
@GameTestHolder(SpeedForce.MODID)
@PrefixGameTestTemplate(false)
public final class Velocity9GameTests {
    /** Freshly joined players are immune to damage for 60 ticks (spawn protection); drink after that. */
    private static final int AFTER_SPAWN_PROTECTION = 70;

    private static ServerPlayer player(GameTestHelper helper) {
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.setGameMode(GameType.SURVIVAL);
        Vec3 pos = helper.absoluteVec(new Vec3(0.5, 1, 0.5));
        player.teleportTo(pos.x, pos.y, pos.z);
        return player;
    }

    /** Drinks one vial; returns the health it cost. */
    private static float drink(GameTestHelper helper, ServerPlayer player) {
        player.invulnerableTime = 0; // no hurt cooldown carried over from an earlier dose
        ItemStack vial = new ItemStack(ModItems.VELOCITY_9.get());
        player.setItemInHand(InteractionHand.MAIN_HAND, vial);
        float before = player.getHealth();
        ItemStack left = vial.finishUsingItem(helper.getLevel(), player);
        helper.assertTrue(left.is(Items.GLASS_BOTTLE), "Drinking Velocity 9 should leave a glass bottle, got " + left);
        return before - player.getHealth();
    }

    private static Velocity9Data v9(ServerPlayer player) {
        return player.getData(ModAttachments.VELOCITY_9);
    }

    // ------------------------------------------------------------------ brewing

    @GameTest(template = "empty")
    public static void velocity9BrewsFromStrongSwiftnessAndEchoShard(GameTestHelper helper) {
        PotionBrewing brewing = helper.getLevel().potionBrewing();
        ItemStack echo = new ItemStack(Items.ECHO_SHARD);
        ItemStack strong = PotionContents.createItemStack(Items.POTION, Potions.STRONG_SWIFTNESS);
        helper.assertTrue(brewing.isIngredient(echo), "Echo shard should be a brewing ingredient");
        helper.assertTrue(brewing.hasMix(strong, echo), "Swiftness II + echo shard should brew");
        ItemStack out = brewing.mix(echo, strong); // (ingredient, input)
        helper.assertTrue(out.is(ModItems.VELOCITY_9.get()), "Swiftness II + echo shard should give Velocity 9, got " + out);

        for (var potion : java.util.List.of(Potions.SWIFTNESS, Potions.LONG_SWIFTNESS, Potions.AWKWARD)) {
            ItemStack other = PotionContents.createItemStack(Items.POTION, potion);
            helper.assertFalse(brewing.hasMix(other, echo), potion.getRegisteredName() + " + echo shard must not brew");
            helper.assertFalse(brewing.mix(echo, other).is(ModItems.VELOCITY_9.get()),
                    potion.getRegisteredName() + " + echo shard must not give Velocity 9");
        }
        ItemStack strongSplash = PotionContents.createItemStack(Items.SPLASH_POTION, Potions.STRONG_SWIFTNESS);
        helper.assertFalse(brewing.mix(echo, strongSplash).is(ModItems.VELOCITY_9.get()),
                "A splash potion of Swiftness II must not give Velocity 9");
        helper.succeed();
    }

    // ------------------------------------------------------------------ temporary powers

    @GameTest(template = "empty", timeoutTicks = 120)
    public static void velocity9GivesNonSpeedsterTemporaryBluePowers(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        helper.runAfterDelay(AFTER_SPAWN_PROTECTION, () -> {
            float damage = drink(helper, player);
            helper.assertTrue(Math.abs(damage - player.getMaxHealth() / 4f) < 0.01f,
                    "First dose should cost " + player.getMaxHealth() / 4f + ", took " + damage);
            SpeedData data = SpeedStates.get(player);
            helper.assertTrue(data.speedster() && data.active(), "Velocity 9 should grant powered-up temporary powers");
            helper.assertTrue(data.color() == LightningColor.BLUE, "Temporary powers should be blue, were " + data.color());
            helper.assertTrue(v9(player).tempTicks() == Velocity9Handler.TEMP_TICKS_PER_DOSE,
                    "Timer should be 5 minutes (6000 ticks), was " + v9(player).tempTicks());
            helper.assertTrue(v9(player).doses() == 1, "Dose count should be 1, was " + v9(player).doses());

            int before = v9(player).tempTicks();
            drink(helper, player);
            helper.assertTrue(v9(player).tempTicks() == before + Velocity9Handler.TEMP_TICKS_PER_DOSE,
                    "A second vial should add 5 minutes: " + before + " -> " + v9(player).tempTicks());
            player.discard();
            helper.succeed();
        });
    }

    @GameTest(template = "empty")
    public static void velocity9TemporaryPowersExpire(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        drink(helper, player); // spawn protection blocks the damage; the powers still come
        helper.assertTrue(Velocity9Handler.isTemporary(player), "Should be a temporary speedster");
        player.setData(ModAttachments.VELOCITY_9, v9(player).withTempTicks(2));
        Velocity9Handler.tick(player);
        helper.assertTrue(SpeedStates.get(player).speedster(), "Powers should last until the timer reaches 0");
        Velocity9Handler.tick(player);
        helper.assertFalse(SpeedStates.get(player).speedster(), "Powers should be gone when the timer runs out");
        helper.assertFalse(Velocity9Handler.isTemporary(player), "Timer should be cleared");
        helper.assertTrue(v9(player).doses() == 1, "Expiry must not forget the dose count");
        player.discard();
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void velocity9GrantPowersMakesTemporaryPermanent(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        drink(helper, player);
        helper.assertTrue(SpeedPowerHandler.grantPowers(player, LightningColor.WHITE),
                "grantPowers (stone/lightning) should succeed on a temporary speedster");
        helper.assertFalse(Velocity9Handler.isTemporary(player), "Powers should now be permanent");
        SpeedData data = SpeedStates.get(player);
        helper.assertTrue(data.speedster() && data.color() == LightningColor.WHITE,
                "Should keep powers with the new origin's colour, was " + data.color());
        helper.assertFalse(SpeedPowerHandler.grantPowers(player, LightningColor.YELLOW),
                "A permanent speedster still cannot be granted again");
        // Permanent now: the timer never takes them away.
        Velocity9Handler.tick(player);
        helper.assertTrue(SpeedStates.get(player).speedster(), "Permanent powers must not expire");
        player.discard();
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void velocity9PermanentSpeedsterOnlyTurnsBlue(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        SpeedPowerHandler.grantPowers(player, LightningColor.WHITE);
        drink(helper, player);
        helper.assertTrue(SpeedStates.get(player).color() == LightningColor.BLUE, "Lightning should turn blue");
        helper.assertFalse(Velocity9Handler.isTemporary(player), "A permanent speedster must not get a timer");
        helper.assertTrue(v9(player).doses() == 1, "Permanent speedsters' doses count too");
        player.discard();
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void velocity9RevokeClearsTimer(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        drink(helper, player);
        SpeedPowerHandler.revoke(player);
        helper.assertFalse(SpeedStates.get(player).speedster(), "revoke should remove the powers");
        helper.assertFalse(Velocity9Handler.isTemporary(player), "revoke should clear the timer");
        player.discard();
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void velocity9DeathEndsTemporaryPowersAndResetsDoses(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        drink(helper, player);
        drink(helper, player);
        helper.assertTrue(v9(player).doses() == 2, "Two doses should be counted");
        player.kill();
        helper.assertTrue(player.isDeadOrDying(), "Player should be dead");
        helper.assertFalse(SpeedStates.get(player).speedster(), "Dying should end temporary powers");
        helper.assertTrue(v9(player).equals(Velocity9Data.DEFAULT), "Dying should reset Velocity 9, was " + v9(player));

        // Permanent powers survive death; only the dose count resets.
        ServerPlayer permanent = player(helper);
        SpeedPowerHandler.grantPowers(permanent, LightningColor.WHITE);
        drink(helper, permanent);
        Velocity9Handler.resetAfterDeath(permanent);
        helper.assertTrue(SpeedStates.get(permanent).speedster(), "Permanent powers must survive death");
        helper.assertTrue(v9(permanent).doses() == 0, "Dose count should reset on death");
        player.discard();
        permanent.discard();
        helper.succeed();
    }

    // ------------------------------------------------------------------ damage

    @GameTest(template = "empty", timeoutTicks = 120)
    public static void velocity9EachDoseHurtsHalfAHeartMore(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        helper.runAfterDelay(AFTER_SPAWN_PROTECTION, () -> {
            float first = drink(helper, player);
            float second = drink(helper, player);
            helper.assertTrue(Math.abs(first - player.getMaxHealth() / 4f) < 0.01f,
                    "First dose should cost a quarter of max health, took " + first);
            helper.assertTrue(Math.abs(second - first - Velocity9Handler.DAMAGE_PER_PREVIOUS_DOSE) < 0.01f,
                    "Second dose should cost exactly 1.0 more: " + first + " then " + second);
            // 5 + 6 + 7 = 18 of 20 HP so far; the fourth dose (8) kills.
            drink(helper, player);
            helper.assertFalse(player.isDeadOrDying(), "Three doses should leave the player alive");
            drink(helper, player);
            helper.assertTrue(player.isDeadOrDying(), "The fourth dose should kill, health " + player.getHealth());
            // The fatal dose's death message reads "<player> overdosed".
            var source = player.getLastDamageSource();
            helper.assertTrue(source != null && source.is(com.speedforce.registry.ModDamageTypes.OVERDOSE),
                    "Fatal damage should be an overdose, got " + source);
            var message = source.getLocalizedDeathMessage(player).getContents();
            helper.assertTrue(message instanceof net.minecraft.network.chat.contents.TranslatableContents t
                            && t.getKey().equals("death.attack.speedforce.overdose"),
                    "Death message should be the overdose one, got " + message);
            player.discard();
            helper.succeed();
        });
    }
}
