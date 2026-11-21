package com.speedforce.mixin;

import com.speedforce.power.SpeedsterAbilities;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;

/**
 * Horizontal-only phasing for vibrating speedsters. Movement collision is resolved on the vertical axis only, so
 * floors and ceilings still stop them while walls (X/Z) do not. Runs on both sides: the client moves the local player
 * with it and the server re-simulates the move with it.
 */
@Mixin(Entity.class)
public abstract class EntityPhasingMixin {
    @Inject(method = "collide", at = @At("HEAD"), cancellable = true)
    private void speedforce$phaseThroughWalls(Vec3 movement, CallbackInfoReturnable<Vec3> cir) {
        Entity self = (Entity) (Object) this;
        if (!(self instanceof Player player) || !SpeedsterAbilities.canPhase(player)) return;
        // Vertical collision only. Blocks the body already overlaps never block movement in vanilla's sweep, so a
        // speedster inside a wall still lands on the floor below and bumps the ceiling above.
        Vec3 vertical = movement.y == 0 ? Vec3.ZERO
                : Entity.collideBoundingBox(self, new Vec3(0, movement.y, 0), self.getBoundingBox(), self.level(), List.of());
        cir.setReturnValue(new Vec3(movement.x, vertical.y, movement.z));
    }

    /** No suffocation while phasing through a wall. */
    @Inject(method = "isInWall", at = @At("HEAD"), cancellable = true)
    private void speedforce$noSuffocation(CallbackInfoReturnable<Boolean> cir) {
        if ((Object) this instanceof Player player && SpeedsterAbilities.canPhase(player)) {
            cir.setReturnValue(false);
        }
    }
}
