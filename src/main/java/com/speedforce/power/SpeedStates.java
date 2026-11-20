package com.speedforce.power;

import com.speedforce.registry.ModAttachments;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import net.minecraft.world.entity.player.Player;

/**
 * Side-agnostic lookup of a player's speedster state. The server reads the persistent attachment; clients read
 * the replicated copy pushed by {@link com.speedforce.network.SpeedStatePayload}. This class deliberately has no
 * client-only imports, so common code (e.g. mixins that run on both sides) can use it safely.
 */
public final class SpeedStates {
    private static final Int2ObjectMap<SpeedData> CLIENT_CACHE = new Int2ObjectOpenHashMap<>();

    public static SpeedData get(Player player) {
        if (player.level().isClientSide()) {
            SpeedData data = CLIENT_CACHE.get(player.getId());
            return data != null ? data : SpeedData.DEFAULT;
        }
        return player.getData(ModAttachments.SPEED);
    }

    public static boolean isActive(Player player) {
        return get(player).active();
    }

    // --- client replica (only ever touched on the client thread) ---

    public static SpeedData getClient(int entityId) {
        SpeedData data = CLIENT_CACHE.get(entityId);
        return data != null ? data : SpeedData.DEFAULT;
    }

    public static void putClient(int entityId, SpeedData data) {
        CLIENT_CACHE.put(entityId, data);
    }

    public static void clearClient() {
        CLIENT_CACHE.clear();
    }

    private SpeedStates() {}
}
