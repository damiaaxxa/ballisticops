package com.ballisticops.vehicle;

import com.ballisticops.network.PlaneTrackPayload;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.Vec3d;
import org.joml.Quaternionf;

/**
 * 0.6: planes seen from far away. Past the distance where the server stops sending the plane as an entity
 * (the view distance), its position and attitude are still sent a few times a second, so the client can keep
 * drawing the real model in the sky and hear its engines (also works with Voxy and other big render distances).
 */
public final class PlaneTracking {
    public static final double FAR = 3200.0;

    private PlaneTracking() {
    }

    /** Distance from which a player no longer has the plane as an entity (with a margin of overlap). */
    private static double near(ServerWorld world) {
        int view = world.getServer().getPlayerManager().getViewDistance();
        return Math.max(48.0, Math.min(20 * 16, view * 16) - 24.0);
    }

    public static void broadcast(ServerWorld world, PlaneEntity plane) {
        PlaneTrackPayload payload = payload(plane, false);
        double near = near(world);
        for (ServerPlayerEntity p : world.getPlayers()) {
            double dx = p.getX() - plane.getX();
            double dz = p.getZ() - plane.getZ();
            double d2 = dx * dx + dz * dz;
            if (d2 > near * near && d2 < FAR * FAR) ServerPlayNetworking.send(p, payload);
        }
    }

    public static void removed(ServerWorld world, PlaneEntity plane) {
        PlaneTrackPayload payload = payload(plane, true);
        for (ServerPlayerEntity p : world.getPlayers()) {
            double dx = p.getX() - plane.getX();
            double dz = p.getZ() - plane.getZ();
            if (dx * dx + dz * dz < FAR * FAR) ServerPlayNetworking.send(p, payload);
        }
    }

    private static PlaneTrackPayload payload(PlaneEntity plane, boolean removed) {
        Vec3d v = plane.getMovement();
        Quaternionf q = plane.orientation();
        return new PlaneTrackPayload(plane.getId(), plane.type.ordinal(), plane.getX(), plane.getY(), plane.getZ(),
                (float) v.x, (float) v.y, (float) v.z, q.x, q.y, q.z, q.w, plane.throttle(), (float) plane.speed(),
                plane.trackedFlags(), plane.health(), removed);
    }
}
