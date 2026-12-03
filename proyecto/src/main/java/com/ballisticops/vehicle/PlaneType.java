package com.ballisticops.vehicle;

import net.minecraft.util.math.Vec3d;

/**
 * The WWII-style planes: three bombers (0.5) and three fighters (0.6).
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
                    new Vec3d(1.7, 1.18, -1.22)}),

    // ---------------------------------------------------------------- 0.6 fighters
    /** Light, very agile fighter (Spitfire style): six guns in the wings, no bombs. */
    FIGHTER_LIGHT("plane_fighter_light", "Light Fighter",
            2.6, 0.74, 0.52, 0.034, 4.4f, 4.4f, 78.0f, 45.0f, 0, 0, 8.5f, 12.0f, 0.875f, 2.6f, 1.6f,
            new Vec3d[]{new Vec3d(0.0, 1.26, 0.94)},
            new Vec3d(0.0, 0.4, 0.0),
            new Vec3d[]{new Vec3d(0.0, 0.88, -1.34)},
            new Vec3d[]{new Vec3d(-1.19, 0.69, -0.75), new Vec3d(1.19, 0.69, -0.75), new Vec3d(-1.81, 0.71, -0.34),
                    new Vec3d(1.81, 0.71, -0.34), new Vec3d(-2.06, 0.72, -0.28), new Vec3d(2.06, 0.72, -0.28)},
            720, 2.2f, 12.0f, 0.625, 3.5),
    /** The fastest plane, long range escort fighter (P-51 style): six heavy machine guns. */
    FIGHTER_MID("plane_fighter_mid", "Escort Fighter",
            2.8, 0.8, 0.58, 0.034, 3.9f, 3.8f, 74.0f, 55.0f, 0, 0, 9.0f, 11.0f, 0.938f, 2.8f, 1.7f,
            new Vec3d[]{new Vec3d(0.0, 1.36, 1.03)},
            new Vec3d(0.0, 0.4, 0.0),
            new Vec3d[]{new Vec3d(0.0, 0.94, -1.56)},
            new Vec3d[]{new Vec3d(-1.44, 0.74, -0.44), new Vec3d(1.44, 0.74, -0.44), new Vec3d(-1.59, 0.75, -0.44),
                    new Vec3d(1.59, 0.75, -0.44), new Vec3d(-1.75, 0.76, -0.44), new Vec3d(1.75, 0.76, -0.44)},
            840, 2.6f, 10.0f, 0.625, 3.55),
    /** Tough fighter-bomber (P-47 style): eight heavy machine guns and two 250 kg bombs under the wings. */
    FIGHTER_HEAVY("plane_fighter_heavy", "Fighter-Bomber",
            2.5, 0.84, 0.62, 0.031, 3.3f, 3.2f, 70.0f, 80.0f, 500, 2, 9.5f, 12.0f, 1.0f, 3.0f, 1.8f,
            new Vec3d[]{new Vec3d(0.0, 1.44, 0.66)},
            new Vec3d(0.0, 0.49, 0.25),
            new Vec3d[]{new Vec3d(0.0, 1.0, -1.70)},
            new Vec3d[]{new Vec3d(-1.5, 0.79, -0.53), new Vec3d(1.5, 0.79, -0.53), new Vec3d(-1.66, 0.8, -0.53),
                    new Vec3d(1.66, 0.8, -0.53), new Vec3d(-1.81, 0.81, -0.53), new Vec3d(1.81, 0.81, -0.53),
                    new Vec3d(-1.97, 0.83, -0.53), new Vec3d(1.97, 0.83, -0.53)},
            1200, 2.6f, 8.0f, 0.625, 3.9);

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
    /** 0.6: muzzles of the guns, in left/right pairs (empty for bombers). */
    public final Vec3d[] guns;
    /** Rounds carried (all guns together). */
    public final int ammo;
    /** Damage of one bullet. */
    public final float gunDamage;
    /** Blocks per metre of the model (for the km/h of the speed gauge). */
    public final double scale;
    /** From the fuselage axis to the wing tip, in blocks. */
    public final double halfSpan;

    PlaneType(String model, String displayName, double maxSpeed, double takeoffSpeed, double stallSpeed, double accel,
              float pitchRate, float turnRate, float rollMax, float health, int capacityKg, int maxBombs, float cameraDistance,
              float groundPitch, float axisY, float width, float height, Vec3d[] seats, Vec3d bay, Vec3d[] props) {
        this(model, displayName, maxSpeed, takeoffSpeed, stallSpeed, accel, pitchRate, turnRate, rollMax, health, capacityKg, maxBombs,
                cameraDistance, groundPitch, axisY, width, height, seats, bay, props, new Vec3d[0], 0, 0.0f,
                switch (model) {
                    case "plane_dive" -> 7.0f;
                    case "plane_medium" -> 4.0f;
                    default -> 2.6f;
                },
                switch (model) {
                    case "plane_dive" -> 0.625;
                    case "plane_medium" -> 0.5625;
                    default -> 0.5;
                },
                switch (model) {
                    case "plane_dive" -> 4.1;
                    case "plane_medium" -> 6.0;
                    default -> 8.1;
                });
    }

    PlaneType(String model, String displayName, double maxSpeed, double takeoffSpeed, double stallSpeed, double accel,
              float pitchRate, float turnRate, float rollMax, float health, int capacityKg, int maxBombs, float cameraDistance,
              float groundPitch, float axisY, float width, float height, Vec3d[] seats, Vec3d bay, Vec3d[] props,
              Vec3d[] guns, int ammo, float gunDamage, float rollRate, double scale, double halfSpan) {
        this.model = model;
        this.displayName = displayName;
        this.maxSpeed = maxSpeed;
        this.takeoffSpeed = takeoffSpeed;
        this.stallSpeed = stallSpeed;
        this.accel = accel;
        this.pitchRate = pitchRate;
        this.turnRate = turnRate;
        this.rollMax = rollMax;
        this.rollRate = rollRate;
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
        this.guns = guns;
        this.ammo = ammo;
        this.gunDamage = gunDamage;
        this.scale = scale;
        this.halfSpan = halfSpan;
    }

    public boolean fighter() {
        return guns.length > 0;
    }

    /** Bombs hang under the wings and drop straight away (no bomb bay doors, no yoke). */
    public boolean wingBombs() {
        return fighter();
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
