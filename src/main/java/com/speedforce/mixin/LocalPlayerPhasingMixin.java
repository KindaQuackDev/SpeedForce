package com.speedforce.mixin;

import com.speedforce.power.SpeedsterAbilities;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Vanilla nudges the local player out of any block they overlap; a phasing speedster must be left inside the wall. */
@Mixin(LocalPlayer.class)
public abstract class LocalPlayerPhasingMixin {
    @Inject(method = "moveTowardsClosestSpace", at = @At("HEAD"), cancellable = true)
    private void speedforce$stayInWall(double x, double z, CallbackInfo ci) {
        if (SpeedsterAbilities.canPhase((LocalPlayer) (Object) this)) ci.cancel();
    }
}
