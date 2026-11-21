package com.speedforce.mixin;

import com.speedforce.config.SpeedForceConfig;
import com.speedforce.power.SpeedData;
import com.speedforce.power.SpeedLevels;
import com.speedforce.power.SpeedStates;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import com.speedforce.power.SpeedsterAbilities;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

/**
 * On dedicated servers vanilla rubber-bands anyone moving more than ~10 blocks per movement packet
 * ("moved too quickly!"). Speedsters can legitimately cover ~50 blocks per tick at Mach 3, so the limit (a squared
 * distance) is raised to match the player's selected speed level. Optional ({@code require = 0}): if the constant ever
 * moves, we simply lose the tweak.
 */
@Mixin(ServerGamePacketListenerImpl.class)
public abstract class ServerGamePacketListenerImplMixin {
    @Shadow
    public ServerPlayer player;

    /** Don't snap a phasing speedster back for moving into blocks. */
    @Inject(method = "isPlayerCollidingWithAnythingNew", at = @At("HEAD"), cancellable = true)
    private void speedforce$allowPhasing(LevelReader level, AABB box, double x, double y, double z,
                                         CallbackInfoReturnable<Boolean> cir) {
        if (SpeedsterAbilities.canPhase(player)) cir.setReturnValue(false);
    }

    @ModifyConstant(method = "handleMovePlayer", constant = @Constant(floatValue = 100.0F), require = 0)
    private float speedforce$relaxSpeedCheck(float original) {
        if (!SpeedForceConfig.getOr(SpeedForceConfig.RELAX_MOVEMENT_CHECK, true)) return original;
        SpeedData data = SpeedStates.get(player);
        if (!data.active()) return original;
        double perTick = SpeedLevels.speedMps(data.level()) / 20.0 * 1.8 + 4.0;
        return (float) Math.max(original, perTick * perTick);
    }
}
