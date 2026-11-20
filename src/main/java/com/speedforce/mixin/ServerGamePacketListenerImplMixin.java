package com.speedforce.mixin;

import com.speedforce.config.SpeedForceConfig;
import com.speedforce.power.SpeedStates;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

/**
 * On dedicated servers vanilla rubber-bands anyone moving more than ~10 blocks per movement packet
 * ("moved too quickly!"). Top speedster levels legitimately approach that, so the limit is raised for players with
 * super speed switched on. Optional ({@code require = 0}): if the constant ever moves, we simply lose the tweak.
 */
@Mixin(ServerGamePacketListenerImpl.class)
public abstract class ServerGamePacketListenerImplMixin {
    @Shadow
    public ServerPlayer player;

    @ModifyConstant(method = "handleMovePlayer", constant = @Constant(floatValue = 100.0F), require = 0)
    private float speedforce$relaxSpeedCheck(float original) {
        if (SpeedForceConfig.getOr(SpeedForceConfig.RELAX_MOVEMENT_CHECK, true) && SpeedStates.isActive(player)) {
            return original * 16.0F;
        }
        return original;
    }
}
