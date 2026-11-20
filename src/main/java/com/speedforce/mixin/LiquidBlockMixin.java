package com.speedforce.mixin;

import com.speedforce.power.SpeedsterAbilities;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.EntityCollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Water running. Vanilla's "stand on fluid" shape (made for striders on lava) is only half a block tall, which leaves
 * a player's feet below the waterline: they count as in water, vanilla cancels their sprint, and they sink. Speedsters
 * instead get a 15/16-high surface just above the water's 8/9 fluid height, so they stay dry, keep sprinting and
 * keep their ground speed. Only the top water block of a column is solid, and only from above.
 */
@Mixin(LiquidBlock.class)
public abstract class LiquidBlockMixin {
    @Unique
    private static final VoxelShape SPEEDFORCE$WATER_SURFACE = Block.box(0.0, 0.0, 0.0, 16.0, 15.0, 16.0);

    @Inject(method = "getCollisionShape", at = @At("HEAD"), cancellable = true)
    private void speedforce$runOnWater(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context,
                                       CallbackInfoReturnable<VoxelShape> cir) {
        if (!(context instanceof EntityCollisionContext entityContext)) return;
        if (!(entityContext.getEntity() instanceof Player player)) return;
        if (!state.getFluidState().is(FluidTags.WATER)) return;
        if (level.getFluidState(pos.above()).is(FluidTags.WATER)) return;
        if (!context.isAbove(SPEEDFORCE$WATER_SURFACE, pos, true)) return;
        if (SpeedsterAbilities.canRunOnWater(player)) {
            cir.setReturnValue(SPEEDFORCE$WATER_SURFACE);
        }
    }
}
