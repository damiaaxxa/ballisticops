package com.ballisticops.screen;

import com.ballisticops.missile.MissileTier;
import com.ballisticops.registry.ModItems;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

/** What each warhead builds, and the airframe + engines it needs. */
public final class AssemblyRecipes {
    public record Result(MissileTier tier, Item airframe, int engines) {
    }

    private AssemblyRecipes() {
    }

    public static Result forWarhead(ItemStack warhead) {
        if (warhead.isOf(ModItems.LIGHT_WARHEAD)) return new Result(MissileTier.STRIKER, ModItems.AIRFRAME_SMALL, 1);
        if (warhead.isOf(ModItems.CLUSTER_WARHEAD)) return new Result(MissileTier.CLUSTER, ModItems.AIRFRAME_SMALL, 1);
        if (warhead.isOf(ModItems.HEAVY_WARHEAD)) return new Result(MissileTier.TEMPEST, ModItems.AIRFRAME_MEDIUM, 2);
        if (warhead.isOf(ModItems.PENETRATOR_WARHEAD)) return new Result(MissileTier.PERFORATOR, ModItems.AIRFRAME_MEDIUM, 2);
        if (warhead.isOf(ModItems.NAPALM_WARHEAD)) return new Result(MissileTier.NAPALM, ModItems.AIRFRAME_MEDIUM, 2);
        if (warhead.isOf(ModItems.TITAN_WARHEAD)) return new Result(MissileTier.TITAN, ModItems.AIRFRAME_LARGE, 4);
        if (warhead.isOf(ModItems.CRUISE_WARHEAD)) return new Result(MissileTier.CRUISE, ModItems.AIRFRAME_MEDIUM, 1);
        if (warhead.isOf(ModItems.TACTICAL_WARHEAD)) return new Result(MissileTier.TACTICAL, ModItems.AIRFRAME_MEDIUM, 2);
        if (warhead.isOf(ModItems.STRATEGIC_WARHEAD)) return new Result(MissileTier.ICBM, ModItems.AIRFRAME_LARGE, 4);
        if (warhead.isOf(ModItems.FUEL_AIR_WARHEAD)) return new Result(MissileTier.THERMOBARIC, ModItems.AIRFRAME_MEDIUM, 2);
        if (warhead.isOf(ModItems.RAMJET_WARHEAD)) return new Result(MissileTier.SUPERSONIC, ModItems.AIRFRAME_MEDIUM, 2);
        return null;
    }

    public static Result match(ItemStack airframe, ItemStack engines, ItemStack guidance, ItemStack warhead) {
        Result r = forWarhead(warhead);
        if (r == null) return null;
        if (!airframe.isOf(r.airframe())) return null;
        if (!engines.isOf(ModItems.ROCKET_ENGINE) || engines.getCount() < r.engines()) return null;
        if (!guidance.isOf(ModItems.GUIDANCE_CHIP)) return null;
        return r;
    }

    public static boolean isAirframe(ItemStack s) {
        return s.isOf(ModItems.AIRFRAME_SMALL) || s.isOf(ModItems.AIRFRAME_MEDIUM) || s.isOf(ModItems.AIRFRAME_LARGE);
    }

    public static boolean isWarhead(ItemStack s) {
        return forWarhead(s) != null;
    }
}
