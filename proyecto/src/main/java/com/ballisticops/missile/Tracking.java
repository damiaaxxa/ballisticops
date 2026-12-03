package com.ballisticops.missile;

import com.ballisticops.network.MissileTrackPayload;
import com.ballisticops.network.WarningPayload;
import it.unimi.dsi.fastutil.ints.Int2LongOpenHashMap;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.registry.RegistryKey;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

import java.util.HashMap;
import java.util.Map;

/**
 * Long-range awareness of missiles:
 * - sends the position of every missile to players too far away to "see" the entity, so their
 *   client can still draw the flame and the smoke trail in the sky (works great with Voxy / big
 *   render distances);
 * - remembers which missiles some radar has detected, so people in the impact zone get the
 *   on-screen "INCOMING - TAKE COVER" warning.
 */
public final class Tracking {
    private static final double NEAR = 48.0;
    private static final double FAR = 4096.0;
    private static final Map<RegistryKey<World>, Int2LongOpenHashMap> DETECTED = new HashMap<>();

    private Tracking() {
    }

    public static void broadcast(ServerWorld world, MissileEntity m) {
        Vec3d v = m.getVelocity();
        MissileTrackPayload payload = new MissileTrackPayload(m.getId(), m.getX(), m.getY(), m.getZ(),
                (float) v.x, (float) v.y, (float) v.z, m.getTier().ordinal(), m.flags(), m.eta(), m.segStart(), false);
        for (ServerPlayerEntity p : world.getPlayers()) {
            double dx = p.getX() - m.getX();
            double dz = p.getZ() - m.getZ();
            double d2 = dx * dx + dz * dz;
            if (d2 > NEAR * NEAR && d2 < FAR * FAR) ServerPlayNetworking.send(p, payload);
        }
    }

    public static void removed(ServerWorld world, MissileEntity m) {
        MissileTrackPayload payload = new MissileTrackPayload(m.getId(), m.getX(), m.getY(), m.getZ(), 0f, 0f, 0f,
                m.getTier().ordinal(), 0, -1, m.segStart(), true);
        for (ServerPlayerEntity p : world.getPlayers()) {
            double dx = p.getX() - m.getX();
            double dz = p.getZ() - m.getZ();
            if (dx * dx + dz * dz < FAR * FAR) ServerPlayNetworking.send(p, payload);
        }
        Int2LongOpenHashMap map = DETECTED.get(world.getRegistryKey());
        if (map != null) map.remove(m.getId());
    }

    /** Called by radars for every missile they can see. */
    public static void markDetected(ServerWorld world, int entityId) {
        DETECTED.computeIfAbsent(world.getRegistryKey(), k -> new Int2LongOpenHashMap()).put(entityId, world.getTime() + 40);
    }

    public static boolean isDetected(ServerWorld world, int entityId) {
        Int2LongOpenHashMap map = DETECTED.get(world.getRegistryKey());
        if (map == null || !map.containsKey(entityId)) return false;
        return map.get(entityId) >= world.getTime();
    }

    /** Warn everyone inside the predicted blast zone, if a radar is tracking the missile. */
    public static void warn(ServerWorld world, MissileEntity m) {
        int eta = m.eta();
        Vec3d aim = m.aimPoint();
        if (aim == null || eta < 0 || eta > 30 * 20 || !isDetected(world, m.getId())) return;
        double r = m.getTier().dangerRadius();
        WarningPayload payload = new WarningPayload(eta, m.getTier().shortName);
        for (ServerPlayerEntity p : world.getPlayers()) {
            double dx = p.getX() - aim.x;
            double dz = p.getZ() - aim.z;
            if (dx * dx + dz * dz < r * r) ServerPlayNetworking.send(p, payload);
        }
    }

    /** 0.6: missiles shot down recently (the radars announce it). */
    private static final Map<RegistryKey<World>, Int2LongOpenHashMap> INTERCEPTED = new HashMap<>();

    public static void markIntercepted(ServerWorld world, int entityId) {
        INTERCEPTED.computeIfAbsent(world.getRegistryKey(), k -> new Int2LongOpenHashMap()).put(entityId, world.getTime() + 200);
    }

    public static boolean wasIntercepted(ServerWorld world, int entityId) {
        Int2LongOpenHashMap map = INTERCEPTED.get(world.getRegistryKey());
        if (map == null || !map.containsKey(entityId)) return false;
        if (map.get(entityId) < world.getTime()) {
            map.remove(entityId);
            return false;
        }
        return true;
    }

    public static void clear() {
        DETECTED.clear();
        INTERCEPTED.clear();
    }
}
