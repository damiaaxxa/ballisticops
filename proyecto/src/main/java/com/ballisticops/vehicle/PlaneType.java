package com.ballisticops.vehicle;

import net.minecraft.util.math.Vec3d;

/**
 * The three WWII-style bombers (0.5).
 *
 * All positions are in the model frame, in blocks: x = right wing, y = up from the ground under the main
 * wheels, z = toward the tail (the nose points to -z). Speeds are blocks per tick.
 */
public enum PlaneType {
    /** Single engine, two seats, one bomb under the belly on a swinging yoke (SBD Dauntless style). */
    DIVE("plane_dive", "Dive Bomber",
            2.1, 0.80, 0.58, 0.026, 3.0f, 3.1f, 65.0f, 60.0f, 1000, 2, 9.0f, 11.0f, 0.97f, 3.0f, 1.8f,
            new Vec3d[]{new Vec3d(0.0, 1.38, 0.69), new Vec3d(0.0, 1.36, 1.56)},
            new Vec3d(0.0, 0.37, 0.5),
            new Vec3d[]{new Vec3d(0.0, 0.97, -1.48)}),
    /** Twin engines, glass nose, bomb bay (B-25 Mitchell style). */
    MEDIUM("plane_medium", "Medium Bomber",
            1.85, 0.88, 0.66, 0.021, 2.2f, 2.1f, 50.0f, 120.0f, 3000, 8, 13.0f, 0.0f, 1.07f, 4.0f, 2.2f,
            new Vec3d[]{new Vec3d(-0.21, 1.50, -1.24), new Vec3d(0.21, 1.50, -1.24), new Vec3d(0.0, 1.18, -2.59),
                    new Vec3d(0.0, 1.66, 0.9)},
            new Vec3d(0.0, 0.62, 0.56),
            new Vec3d[]{new Vec3d(-1.63, 1.21, -1.49), new Vec3d(1.63, 1.21, -1.49)}),
    /** Four engines, turrets everywhere, the biggest bomb bay (B-17 Flying Fortress style). */
    HEAVY("plane_heavy", "Heavy Bomber",
            1.6, 0.94, 0.72, 0.016, 1.6f, 1.5f, 40.0f, 200.0f, 10000, 12, 17.0f, 10.0f, 1.175f, 5.0f, 2.6f,
            new Vec3d[]{new Vec3d(-0.21, 1.68, -1.05), new Vec3d(0.21, 1.68, -1.05), new Vec3d(0.0, 1.30, -2.55),
                    new Vec3d(0.0, 1.86, -0.2)},
            new Vec3d(0.0, 0.68, 0.9),
            new Vec3d[]{new Vec3d(-1.7, 1.18, -1.22), new Vec3d(-3.3, 1.31, -1.22), new Vec3d(3.3, 1.31, -1.22),
                    new Vec3d(1.7, 1.18, -1.22)});

    public final String model;
    public final String displayName;
    /** Level flight top speed at full throttle; diving goes faster. */
    public final double maxSpeed;
    public final double takeoffSpeed;
    public final double stallSpeed;
    public final double accel;
    /** Degrees per tick at full control authority. */
    public final float pitchRate;
    public final float turnRate;
    public final float rollMax;
    /** 0.6 free flight: roll rate at full stick (degrees per tick). */
    public final float rollRate;
    /** Has dive brakes (more drag when braking, higher dive limit). */
    public final boolean diveBrakes;
    public final float health;
    public final int capacityKg;
    public final int maxBombs;
    public final float cameraDistance;
    /** Nose-up angle when standing on its wheels (taildraggers); 0 for the tricycle gear of the medium bomber. */
    public final float groundPitch;
    /** Height of the fuselage axis: the plane rolls around it. */
    public final float axisY;
    public final float width;
    public final float height;
    /** Eye position of each seat: [0] is the pilot. */
    public final Vec3d[] seats;
    public final Vec3d bay;
    public final Vec3d[] props;

    PlaneType(String model, String displayName, double maxSpeed, double takeoffSpeed, double stallSpeed, double accel,
              float pitchRate, float turnRate, float rollMax, float health, int capacityKg, int maxBombs, float cameraDistance,
              float groundPitch, float axisY, float width, float height, Vec3d[] seats, Vec3d bay, Vec3d[] props) {
        this.model = model;
        this.displayName = displayName;
        this.maxSpeed = maxSpeed;
        this.takeoffSpeed = takeoffSpeed;
        this.stallSpeed = stallSpeed;
        this.accel = accel;
        this.pitchRate = pitchRate;
        this.turnRate = turnRate;
        this.rollMax = rollMax;
        this.rollRate = switch (model) {
            case "plane_dive" -> 7.0f;
            case "plane_medium" -> 4.0f;
            case "plane_heavy" -> 2.6f;
            default -> 10.0f;
        };
        this.diveBrakes = model.equals("plane_dive");
        this.health = health;
        this.capacityKg = capacityKg;
        this.maxBombs = maxBombs;
        this.cameraDistance = cameraDistance;
        this.groundPitch = groundPitch;
        this.axisY = axisY;
        this.width = width;
        this.height = height;
        this.seats = seats;
        this.bay = bay;
        this.props = props;
    }

    public double cruiseSpeed() {
        return maxSpeed * 0.75;
    }

    public boolean taildragger() {
        return groundPitch > 0.0f;
    }

    public static PlaneType byIndex(int i) {
        PlaneType[] v = values();
        return i >= 0 && i < v.length ? v[i] : DIVE;
    }
}
