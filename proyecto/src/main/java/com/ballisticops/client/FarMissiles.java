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

    /** Best guess of where the missile is now (extrapolated a few ticks). */
    public static Vec3d position(int id) {
        Entry e = MAP.get(id);
        if (e == null) return null;
        return e.pos.add(e.vel.multiply(Math.min(4, e.age)));
    }

    public static Int2ObjectOpenHashMap<Entry> all() {
        return MAP;
    }

    public static void tick() {
        MAP.int2ObjectEntrySet().removeIf(en -> ++en.getValue().age > 30);
    }

    public static void clear() {
        MAP.clear();
    }
}
