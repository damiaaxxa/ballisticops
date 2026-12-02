package com.ballisticops.registry;

import com.ballisticops.BallisticOps;
import net.minecraft.entity.damage.DamageType;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;

public final class ModDamage {
    public static final RegistryKey<DamageType> STEAM = RegistryKey.of(RegistryKeys.DAMAGE_TYPE, BallisticOps.id("steam"));
    public static final RegistryKey<DamageType> MISSILE_BLAST = RegistryKey.of(RegistryKeys.DAMAGE_TYPE, BallisticOps.id("missile_blast"));

    private ModDamage() {
    }
}
