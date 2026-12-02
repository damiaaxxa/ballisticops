package com.ballisticops.missile;

/**
 * All tunable numbers for every missile live here.
 * r1 = crater radius, r2 = end of the "broken ground" ring, r3 = end of the cracks ring.
 * special = bomblet count (cluster), penetration depth (perforator) or fire radius (napalm).
 * Enum constant names are kept from 0.1/0.2 so old worlds keep their missiles; only the
 * display names changed (MK1 / MK2 / MK3 ...).
 */
public enum MissileTier {
    //        name                          short  seg speed accel  turn  lift  kind
    STRIKER("MK1 Ballistic Missile", "MK1", 2, 2.2, 0.05, 0.065, 30, Kind.STANDARD,
            // sphere r1 depth r2 brokenDepth r3 crackDepth rim fire  magma
            true, 10, 10, 30, 4, 50, 4, 0, 0.04f, false,
            // damage shake smokeTicks debris cap smokeScale flash hits special underwater
            120f, 1.1f, 280, 26, 0, 1.0f, 0.6f, 1, 0, 6,
            //          kind range  cep  fail   profile             drop fuel fuelTicks supersonic
            new Flight(1, 1500, 2.5, 0.02f, Profile.BALLISTIC, 0, 2, 200, false)),
    TEMPEST("MK2 Ballistic Missile", "MK2", 4, 2.6, 0.045, 0.055, 40, Kind.STANDARD,
            false, 30, 10, 40, 4, 70, 5, 3, 0.03f, false,
            220f, 1.8f, 440, 50, 26, 1.6f, 0.85f, 1, 0, 8,
            new Flight(2, 3000, 3.5, 0.025f, Profile.BALLISTIC, 1, 4, 400, true)),
    TITAN("MK3 Heavy Ballistic Missile", "MK3", 8, 2.9, 0.04, 0.045, 55, Kind.STANDARD,
            false, 60, 20, 80, 8, 140, 9, 6, 0.03f, true,
            450f, 2.8f, 640, 90, 46, 2.6f, 1.0f, 2, 0, 10,
            new Flight(3, 8000, 5.0, 0.03f, Profile.BALLISTIC, 3, 8, 800, true)),
    CLUSTER("Cluster Missile", "CLU", 2, 2.4, 0.05, 0.06, 30, Kind.CLUSTER,
            false, 3, 2, 5, 1, 8, 1, 0, 0.02f, false,
            40f, 0.6f, 120, 0, 0, 0.6f, 0.3f, 1, 24, 4,
            new Flight(4, 1800, 4.0, 0.02f, Profile.BALLISTIC, 0, 2, 200, false)),
    PERFORATOR("Perforator Missile", "PRF", 3, 2.6, 0.045, 0.055, 35, Kind.PERFORATOR,
            true, 9, 9, 13, 2, 26, 4, 0, 0.02f, false,
            160f, 1.6f, 300, 10, 0, 1.0f, 0.35f, 1, 28, 6,
            new Flight(5, 2500, 1.5, 0.02f, Profile.BALLISTIC, 1, 4, 300, true)),
    NAPALM("Napalm Missile", "NPM", 3, 2.4, 0.045, 0.055, 35, Kind.NAPALM,
            false, 5, 3, 9, 1, 16, 2, 1, 0.4f, false,
            60f, 1.0f, 440, 6, 0, 1.4f, 0.7f, 1, 24, 5,
            new Flight(6, 2000, 4.0, 0.02f, Profile.BALLISTIC, 1, 3, 300, false)),
    CRUISE("Cruise Missile", "CRS", 3, 1.7, 0.06, 0.08, 22, Kind.STANDARD,
            true, 12, 12, 32, 4, 52, 4, 0, 0.04f, false,
            140f, 1.2f, 300, 30, 0, 1.1f, 0.65f, 1, 0, 6,
            new Flight(9, 5000, 1.0, 0.015f, Profile.CRUISE, 1, 3, 300, false)),

    // ---- 0.4: new missiles based on real ones (new constants go at the END so old worlds keep theirs) ----

    /** After the 9K720 Iskander: fast, precise, flat quasi-ballistic arc, weaves in the terminal dive. */
    TACTICAL("Tactical Ballistic Missile", "TBM", 3, 3.0, 0.06, 0.07, 28, Kind.STANDARD,
            false, 16, 12, 40, 4, 64, 5, 3, 0.03f, false,
            240f, 1.8f, 420, 50, 24, 1.5f, 0.85f, 2, 0, 8,
            new Flight(10, 2800, 1.2, 0.015f, Profile.BALLISTIC, 1, 3, 300, true),
            new Special(0.16, true, 0, 9.0)),
    /** After the RT-2PM2 Topol-M: road-mobile ICBM, cold-launched (ejected by gas, ignites in the air). */
    ICBM("Mobile ICBM", "ICBM", 7, 3.2, 0.045, 0.045, 60, Kind.STANDARD,
            false, 72, 22, 96, 9, 165, 10, 7, 0.035f, true,
            600f, 3.2f, 760, 110, 56, 3.0f, 1.0f, 3, 0, 12,
            new Flight(11, 12000, 4.0, 0.025f, Profile.BALLISTIC, 3, 10, 900, true),
            new Special(0.36, false, 16, 9.0)),
    /** Fuel-air warhead: throws out a cloud of fuel, then ignites the whole cloud. Deadly in bunkers and caves. */
    THERMOBARIC("Thermobaric Missile", "TBX", 3, 2.6, 0.05, 0.06, 32, Kind.THERMOBARIC,
            false, 8, 5, 34, 2, 58, 3, 1, 0.25f, false,
            320f, 2.4f, 380, 20, 30, 1.8f, 1.0f, 1, 0, 6,
            new Flight(12, 2600, 2.5, 0.02f, Profile.BALLISTIC, 1, 3, 300, true)),
    /** After the BrahMos: supersonic cruise missile skimming a few blocks over the ground. Silent until it passes. */
    SUPERSONIC("Supersonic Cruise Missile", "SCM", 3, 5.2, 0.13, 0.1, 18, Kind.STANDARD,
            true, 13, 12, 34, 4, 54, 4, 0, 0.04f, false,
            260f, 1.4f, 300, 34, 0, 1.2f, 0.75f, 2, 0, 6,
            new Flight(13, 4500, 1.0, 0.015f, Profile.CRUISE, 1, 3, 300, true),
            new Special(0.30, false, 0, 5.0));

    public enum Kind {
        STANDARD, CLUSTER, PERFORATOR, NAPALM, THERMOBARIC
    }

    public enum Profile {
        /** Climbs high on an arc and comes down steeply on the target. */
        BALLISTIC,
        /** Flies low, following the terrain, hard for radars to see. */
        CRUISE
    }

    /**
     * renderKind = MissileSegmentBlock KIND, range = max ground distance in blocks, cep = typical miss
     * distance in blocks, failChance = chance of a malfunction, stageDrop = segments dropped at staging,
     * fuel = fuel units needed on the pad, fuelTicks = time to fuel it.
     */
    public record Flight(int renderKind, int range, double cep, float failChance, Profile profile, int stageDrop,
                         int fuel, int fuelTicks, boolean supersonic) {
    }

    /**
     * apexFactor = height of the arc as a fraction of the range (ballistic), evasive = weaves in the terminal
     * dive, coldLaunchTicks = ejected by gas and coasting this long before the motor ignites,
     * cruiseHeight = blocks above the terrain for cruise missiles.
     */
    public record Special(double apexFactor, boolean evasive, int coldLaunchTicks, double cruiseHeight) {
        public static final Special NONE = new Special(0.30, false, 0, 9.0);
    }

    public final String displayName;
    public final String shortName;
    public final int segments;
    public final double maxSpeed;
    public final double accel;
    public final double turnRate;
    public final int liftTicks;
    public final Kind kind;

    public final boolean sphere;
    public final int r1;
    public final int depth;
    public final int r2;
    public final int brokenDepth;
    public final int r3;
    public final int crackDepth;
    public final int rimHeight;
    public final float fireChance;
    public final boolean magma;

    public final float maxDamage;
    public final float shake;
    public final int smokeTicks;
    public final int debris;
    public final int capHeight;
    public final float smokeScale;
    public final float flash;
    public final int interceptHits;
    public final int special;
    public final int underwaterTravel;

    public final int renderKind;
    public final int range;
    public final double cep;
    public final float failChance;
    public final Profile profile;
    public final int stageDrop;
    public final int fuel;
    public final int fuelTicks;
    public final boolean supersonic;
    public final Special extra;

    MissileTier(String displayName, String shortName, int segments, double maxSpeed, double accel, double turnRate, int liftTicks, Kind kind,
                boolean sphere, int r1, int depth, int r2, int brokenDepth, int r3, int crackDepth, int rimHeight, float fireChance, boolean magma,
                float maxDamage, float shake, int smokeTicks, int debris, int capHeight, float smokeScale, float flash, int interceptHits,
                int special, int underwaterTravel, Flight flight) {
        this(displayName, shortName, segments, maxSpeed, accel, turnRate, liftTicks, kind, sphere, r1, depth, r2, brokenDepth, r3,
                crackDepth, rimHeight, fireChance, magma, maxDamage, shake, smokeTicks, debris, capHeight, smokeScale, flash,
                interceptHits, special, underwaterTravel, flight, Special.NONE);
    }

    MissileTier(String displayName, String shortName, int segments, double maxSpeed, double accel, double turnRate, int liftTicks, Kind kind,
                boolean sphere, int r1, int depth, int r2, int brokenDepth, int r3, int crackDepth, int rimHeight, float fireChance, boolean magma,
                float maxDamage, float shake, int smokeTicks, int debris, int capHeight, float smokeScale, float flash, int interceptHits,
                int special, int underwaterTravel, Flight flight, Special extra) {
        this.extra = extra;
        this.displayName = displayName;
        this.shortName = shortName;
        this.segments = segments;
        // 0.4.1: every missile flies ~20% faster.
        this.maxSpeed = maxSpeed * 1.2;
        this.accel = accel * 1.2;
        this.turnRate = turnRate;
        this.liftTicks = liftTicks;
        this.kind = kind;
        this.sphere = sphere;
        this.r1 = r1;
        this.depth = depth;
        this.r2 = r2;
        this.brokenDepth = brokenDepth;
        this.r3 = r3;
        this.crackDepth = crackDepth;
        this.rimHeight = rimHeight;
        this.fireChance = fireChance;
        this.magma = magma;
        this.maxDamage = maxDamage;
        this.shake = shake;
        this.smokeTicks = smokeTicks;
        this.debris = debris;
        this.capHeight = capHeight;
        this.smokeScale = smokeScale;
        this.flash = flash;
        this.interceptHits = interceptHits;
        this.special = special;
        this.underwaterTravel = underwaterTravel;
        this.renderKind = flight.renderKind();
        this.range = flight.range();
        this.cep = flight.cep();
        this.failChance = flight.failChance();
        this.profile = flight.profile();
        this.stageDrop = flight.stageDrop();
        this.fuel = flight.fuel();
        this.fuelTicks = flight.fuelTicks();
        this.supersonic = flight.supersonic();
    }

    /** Radius (blocks) around the impact point where people get the on-screen warning. */
    public int dangerRadius() {
        return Math.max(24, (int) (r2 * 1.3));
    }

    public boolean big() {
        return segments >= 4 || this == TACTICAL;
    }

    /** The really big ones (ICBM class): bigger fireball, deeper sounds. */
    public boolean huge() {
        return this == TITAN || this == ICBM;
    }

    public boolean coldLaunch() {
        return extra.coldLaunchTicks() > 0;
    }

    public static MissileTier byIndex(int i) {
        MissileTier[] v = values();
        return i >= 0 && i < v.length ? v[i] : null;
    }
}
