package com.speedforce.item;

import com.speedforce.power.LightningColor;
import com.speedforce.power.SpeedPowerHandler;
import com.speedforce.power.SpeedStates;
import com.speedforce.power.Velocity9Handler;
import com.speedforce.registry.ModSounds;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import java.util.List;

/**
 * Placeholder power source. Using it permanently bonds the player to the Speed Force and is consumed in the process.
 * After that the powers are theirs for good (kept through death), controlled with the keybinds.
 */
public class PhilosophersStoneItem extends Item {
    public PhilosophersStoneItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        // Powers borrowed from Velocity 9 don't count: the stone makes them permanent (server-side check).
        if (SpeedStates.get(player).speedster() && !Velocity9Handler.isTemporary(player)) {
            if (!level.isClientSide()) {
                player.displayClientMessage(Component.translatable("message.speedforce.already_connected")
                        .withStyle(ChatFormatting.GOLD), true);
            }
            return InteractionResultHolder.fail(stack);
        }
        // The stone's power is Savitar's: white lightning with a faint blue tint.
        if (player instanceof ServerPlayer serverPlayer && SpeedPowerHandler.grantPowers(serverPlayer, LightningColor.WHITE)) {
            ServerLevel serverLevel = serverPlayer.serverLevel();
            serverLevel.playSound(null, player.getX(), player.getY(), player.getZ(), ModSounds.STONE_HUM.get(),
                    SoundSource.PLAYERS, 1.0f, 1.0f);
            serverLevel.sendParticles(ParticleTypes.ELECTRIC_SPARK, player.getX(), player.getY(1.0), player.getZ(),
                    60, 0.5, 0.6, 0.5, 0.4);
            serverLevel.sendParticles(ParticleTypes.FLASH, player.getX(), player.getY(0.5), player.getZ(), 1, 0, 0, 0, 0);
            serverPlayer.displayClientMessage(Component.translatable("message.speedforce.granted",
                    Component.keybind("key.speedforce.toggle").withStyle(ChatFormatting.YELLOW),
                    Component.keybind("key.speedforce.speed_up").withStyle(ChatFormatting.YELLOW),
                    Component.keybind("key.speedforce.speed_down").withStyle(ChatFormatting.YELLOW))
                    .withStyle(ChatFormatting.GOLD), false);
            // Consumed on use, creative mode included: the stone's power now lives in the player.
            stack.shrink(1);
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("item.speedforce.philosophers_stone.desc").withStyle(ChatFormatting.GOLD, ChatFormatting.ITALIC));
        tooltip.add(Component.translatable("item.speedforce.philosophers_stone.use").withStyle(ChatFormatting.GRAY));
    }
}
