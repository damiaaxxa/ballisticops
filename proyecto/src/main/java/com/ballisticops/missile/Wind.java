package com.ballisticops.missile;

import com.ballisticops.network.WindPayload;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.registry.RegistryKey;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.World;

import java.util.HashMap;
import java.util.Map;

/**
 * A slowly changing wind per dimension (stronger in rain and storms). It drifts smoke, contrails and
 * fallout on the clients and pushes missiles a little off target.
 */
public final class Wind {
    private static final class State {
        double angle;
        double speed;
        double targetAngle;
        double targetSpeed;
        long nextChange;
    }

    private static final Map<RegistryKey<World>, State> STATES = new HashMap<>();

    private Wind() {
    }

    private static State state(World world) {
        return STATES.computeIfAbsent(world.getRegistryKey(), k -> {
            State s = new State();
            Random r = world.getRandom();
            s.angle = s.targetAngle = r.nextDouble() * Math.PI * 2;
            s.speed = s.targetSpeed = 0.01 + r.nextDouble() * 0.015;
            return s;
        });
    }

    /** Wind in blocks per tick (horizontal). Zero on the client side; the client keeps its own copy. */
    public static Vec3d vector(World world) {
        if (!(world instanceof ServerWorld)) return Vec3d.ZERO;
        State s = state(world);
        return new Vec3d(Math.cos(s.angle) * s.speed, 0, Math.sin(s.angle) * s.speed);
    }

    public static void tick(ServerWorld world) {
        State s = state(world);
        long t = world.getTime();
        if (t >= s.nextChange) {
            Random r = world.getRandom();
            s.targetAngle = s.angle + (r.nextDouble() - 0.5) * 1.6;
            double base = world.isThundering() ? 0.05 : world.isRaining() ? 0.03 : 0.012;
            s.targetSpeed = base * (0.6 + r.nextDouble() * 0.8);
            s.nextChange = t + 2400 + r.nextInt(2400);
        }
        s.angle += MathHelper.clamp(s.targetAngle - s.angle, -0.0008, 0.0008);
        s.speed += MathHelper.clamp(s.targetSpeed - s.speed, -0.00002, 0.00002);
        if (t % 100 == 0) {
            WindPayload payload = new WindPayload((float) (Math.cos(s.angle) * s.speed), (float) (Math.sin(s.angle) * s.speed));
            for (ServerPlayerEntity p : world.getPlayers()) ServerPlayNetworking.send(p, payload);
        }
    }

    public static void clear() {
        STATES.clear();
    }
}
