package com.speedforce.mixin;

import com.speedforce.power.PhaseCollision;
import com.speedforce.power.SpeedMotion;
import com.speedforce.power.SpeedsterAbilities;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Horizontal-only phasing (see {@link PhaseCollision}). Vanilla collision is used whenever nothing is in the way, so
 * steps, slabs and trapdoors behave normally; only a blocked move, or one that starts inside blocks, phases. Runs on
 * both sides with the same state: the client moves the local player and the server re-simulates the move.
 */
@Mixin(Entity.class)
public abstract class EntityPhasingMixin {
    @Unique
    private boolean speedforce$resolving;

    @Shadow
    private Vec3 collide(Vec3 movement) {
        throw new AssertionError();
    }

    @Inject(method = "collide", at = @At("HEAD"), cancellable = true)
    private void speedforce$phaseThroughWalls(Vec3 movement, CallbackInfoReturnable<Vec3> cir) {
        if (speedforce$resolving) return;
        Entity self = (Entity) (Object) this;
        if (!(self instanceof Player player) || !SpeedsterAbilities.canPhase(player)) return;

        SpeedMotion motion = SpeedMotion.of(player);
        AABB box = self.getBoundingBox();
        boolean inside = PhaseCollision.overlapsBlocks(self, box);
        if (!inside) motion.phaseLaneY = box.minY;

        // What vanilla would do (steps, slabs, trapdoors...); phase only if that is blocked or we're already inside.
        Vec3 result;
        speedforce$resolving = true;
        try {
            result = collide(movement);
        } finally {
            speedforce$resolving = false;
        }
        boolean blocked = Math.abs(result.x - movement.x) > 1.0E-7 || Math.abs(result.z - movement.z) > 1.0E-7;
        if (blocked || inside) result = PhaseCollision.resolve(self, movement, motion.phaseLaneY);

        AABB end = box.move(result);
        motion.phasingInside = PhaseCollision.overlapsBlocks(self, end);
        if (!motion.phasingInside) motion.phaseLaneY = end.minY;
        cir.setReturnValue(result);
    }

    /** No suffocation while phasing through a wall. */
    @Inject(method = "isInWall", at = @At("HEAD"), cancellable = true)
    private void speedforce$noSuffocation(CallbackInfoReturnable<Boolean> cir) {
        if ((Object) this instanceof Player player && SpeedsterAbilities.canPhase(player)) {
            cir.setReturnValue(false);
        }
    }
}
