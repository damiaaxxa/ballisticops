package com.ballisticops.client;

import com.ballisticops.missile.MissileTier;
import com.ballisticops.vehicle.LauncherTruckEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

import java.util.List;

/** Tooltip lines with the main numbers of each missile and the real missile it is based on. */
public final class MissileInfo {
    private MissileInfo() {
    }

    private static String basedOn(MissileTier t) {
        return switch (t) {
            case STRIKER -> "R-17 \"Scud\"";
            case TEMPEST -> "Pershing II";
            case TITAN -> "LGM-118 Peacekeeper";
            case CLUSTER -> "MGM-140 ATACMS";
            case PERFORATOR -> "GBU-28 bunker buster";
            case NAPALM -> "incendiary rocket";
            case CRUISE -> "BGM-109 Tomahawk";
            case TACTICAL -> "9K720 Iskander";
            case ICBM -> "RT-2PM2 Topol-M";
            case THERMOBARIC -> "fuel-air explosive";
            case SUPERSONIC -> "BrahMos";
        };
    }

    /** 0.5: what makes each missile special. */
    private static String special(MissileTier t) {
        return switch (t) {
            case STRIKER -> "Fragmentation: shrapnel hits anyone in the open up to 40 blocks and smashes glass and leaves";
            case TEMPEST -> "Radar seeker: locks onto the closest moving mob, player or vehicle near the target";
            case TITAN -> "MIRV: releases 6 warheads that hit a ring around the target";
            case CLUSTER -> "Submunitions: rains bomblets over a wide area (anti-personnel)";
            case PERFORATOR -> "Bunker buster: digs deep before exploding";
            case NAPALM -> "Incendiary: sets everything on fire";
            case CRUISE -> "Re-targetable: circles over the target until you press ATTACK on the laptop";
            case TACTICAL -> "Decoys: releases 3 decoys that fool radars and interceptors";
            case ICBM -> "EMP: knocks out radars, defenses, sirens, jammers and laptops for 60 s";
            case THERMOBARIC -> "Fuel-air: huge blast wave, deadly inside bunkers and caves";
            case SUPERSONIC -> "Kinetic: smashes through walls and explodes inside the building";
        };
    }

    public static void append(MissileTier t, List<Text> lines) {
        lines.add(Text.literal(special(t)).formatted(Formatting.GOLD));
        double topSpeed = t.profile == MissileTier.Profile.CRUISE ? t.maxSpeed : t.maxSpeed * 1.6;
        lines.add(Text.literal("Based on: " + basedOn(t)).formatted(Formatting.DARK_GRAY));
        lines.add(Text.literal("Range: " + t.range + " blocks   Top speed: Mach " + String.format("%.1f", topSpeed / ClientMissileFx.MACH1))
                .formatted(Formatting.GRAY));
        lines.add(Text.literal("Blast: crater " + t.r1 + "  damage zone " + t.r2 + "  accuracy +/-" + String.format("%.1f", t.cep))
                .formatted(Formatting.GRAY));
        String launch = t.coldLaunch() ? "cold launch" : t.profile == MissileTier.Profile.CRUISE ? "terrain-hugging cruise" : "ballistic arc";
        lines.add(Text.literal("Flight: " + launch + "   Fuel: " + t.fuel + "   Size: " + t.segments + " blocks").formatted(Formatting.GRAY));
        if (LauncherTruckEntity.canCarry(t)) lines.add(Text.literal("Fits the launcher truck").formatted(Formatting.DARK_GREEN));
    }
}
