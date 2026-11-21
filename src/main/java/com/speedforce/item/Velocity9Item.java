package com.speedforce.item;

import com.speedforce.power.Velocity9Handler;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUtils;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.gameevent.GameEvent;
import org.joml.Vector3f;

import java.util.List;

/**
 * Velocity 9: a vial of vivid red serum, brewed from a Potion of Swiftness II and an echo shard, and drunk like a potion
 * (hold to drink, drinking sound and animation, leaves an empty glass bottle). A speedster's lightning turns blue;
 * anyone else borrows the Speed Force for five minutes per vial. Every dose hurts more than the last; see
 * {@link Velocity9Handler}.
 */
public class Velocity9Item extends Item {
    private static final int DRINK_TICKS = 32;
    private static final DustParticleOptions SERUM = new DustParticleOptions(new Vector3f(0.9f, 0.05f, 0.12f), 1.0f);

    public Velocity9Item(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        return ItemUtils.startUsingInstantly(level, player, hand);
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        return UseAnim.DRINK;
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity entity) {
        return DRINK_TICKS;
    }

    @Override
    public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity entity) {
        if (entity instanceof ServerPlayer player) {
            player.serverLevel().sendParticles(SERUM, player.getX(), player.getY(0.6), player.getZ(), 25, 0.35, 0.5, 0.35, 0.0);
            Velocity9Handler.drink(player);
        }
        entity.gameEvent(GameEvent.DRINK);

        // Like a potion: the vial is used up and leaves an empty glass bottle (not in creative).
        if (entity instanceof Player player && player.hasInfiniteMaterials()) {
            return stack;
        }
        stack.shrink(1);
        if (stack.isEmpty()) {
            return new ItemStack(Items.GLASS_BOTTLE);
        }
        if (entity instanceof Player player && !player.getInventory().add(new ItemStack(Items.GLASS_BOTTLE))) {
            player.drop(new ItemStack(Items.GLASS_BOTTLE), false);
        }
        return stack;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("item.speedforce.velocity_9.desc").withStyle(ChatFormatting.RED, ChatFormatting.ITALIC));
        tooltip.add(Component.translatable("item.speedforce.velocity_9.use").withStyle(ChatFormatting.GRAY));
    }
}
