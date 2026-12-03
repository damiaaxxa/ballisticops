package com.ballisticops.client;

import com.ballisticops.vehicle.LauncherTruckEntity;
import com.ballisticops.vehicle.PlaneEntity;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.Perspective;

/** 0.6: in a vehicle the view is always third person (from the cockpit you couldn't see anything); on the flak gun, first person. */
public final class VehicleCamera {
    private static Perspective before;
    private static boolean riding;

    private VehicleCamera() {
    }

    public static boolean inVehicle(MinecraftClient mc) {
        return mc.player != null && (mc.player.getVehicle() instanceof PlaneEntity || mc.player.getVehicle() instanceof LauncherTruckEntity);
    }

    public static void tick(MinecraftClient mc) {
        boolean gun = mc.player != null && mc.player.getVehicle() instanceof com.ballisticops.vehicle.GunSeatEntity;
        boolean now = inVehicle(mc) || gun;
        if (now && !riding) before = mc.options.getPerspective();
        // on the flak gun you look through the sight
        if (gun && !mc.options.getPerspective().isFirstPerson()) mc.options.setPerspective(Perspective.FIRST_PERSON);
        if (!gun && now && mc.options.getPerspective().isFirstPerson()) mc.options.setPerspective(Perspective.THIRD_PERSON_BACK);
        if (!now && riding && before != null) {
            mc.options.setPerspective(before);
            before = null;
        }
        riding = now;
    }
}
