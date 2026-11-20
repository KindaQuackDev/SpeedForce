package com.speedforce.item;

import com.speedforce.power.LightningColor;
import com.speedforce.power.SpeedPowerHandler;
import com.speedforce.power.SpeedStates;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import org.joml.Vector3f;

import java.util.List;

/**
 * Velocity 9: a syringe of blue serum. Injecting it costs a quarter of your max health; if you are already connected
 * to the Speed Force, it turns your lightning blue. Consumed on use.
 */
public class Velocity9Item extends Item {
    private static final DustParticleOptions SERUM = new DustParticleOptions(new Vector3f(0.15f, 0.35f, 1.0f), 1.0f);

    public Velocity9Item(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player instanceof ServerPlayer serverPlayer) {
            serverPlayer.serverLevel().playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.BEE_STING,
                    SoundSource.PLAYERS, 1.0f, 0.8f);
            serverPlayer.serverLevel().sendParticles(SERUM, player.getX(), player.getY(0.6), player.getZ(),
                    25, 0.35, 0.5, 0.35, 0.0);
            // The serum is hard on the body: a quarter of max health, every dose.
            player.hurt(player.damageSources().magic(), player.getMaxHealth() / 4f);

            if (SpeedStates.get(player).speedster()) {
                SpeedPowerHandler.setColor(serverPlayer, LightningColor.BLUE);
                serverPlayer.displayClientMessage(Component.translatable("message.speedforce.velocity9.blue")
                        .withStyle(ChatFormatting.BLUE), true);
            } else {
                serverPlayer.displayClientMessage(Component.translatable("message.speedforce.velocity9.nothing")
                        .withStyle(ChatFormatting.GRAY), true);
            }
            stack.shrink(1);
        }
        player.getCooldowns().addCooldown(this, 20);
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("item.speedforce.velocity_9.desc").withStyle(ChatFormatting.BLUE, ChatFormatting.ITALIC));
        tooltip.add(Component.translatable("item.speedforce.velocity_9.use").withStyle(ChatFormatting.GRAY));
    }
}
