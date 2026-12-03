package com.ballisticops.client;

import com.ballisticops.block.FlakBlockEntity;
import com.ballisticops.client.particle.TracerParticle;
import com.ballisticops.network.FlakControlPayload;
import com.ballisticops.vehicle.GunSeatEntity;
import com.ballisticops.vehicle.PlaneEntity;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.List;

/**
 * 0.6: the gunner's side of the manned flak gun: trigger, fuse setting (rangefinder lock or by hand with the
 * wheel), zoom, and the target solution shown by {@link FlakHud}.
 */
public final class FlakClient {
    public static KeyBinding autoFuseKey;

    static boolean autoFuse = true;
    static float manualFuse = 200.0f;
    static float zoom = 1.0f;
    /** Locked aircraft and its firing solution. */
    static PlaneEntity lock;
    static Vec3d lead;
    static double lockRange;
    private static boolean wasTrigger;

    private FlakClient() {
    }

    public static FlakBlockEntity manned(MinecraftClient mc) {
        if (mc.player == null || mc.world == null || !(mc.player.getVehicle() instanceof GunSeatEntity seat)) return null;
        return mc.world.getBlockEntity(seat.gun()) instanceof FlakBlockEntity f ? f : null;
    }

    public static float zoomFactor() {
        return zoom;
    }

    public static float fuse() {
        return autoFuse && lock != null ? (float) lockRange : manualFuse;
    }

    /** Mouse wheel on the gun: set the fuse by hand. */
    public static boolean scroll(double amount) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (manned(mc) == null || amount == 0.0) return false;
        if (autoFuse && lock != null) manualFuse = (float) lockRange;
        autoFuse = false;
        manualFuse = (float) MathHelper.clamp(manualFuse + Math.signum(amount) * 10.0, FlakBlockEntity.MIN_FUSE, FlakBlockEntity.RANGE);
        return true;
    }

    public static void tick(MinecraftClient mc) {
        FlakBlockEntity flak = manned(mc);
        if (flak == null) {
            lock = null;
            zoom = 1.0f;
            wasTrigger = false;
            return;
        }
        while (autoFuseKey != null && autoFuseKey.wasPressed()) {
            autoFuse = !autoFuse;
            mc.player.sendMessage(net.minecraft.text.Text.literal(autoFuse ? "Fuse: AUTO (rangefinder)" : "Fuse: MANUAL (wheel)"), true);
        }
        float want = mc.options.useKey.isPressed() ? 3.0f : 1.0f;
        zoom += (want - zoom) * 0.35f;
        findLock(mc, flak);
        boolean trigger = mc.options.attackKey.isPressed();
        ClientPlayNetworking.send(new FlakControlPayload(flak.getPos(), trigger, fuse()));
        wasTrigger = trigger;
    }

    /** The aircraft nearest to the sight (within 10 degrees) is tracked by the rangefinder. */
    private static void findLock(MinecraftClient mc, FlakBlockEntity flak) {
        Vec3d eye = mc.player.getCameraPosVec(1.0f);
        Vec3d look = mc.player.getRotationVec(1.0f);
        Vec3d muzzle = flak.clientMuzzle();
        List<PlaneEntity> planes = new ArrayList<>(mc.world.getEntitiesByClass(PlaneEntity.class,
                new Box(eye, eye).expand(FlakBlockEntity.RANGE + 120.0), p -> p.isAlive() && !p.hasPassenger(mc.player)));
        planes.addAll(FarPlanes.ghosts());
        PlaneEntity best = null;
        Vec3d bestLead = null;
        double bestAng = Math.toRadians(10.0);
        double bestRange = 0;
        for (PlaneEntity p : planes) {
            Vec3d t = p.getEntityPos().add(0.0, p.type.axisY, 0.0);
            Vec3d v = new Vec3d(p.getX() - p.lastX, p.getY() - p.lastY, p.getZ() - p.lastZ);
            Vec3d l = intercept(muzzle, t, v);
            double r = l.distanceTo(muzzle);
            if (r > FlakBlockEntity.RANGE + 40.0) continue;
            Vec3d toT = t.subtract(eye).normalize();
            Vec3d toL = l.subtract(eye).normalize();
            double ang = Math.min(Math.acos(MathHelper.clamp(look.dotProduct(toT), -1.0, 1.0)),
                    Math.acos(MathHelper.clamp(look.dotProduct(toL), -1.0, 1.0)));
            if (ang < bestAng) {
                bestAng = ang;
                best = p;
                bestLead = l;
                bestRange = r;
            }
        }
        lock = best;
        lead = bestLead;
        lockRange = MathHelper.clamp(bestRange, FlakBlockEntity.MIN_FUSE, FlakBlockEntity.RANGE);
    }

    /** Where a shell (SHELL_SPEED, a little gravity) meets a target moving at v. */
    static Vec3d intercept(Vec3d m, Vec3d t, Vec3d v) {
        double s = FlakBlockEntity.SHELL_SPEED;
        Vec3d d = t.subtract(m);
        double a = v.dotProduct(v) - s * s;
        double b = 2.0 * d.dotProduct(v);
        double c = d.dotProduct(d);
        double disc = b * b - 4.0 * a * c;
        double time = Math.sqrt(c) / s;
        if (disc >= 0.0 && Math.abs(a) > 1.0e-6) {
            double r1 = (-b - Math.sqrt(disc)) / (2.0 * a);
            double r2 = (-b + Math.sqrt(disc)) / (2.0 * a);
            double best = Double.MAX_VALUE;
            if (r1 > 0.0) best = r1;
            if (r2 > 0.0 && r2 < best) best = r2;
            if (best != Double.MAX_VALUE) time = best;
        }
        // aim a little higher to make up for the drop of the shell
        return t.add(v.multiply(time)).add(0.0, 0.5 * 0.02 * time * time, 0.0);
    }

    /** The glowing tracer of a shell, flying to its burst point. */
    public static void shellTracer(FlakBlockEntity flak) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.world == null || PlaneClient.glowSprites == null) return;
        Vec3d dir = flak.clientDir();
        Vec3d m = flak.clientMuzzle();
        int life = Math.max(2, (int) Math.round(flak.lastFuse() / FlakBlockEntity.SHELL_SPEED));
        Vec3d v = dir.multiply(FlakBlockEntity.SHELL_SPEED);
        mc.particleManager.addParticle(new TracerParticle(mc.world, m.x, m.y, m.z, v.x, v.y, v.z, PlaneClient.glowSprites.getSprite(
                net.minecraft.util.math.random.Random.create()), life, 0.24f, 8.0f, 1.0f, 0.7f, 0.35f));
    }
}
