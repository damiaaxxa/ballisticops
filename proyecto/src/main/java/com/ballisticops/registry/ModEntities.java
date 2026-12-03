package com.ballisticops.registry;

import com.ballisticops.BallisticOps;
import com.ballisticops.missile.BombEntity;
import com.ballisticops.missile.BombletEntity;
import com.ballisticops.missile.InterceptorEntity;
import com.ballisticops.missile.MissileEntity;
import com.ballisticops.missile.MissileTier;
import com.ballisticops.missile.SpentStageEntity;
import com.ballisticops.vehicle.PlaneEntity;
import com.ballisticops.vehicle.PlaneType;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.SpawnGroup;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;

public final class ModEntities {
    public static final EntityType<MissileEntity> STRIKER = missile("missile_striker", MissileTier.STRIKER, 1.0f);
    public static final EntityType<MissileEntity> TEMPEST = missile("missile_tempest", MissileTier.TEMPEST, 1.0f);
    public static final EntityType<MissileEntity> TITAN = missile("missile_titan", MissileTier.TITAN, 1.5f);
    public static final EntityType<MissileEntity> CLUSTER = missile("missile_cluster", MissileTier.CLUSTER, 1.0f);
    public static final EntityType<MissileEntity> PERFORATOR = missile("missile_perforator", MissileTier.PERFORATOR, 1.0f);
    public static final EntityType<MissileEntity> NAPALM = missile("missile_napalm", MissileTier.NAPALM, 1.0f);
    public static final EntityType<MissileEntity> CRUISE = missile("missile_cruise", MissileTier.CRUISE, 1.0f);
    public static final EntityType<MissileEntity> TACTICAL = missile("missile_tactical", MissileTier.TACTICAL, 1.0f);
    public static final EntityType<MissileEntity> ICBM = missile("missile_icbm", MissileTier.ICBM, 1.0f);
    public static final EntityType<MissileEntity> THERMOBARIC = missile("missile_thermobaric", MissileTier.THERMOBARIC, 1.0f);
    public static final EntityType<MissileEntity> SUPERSONIC = missile("missile_supersonic", MissileTier.SUPERSONIC, 1.0f);

    public static final EntityType<SpentStageEntity> SPENT_STAGE = register("spent_stage",
            EntityType.Builder.<SpentStageEntity>create(SpentStageEntity::new, SpawnGroup.MISC)
                    .dimensions(1.0f, 1.0f).maxTrackingRange(16).trackingTickInterval(2).makeFireImmune());

    public static final EntityType<InterceptorEntity> INTERCEPTOR = register("interceptor",
            EntityType.Builder.<InterceptorEntity>create(InterceptorEntity::new, SpawnGroup.MISC)
                    .dimensions(0.5f, 0.5f).maxTrackingRange(16).trackingTickInterval(1).makeFireImmune());

    public static final EntityType<com.ballisticops.vehicle.LauncherTruckEntity> LAUNCHER_TRUCK = register("launcher_truck",
            EntityType.Builder.<com.ballisticops.vehicle.LauncherTruckEntity>create(com.ballisticops.vehicle.LauncherTruckEntity::new, SpawnGroup.MISC)
                    .dimensions(3.0f, 2.6f).maxTrackingRange(10).trackingTickInterval(1).makeFireImmune());

    public static final EntityType<BombletEntity> BOMBLET = register("bomblet",
            EntityType.Builder.<BombletEntity>create(BombletEntity::new, SpawnGroup.MISC)
                    .dimensions(0.35f, 0.35f).maxTrackingRange(12).trackingTickInterval(1).makeFireImmune());

    // 0.5 bombers and their bombs
    public static final EntityType<PlaneEntity> PLANE_DIVE = plane("plane_dive", PlaneType.DIVE);
    public static final EntityType<PlaneEntity> PLANE_MEDIUM = plane("plane_medium", PlaneType.MEDIUM);
    public static final EntityType<PlaneEntity> PLANE_HEAVY = plane("plane_heavy", PlaneType.HEAVY);
    public static final EntityType<PlaneEntity> PLANE_FIGHTER_LIGHT = plane("plane_fighter_light", PlaneType.FIGHTER_LIGHT);
    public static final EntityType<PlaneEntity> PLANE_FIGHTER_MID = plane("plane_fighter_mid", PlaneType.FIGHTER_MID);
    public static final EntityType<PlaneEntity> PLANE_FIGHTER_HEAVY = plane("plane_fighter_heavy", PlaneType.FIGHTER_HEAVY);

    public static final EntityType<BombEntity> BOMB = register("bomb",
            EntityType.Builder.<BombEntity>create(BombEntity::new, SpawnGroup.MISC)
                    .dimensions(0.6f, 0.6f).maxTrackingRange(20).trackingTickInterval(1).makeFireImmune());

    /** 0.6: the gunner's seat of the manual flak gun. */
    public static final EntityType<com.ballisticops.vehicle.GunSeatEntity> GUN_SEAT = register("gun_seat",
            EntityType.Builder.<com.ballisticops.vehicle.GunSeatEntity>create(com.ballisticops.vehicle.GunSeatEntity::new, SpawnGroup.MISC)
                    .dimensions(0.3f, 0.3f).maxTrackingRange(10).trackingTickInterval(1).disableSaving().makeFireImmune());

    private ModEntities() {
    }

    private static EntityType<PlaneEntity> plane(String name, PlaneType t) {
        return register(name, EntityType.Builder.<PlaneEntity>create((type, world) -> new PlaneEntity(type, world, t), SpawnGroup.MISC)
                .dimensions(t.width, t.height)
                .maxTrackingRange(20)
                .trackingTickInterval(1)
                .makeFireImmune());
    }

    public static EntityType<PlaneEntity> planeType(PlaneType t) {
        return switch (t) {
            case DIVE -> PLANE_DIVE;
            case MEDIUM -> PLANE_MEDIUM;
            case HEAVY -> PLANE_HEAVY;
            case FIGHTER_LIGHT -> PLANE_FIGHTER_LIGHT;
            case FIGHTER_MID -> PLANE_FIGHTER_MID;
            case FIGHTER_HEAVY -> PLANE_FIGHTER_HEAVY;
        };
    }

    private static EntityType<MissileEntity> missile(String name, MissileTier tier, float width) {
        return register(name, EntityType.Builder.<MissileEntity>create(MissileEntity::new, SpawnGroup.MISC)
                .dimensions(width, tier.segments)
                .maxTrackingRange(20)
                .trackingTickInterval(1)
                .makeFireImmune());
    }

    private static <T extends net.minecraft.entity.Entity> EntityType<T> register(String name, EntityType.Builder<T> builder) {
        RegistryKey<EntityType<?>> key = RegistryKey.of(RegistryKeys.ENTITY_TYPE, BallisticOps.id(name));
        return Registry.register(Registries.ENTITY_TYPE, key, builder.build(key));
    }

    public static EntityType<MissileEntity> typeOf(MissileTier tier) {
        return switch (tier) {
            case STRIKER -> STRIKER;
            case TEMPEST -> TEMPEST;
            case TITAN -> TITAN;
            case CLUSTER -> CLUSTER;
            case PERFORATOR -> PERFORATOR;
            case NAPALM -> NAPALM;
            case CRUISE -> CRUISE;
            case TACTICAL -> TACTICAL;
            case ICBM -> ICBM;
            case THERMOBARIC -> THERMOBARIC;
            case SUPERSONIC -> SUPERSONIC;
        };
    }

    public static MissileTier tierOf(EntityType<?> type) {
        if (type == TITAN) return MissileTier.TITAN;
        if (type == TEMPEST) return MissileTier.TEMPEST;
        if (type == CLUSTER) return MissileTier.CLUSTER;
        if (type == PERFORATOR) return MissileTier.PERFORATOR;
        if (type == NAPALM) return MissileTier.NAPALM;
        if (type == CRUISE) return MissileTier.CRUISE;
        if (type == TACTICAL) return MissileTier.TACTICAL;
        if (type == ICBM) return MissileTier.ICBM;
        if (type == THERMOBARIC) return MissileTier.THERMOBARIC;
        if (type == SUPERSONIC) return MissileTier.SUPERSONIC;
        return MissileTier.STRIKER;
    }

    public static void init() {
    }
}
