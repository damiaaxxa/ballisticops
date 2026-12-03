package com.ballisticops.missile;

import net.minecraft.registry.RegistryKey;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/**
 * Keeps missiles flying at full speed far from every player (0.5 patch).
 *
 * Minecraft only ticks an entity while its chunk is fully loaded. A missile racing into terrain that is still
 * loading (or being generated) used to freeze until the chunk was ready: seen from far away it seemed to slow
 * down and take ages to arrive. Now any missile the world skipped this tick is ticked here instead.
 */
public final class MissileKeeper {
    private static final Map<RegistryKey<World>, Set<MissileEntity>> ACTIVE = new HashMap<>();

    private MissileKeeper() {
    }

    public static void track(ServerWorld world, MissileEntity m) {
        ACTIVE.computeIfAbsent(world.getRegistryKey(), k -> new LinkedHashSet<>()).add(m);
    }

    public static void tick(ServerWorld world) {
        Set<MissileEntity> set = ACTIVE.get(world.getRegistryKey());
        if (set == null || set.isEmpty()) return;
        long now = world.getTime();
        for (MissileEntity m : new ArrayList<>(set)) {
            if (m.isRemoved() || m.getEntityWorld() != world) {
                set.remove(m);
                continue;
            }
            if (m.lastServerTick() != now && !world.getTickManager().shouldSkipTick(m)) world.tickEntity(m);
        }
    }

    /** Every missile in flight in this world (0.6: the radars scan this list instead of the whole sky). */
    public static java.util.Collection<MissileEntity> all(ServerWorld world) {
        Set<MissileEntity> set = ACTIVE.get(world.getRegistryKey());
        return set == null ? java.util.List.of() : new ArrayList<>(set);
    }

    public static void clear() {
        ACTIVE.clear();
    }
}
