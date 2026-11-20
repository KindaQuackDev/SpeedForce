package com.speedforce.item;

import com.speedforce.power.SpeedPowerHandler;
import com.speedforce.registry.ModSounds;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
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
 * Placeholder power source. Keep it anywhere in your inventory to stay connected to the Speed Force; use it
 * (right-click) as an alternative to the toggle keybind.
 */
public class PhilosophersStoneItem extends Item {
    public PhilosophersStoneItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player instanceof ServerPlayer serverPlayer) {
            level.playSound(null, player.getX(), player.getY(), player.getZ(), ModSounds.STONE_HUM.get(),
                    SoundSource.PLAYERS, 0.6f, 1.0f);
            SpeedPowerHandler.toggle(serverPlayer);
        }
        player.getCooldowns().addCooldown(this, 10);
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return true;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("item.speedforce.philosophers_stone.desc").withStyle(ChatFormatting.GOLD, ChatFormatting.ITALIC));
        tooltip.add(Component.translatable("item.speedforce.philosophers_stone.toggle",
                Component.keybind("key.speedforce.toggle").withStyle(ChatFormatting.YELLOW)).withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("item.speedforce.philosophers_stone.levels",
                Component.keybind("key.speedforce.speed_up").withStyle(ChatFormatting.YELLOW),
                Component.keybind("key.speedforce.speed_down").withStyle(ChatFormatting.YELLOW)).withStyle(ChatFormatting.GRAY));
    }
}
