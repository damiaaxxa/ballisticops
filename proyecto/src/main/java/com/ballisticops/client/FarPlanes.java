package com.ballisticops.client;

import com.ballisticops.network.PlaneTrackPayload;
import com.ballisticops.registry.ModEntities;
import com.ballisticops.vehicle.PlaneEntity;
import com.ballisticops.vehicle.PlaneType;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.Vec3d;
import org.joml.Quaternionf;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * 0.6: planes beyond the distance where the server sends them as entities. Each one gets a stand-in plane
 * (never added to the world) that flies on at its last known speed between reports, so it is still drawn with
 * its real model, leaves its contrails and is heard from far away.
 */
public final class FarPlanes {
    private static final class Ghost {
        PlaneEntity plane;
        Vec3d pos;
        Vec3d vel;
        Quaternionf q;
        float throttle;
        float speed;
        float health;
        int flags;
        int age;
        Vec3d shown;
        Quaternionf shownQ;
    }

    private static final Int2ObjectOpenHashMap<Ghost> MAP = new Int2ObjectOpenHashMap<>();
    private static final List<PlaneEntity> VISIBLE = new ArrayList<>();

    private FarPlanes() {
    }

    public static void update(PlaneTrackPayload p) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.world == null) return;
        Ghost g = MAP.get(p.id());
        if (p.removed()) {
            if (g != null) {
                g.plane.discard();
                MAP.remove(p.id());
            }
            return;
        }
        if (realEntity(mc, p.id())) return;
        PlaneType type = PlaneType.byIndex(p.type());
        if (g != null && g.plane.type != type) {
            g.plane.discard();
            g = null;
        }
        Vec3d pos = new Vec3d(p.x(), p.y(), p.z());
        Quaternionf q = new Quaternionf(p.qx(), p.qy(), p.qz(), p.qw());
        if (!q.isFinite() || q.lengthSquared() < 0.5f) q.identity();
        if (g == null) {
            g = new Ghost();
            g.plane = new PlaneEntity(ModEntities.planeType(type), mc.world, type);
            g.plane.setId(-1000 - p.id());
            g.plane.farInit(pos, q);
            g.shown = pos;
            g.shownQ = new Quaternionf(q);
            MAP.put(p.id(), g);
        }
        g.pos = pos;
        g.vel = new Vec3d(p.vx(), p.vy(), p.vz());
        g.q = q;
        g.throttle = p.throttle();
        g.speed = p.speed();
        g.flags = p.flags();
        g.health = p.health();
        g.age = 0;
    }

    private static boolean realEntity(MinecraftClient mc, int id) {
        Entity e = mc.world.getEntityById(id);
        return e instanceof PlaneEntity && !e.isRemoved();
    }

    public static void tick(MinecraftClient mc) {
        VISIBLE.clear();
        if (mc.world == null) {
            clear();
            return;
        }
        Iterator<Ghost> it = MAP.values().iterator();
        while (it.hasNext()) {
            Ghost g = it.next();
            if (++g.age > 40 || realEntity(mc, -1000 - g.plane.getId()) || g.plane.getEntityWorld() != mc.world) {
                g.plane.discard();
                it.remove();
                continue;
            }
            // dead reckoning, gently pulled toward the latest report
            Vec3d target = g.pos.add(g.vel.multiply(Math.min(20, g.age)));
            if (g.shown.squaredDistanceTo(target) > 48.0 * 48.0) {
                g.shown = target;
            } else {
                Vec3d next = g.shown.add(g.vel);
                g.shown = next.add(target.subtract(next).multiply(0.25));
            }
            g.shownQ.slerp(g.q, 0.35f).normalize();
            g.plane.farStep(g.shown, g.shownQ, g.throttle, g.speed, g.flags, g.health);
            PlaneClient.INSTANCE.tick(g.plane);
            VISIBLE.add(g.plane);
        }
    }

    /** Stand-ins to draw this frame. */
    public static List<PlaneEntity> ghosts() {
        return VISIBLE;
    }

    public static void clear() {
        for (Ghost g : MAP.values()) g.plane.discard();
        MAP.clear();
        VISIBLE.clear();
    }
}
