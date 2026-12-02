package com.ballisticops.missile;

/**
 * Free-fall bombs for the bombers (0.5). They are not missiles: no radar, siren or interceptor reacts to them.
 * The blast reuses the missile warheads ({@link #tier}).
 */
public enum BombType {
    GP250("bomb_250", "250 kg Bomb", 250, MissileTier.STRIKER, 0,
            "General purpose bomb. Small, cheap: drop them in sticks."),
    GP500("bomb_500", "500 kg Bomb", 500, MissileTier.TEMPEST, 0,
            "The workhorse: as strong as an MK2 warhead."),
    INCENDIARY("bomb_incendiary", "Incendiary Bomb", 250, MissileTier.NAPALM, 0,
            "Bursts 30 blocks above the ground and rains fire over a wide area."),
    TALLBOY("bomb_tallboy", "Tallboy", 5400, MissileTier.PERFORATOR, 14,
            "Earthquake bomb: buries itself ~14 blocks deep before it goes off. Bunker buster."),
    GRAND_SLAM("bomb_grandslam", "Grand Slam", 10000, MissileTier.TITAN, 10,
            "The biggest bomb of the war: digs in ~10 blocks, then an MK3-sized blast. Heavy bomber only."),
    MOAB("bomb_moab", "MOAB", 9800, MissileTier.THERMOBARIC, 0,
            "Parachute-retarded fuel-air bomb that bursts just above the ground. Heavy bomber only.");

    public final String model;
    public final String displayName;
    public final int kg;
    public final MissileTier tier;
    /** How deep it digs before detonating (0 = goes off on contact). */
    public final double dig;
    public final String description;

    BombType(String model, String displayName, int kg, MissileTier tier, double dig, String description) {
        this.model = model;
        this.displayName = displayName;
        this.kg = kg;
        this.tier = tier;
        this.dig = dig;
        this.description = description;
    }

    public boolean parachute() {
        return this == MOAB;
    }

    /** Bigger bombs whistle lower. */
    public float whistlePitch() {
        return switch (this) {
            case GP250, INCENDIARY -> 1.15f;
            case GP500 -> 1.0f;
            case TALLBOY -> 0.82f;
            case GRAND_SLAM -> 0.72f;
            case MOAB -> 0.7f;
        };
    }

    public static BombType byIndex(int i) {
        BombType[] v = values();
        return i >= 0 && i < v.length ? v[i] : GP250;
    }
}
