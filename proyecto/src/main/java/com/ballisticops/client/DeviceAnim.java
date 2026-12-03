package com.ballisticops.client;

import com.ballisticops.block.DefenseBlockEntity;
import com.ballisticops.block.JammerBlock;
import com.ballisticops.block.JammerBlockEntity;
import com.ballisticops.block.SirenBlock;
import com.ballisticops.block.SirenBlockEntity;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.state.property.BooleanProperty;

import java.util.IdentityHashMap;
import java.util.Map;

/** 0.6: the moving parts of the base devices (spun up and down smoothly, so nothing jumps when switched on). */
public final class DeviceAnim {
    private static final class Spin {
        long lastNanos = System.nanoTime();
        float speed;
        float a;
        float b;
    }

    private static final Map<BlockEntity, Spin> SPIN = new IdentityHashMap<>();

    private DeviceAnim() {
    }

    private static Spin spin(BlockEntity be) {
        if (SPIN.size() > 512) SPIN.keySet().removeIf(BlockEntity::isRemoved);
        return SPIN.computeIfAbsent(be, k -> new Spin());
    }

    /** Seconds since this device was last drawn (capped). */
    private static float dt(Spin s) {
        long now = System.nanoTime();
        float dt = Math.min(0.1f, (now - s.lastNanos) / 1.0e9f);
        s.lastNanos = now;
        return dt;
    }

    private static boolean on(BlockEntity be, BooleanProperty p) {
        return be.getCachedState().contains(p) && be.getCachedState().get(p);
    }

    /** head yaw, rotor angle, lamp */
    public static float[] siren(SirenBlockEntity be, float pt) {
        Spin s = spin(be);
        float dt = dt(s);
        boolean active = on(be, SirenBlock.ACTIVE);
        s.speed += ((active ? 1.0f : 0.0f) - s.speed) * Math.min(1.0f, dt * 0.8f);
        s.a += s.speed * dt * 0.9f;
        s.b += s.speed * dt * 40.0f;
        return new float[]{s.a % (float) (Math.PI * 2), s.b % (float) (Math.PI * 2), active ? 1.0f : 0.0f};
    }

    /** array yaw, lamp */
    public static float[] jammer(JammerBlockEntity be, float pt) {
        Spin s = spin(be);
        float dt = dt(s);
        boolean active = on(be, JammerBlock.ACTIVE);
        s.speed += ((active ? 1.0f : 0.0f) - s.speed) * Math.min(1.0f, dt * 1.5f);
        s.a += s.speed * dt * 1.2f;
        boolean blink = active && (System.currentTimeMillis() / 400) % 2 == 0;
        return new float[]{s.a % (float) (Math.PI * 2), blink ? 1.0f : 0.0f};
    }

    /** turret yaw (slow search while armed), interceptors loaded */
    public static float[] launcher(DefenseBlockEntity be, float pt) {
        Spin s = spin(be);
        float dt = dt(s);
        boolean armed = be.ammo() > 0;
        s.speed += ((armed ? 1.0f : 0.0f) - s.speed) * Math.min(1.0f, dt * 0.5f);
        s.a += s.speed * dt * 0.25f;
        return new float[]{(float) Math.sin(s.a) * 1.2f, be.ammo()};
    }
}
