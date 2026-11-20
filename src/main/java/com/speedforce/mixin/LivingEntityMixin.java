package com.speedforce.mixin;

import com.speedforce.power.SpeedsterAbilities;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.material.FluidState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Companion to {@link LiquidBlockMixin}: while water running, the speedster is also exempt from water movement
 * physics (drag / buoyancy) if their feet clip the surface, which vanilla gates on {@link LivingEntity#canStandOnFluid}.
 */
@Mixin(LivingEntity.class)
public abstract class LivingEntityMixin {
    @Inject(method = "canStandOnFluid", at = @At("HEAD"), cancellable = true)
    private void speedforce$runOnWater(FluidState fluid, CallbackInfoReturnable<Boolean> cir) {
        if ((Object) this instanceof Player player && fluid.is(FluidTags.WATER) && SpeedsterAbilities.canRunOnWater(player)) {
            cir.setReturnValue(true);
        }
    }
}
