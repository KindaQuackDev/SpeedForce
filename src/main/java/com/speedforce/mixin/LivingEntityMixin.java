package com.speedforce.mixin;

import com.speedforce.config.SpeedForceConfig;
import com.speedforce.power.SpeedData;
import com.speedforce.power.SpeedStates;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.material.FluidState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Lets fast-enough speedsters sprint across water. Vanilla already supports "standing on fluid" (striders on
 * lava) through {@link LivingEntity#canStandOnFluid}, which feeds the fluid collision shape, so this works on both
 * the client (which simulates the local player's movement) and the server.
 */
@Mixin(LivingEntity.class)
public abstract class LivingEntityMixin {
    @Inject(method = "canStandOnFluid", at = @At("HEAD"), cancellable = true)
    private void speedforce$runOnWater(FluidState fluid, CallbackInfoReturnable<Boolean> cir) {
        if (!((Object) this instanceof Player player)) return;
        if (!fluid.is(FluidTags.WATER) || !player.isSprinting() || player.isShiftKeyDown()) return;
        int minLevel = SpeedForceConfig.getOr(SpeedForceConfig.WATER_RUNNING_MIN_LEVEL, 3);
        if (minLevel <= 0) return;
        SpeedData data = SpeedStates.get(player);
        if (data.active() && data.level() >= minLevel) {
            cir.setReturnValue(true);
        }
    }
}
