package com.speedforce.gametest;

import com.speedforce.SpeedForce;
import com.speedforce.power.LightningColor;
import com.speedforce.power.SpeedMotion;
import com.speedforce.power.SpeedPowerHandler;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Running on water and lava, including landing on them from a jump or a fall. */
@GameTestHolder(SpeedForce.MODID)
@PrefixGameTestTemplate(false)
public final class FluidRunningGameTests {
    /** Surface a fluid runner stands on: 15/16 up the top fluid block (y=1 here). */
    private static final double SURFACE = 1 + 15.0 / 16.0;

    /** A stone-floored pool of {@code fluid} at y=1, x 3..8, z 0..2. */
    private static void pool(GameTestHelper helper, Block fluid) {
        for (int x = 3; x <= 8; x++) {
            for (int z = 0; z <= 2; z++) {
                helper.setBlock(new BlockPos(x, 0, z), Blocks.STONE.defaultBlockState());
                helper.setBlock(new BlockPos(x, 1, z), fluid.defaultBlockState());
            }
        }
    }

    private static ServerPlayer speedster(GameTestHelper helper) {
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.setGameMode(GameType.SURVIVAL);
        SpeedPowerHandler.grantPowers(player, LightningColor.WHITE);
        SpeedPowerHandler.setLevel(player, 20);
        return player;
    }

    /** Drops the player from just above the pool by 1.5 blocks and returns where their feet end up (relative y). */
    private static double drop(GameTestHelper helper, ServerPlayer player) {
        Vec3 start = helper.absoluteVec(new Vec3(5.5, 2.5, 1.5));
        player.setPos(start.x, start.y, start.z);
        player.move(MoverType.SELF, new Vec3(0, -1.5, 0));
        return player.getY() - helper.absoluteVec(Vec3.ZERO).y;
    }

    /** Airborne runner: left the ground at ~100 m/s but air drag has slowed them to ~30 m/s. */
    private static void airborneAfterFastTakeOff(ServerPlayer player) {
        SpeedMotion motion = SpeedMotion.of(player);
        motion.speed = 1.5;
        motion.groundSpeed = 5.0;
        motion.landingGrace = SpeedMotion.LANDING_GRACE_TICKS;
    }

    @GameTest(template = "lane", timeoutTicks = 40)
    public static void fallingRunnerLandsOnWater(GameTestHelper helper) {
        pool(helper, Blocks.WATER);
        ServerPlayer runner = speedster(helper);
        airborneAfterFastTakeOff(runner);
        double y = drop(helper, runner);
        helper.assertTrue(Math.abs(y - SURFACE) < 1.0E-6, "A fast runner falling onto water should land on it, feet at " + y);

        ServerPlayer slow = speedster(helper);
        SpeedMotion.of(slow).speed = 1.5;                                  // genuinely slow (~30 m/s), no take-off speed
        double slowY = drop(helper, slow);
        helper.assertTrue(slowY < SURFACE - 0.1, "A slow speedster should still sink, feet at " + slowY);
        runner.discard();
        slow.discard();
        helper.succeed();
    }

    @GameTest(template = "lane", timeoutTicks = 40)
    public static void lavaRunningNeedsFireResistance(GameTestHelper helper) {
        pool(helper, Blocks.LAVA);
        ServerPlayer unprotected = speedster(helper);
        SpeedMotion.of(unprotected).speed = 5.0;                           // ~100 m/s
        double y = drop(helper, unprotected);
        helper.assertTrue(y < SURFACE - 0.1, "Without Fire Resistance a speedster must sink into lava, feet at " + y);

        ServerPlayer resistant = speedster(helper);
        resistant.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, 600));
        SpeedMotion.of(resistant).speed = 5.0;
        double resistantY = drop(helper, resistant);
        helper.assertTrue(Math.abs(resistantY - SURFACE) < 1.0E-6,
                "With Fire Resistance a fast speedster should run on lava, feet at " + resistantY);

        ServerPlayer slow = speedster(helper);
        slow.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, 600));
        SpeedMotion.of(slow).speed = 1.5;                                  // ~30 m/s: too slow even with the effect
        double slowY = drop(helper, slow);
        helper.assertTrue(slowY < SURFACE - 0.1, "Lava running still needs the running speed, feet at " + slowY);

        ServerPlayer fallingResistant = speedster(helper);
        fallingResistant.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, 600));
        airborneAfterFastTakeOff(fallingResistant);
        double fallingY = drop(helper, fallingResistant);
        helper.assertTrue(Math.abs(fallingY - SURFACE) < 1.0E-6, "Falling onto lava works like water, feet at " + fallingY);
        unprotected.discard();
        resistant.discard();
        slow.discard();
        fallingResistant.discard();
        helper.succeed();
    }

    /** The speed tracking behind the landing fix: take-off speed is held in the air and briefly after landing. */
    @GameTest(template = "lane")
    public static void takeOffSpeedCarriesThroughAJump(GameTestHelper helper) {
        ServerPlayer player = speedster(helper);
        Vec3 pos = helper.absoluteVec(new Vec3(1.5, 1, 1.5));
        SpeedMotion motion = SpeedMotion.of(player);
        double minSpeed = 80.0;

        player.setOnGround(true);
        for (int i = 0; i < 8; i++) {                                       // running at 5 blocks/tick = 100 m/s
            pos = pos.add(5, 0, 0);
            player.setPos(pos);
            SpeedMotion.update(player);
        }
        helper.assertTrue(motion.runningMetersPerSecond() >= minSpeed, "Running speed " + motion.runningMetersPerSecond());

        player.setOnGround(false);
        for (int i = 0; i < 12; i++) {                                      // airborne, slowed to 1.5 blocks/tick
            pos = pos.add(1.5, 0, 0);
            player.setPos(pos);
            SpeedMotion.update(player);
        }
        helper.assertTrue(motion.metersPerSecond() < minSpeed, "Air drag should have slowed them: " + motion.metersPerSecond());
        helper.assertTrue(motion.runningMetersPerSecond() >= minSpeed,
                "Take-off speed should still count in the air: " + motion.runningMetersPerSecond());

        player.setOnGround(true);
        pos = pos.add(1.5, 0, 0);
        player.setPos(pos);
        SpeedMotion.update(player);
        helper.assertTrue(motion.runningMetersPerSecond() >= minSpeed,
                "Take-off speed should still count just after landing: " + motion.runningMetersPerSecond());
        for (int i = 0; i < SpeedMotion.LANDING_GRACE_TICKS; i++) {         // landed and stayed slow
            pos = pos.add(1.5, 0, 0);
            player.setPos(pos);
            SpeedMotion.update(player);
        }
        helper.assertTrue(motion.runningMetersPerSecond() < minSpeed,
                "Once the grace runs out, a slow speedster is slow again: " + motion.runningMetersPerSecond());
        player.discard();
        helper.succeed();
    }
}
