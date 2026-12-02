package com.ballisticops.client;

import com.ballisticops.network.MissileTrackPayload;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import net.minecraft.util.math.Vec3d;

/** Missiles too far away to be real entities on this client: last known position, speed and state. */
public final class FarMissiles {
    public static final class Entry {
        public Vec3d pos;
        public Vec3d vel;
        public int tier;
        public int flags;
        public int eta;
        public int segStart;
        public int age;
        public Vec3d lastDrawn;
        /** Smoothed position shown on screen: flies on at the last known speed between updates. */
        public Vec3d shown;
    }

    private static final Int2ObjectOpenHashMap<Entry> MAP = new Int2ObjectOpenHashMap<>();

    private FarMissiles() {
    }

    public static void update(MissileTrackPayload p) {
        if (p.removed()) {
            MAP.remove(p.id());
            return;
        }
        Entry e = MAP.get(p.id());
        if (e == null) {
            e = new Entry();
            MAP.put(p.id(), e);
        }
        e.pos = new Vec3d(p.x(), p.y(), p.z());
        e.vel = new Vec3d(p.vx(), p.vy(), p.vz());
        e.tier = p.tier();
        e.flags = p.flags();
        e.eta = p.eta();
        e.segStart = p.segStart();
        e.age = 0;
    }

    public static Entry get(int id) {
        return MAP.get(id);
    }

    /**
     * Where the missile is drawn now: dead reckoning at its last known speed, gently pulled toward each new report,
     * so it never seems to slow down or stutter when updates come late.
     */
    public static Vec3d position(int id) {
        Entry e = MAP.get(id);
        if (e == null) return null;
        return e.shown != null ? e.shown : e.pos;
    }

    public static Int2ObjectOpenHashMap<Entry> all() {
        return MAP;
    }

    public static void tick() {
        MAP.int2ObjectEntrySet().removeIf(en -> ++en.getValue().age > 60);
        for (Entry e : MAP.values()) {
            Vec3d target = e.pos.add(e.vel.multiply(Math.min(40, e.age)));
            if (e.shown == null || e.shown.squaredDistanceTo(target) > 64.0 * 64.0) {
                e.shown = target;
            } else {
                Vec3d next = e.shown.add(e.vel);
                e.shown = next.add(target.subtract(next).multiply(0.25));
            }
        }
    }

    public static void clear() {
        MAP.clear();
    }
}
