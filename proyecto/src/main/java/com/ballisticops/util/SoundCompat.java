package com.ballisticops.util;

import net.minecraft.server.network.ServerPlayerEntity;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/**
 * Players whose client runs Sound Physics Remastered. For them, long-range sounds are played at the
 * real source position (instead of just in front of their head) so Sound Physics can muffle them
 * behind walls and in bunkers and add the echo of caves, valleys and cities.
 */
public final class SoundCompat {
    private static final Set<UUID> PHYSICS = new HashSet<>();

    private SoundCompat() {
    }

    public static void set(ServerPlayerEntity player, boolean soundPhysics) {
        if (soundPhysics) PHYSICS.add(player.getUuid());
        else PHYSICS.remove(player.getUuid());
    }

    public static void forget(UUID id) {
        PHYSICS.remove(id);
    }

    public static boolean hasPhysics(ServerPlayerEntity player) {
        return PHYSICS.contains(player.getUuid());
    }

    public static void clear() {
        PHYSICS.clear();
    }
}
