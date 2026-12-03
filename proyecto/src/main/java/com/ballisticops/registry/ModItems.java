package com.ballisticops.registry;

import com.ballisticops.BallisticOps;
import com.ballisticops.item.LaunchPadItem;
import com.ballisticops.item.MissileItem;
import com.ballisticops.item.SignalLinkerItem;
import com.ballisticops.missile.BombType;
import com.ballisticops.missile.MissileTier;
import com.ballisticops.vehicle.PlaneType;
import net.fabricmc.fabric.api.itemgroup.v1.FabricItemGroup;
import net.minecraft.block.Block;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.EquippableComponent;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.item.BlockItem;
import net.minecraft.item.Item;
import net.minecraft.item.ItemGroup;
import net.minecraft.item.ItemStack;
import net.minecraft.item.TallBlockItem;
import net.minecraft.item.equipment.EquipmentAsset;
import net.minecraft.item.equipment.EquipmentAssetKeys;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.text.Text;
import net.minecraft.util.Rarity;

import java.util.function.Function;

public final class ModItems {
    public static final Item LAPTOP = blockItem("laptop", ModBlocks.LAPTOP, Rarity.UNCOMMON);
    public static final Item LAUNCH_PAD = register("launch_pad", LaunchPadItem::new,
            new Item.Settings().maxCount(1).rarity(Rarity.UNCOMMON));
    public static final Item SIGNAL_LINKER = register("signal_linker", SignalLinkerItem::new,
            new Item.Settings().maxCount(1));
    /** Worn like a helmet layer: lenses over the eyes and a strap around the head (0.4). */
    public static final RegistryKey<EquipmentAsset> GOGGLES_ASSET = RegistryKey.of(EquipmentAssetKeys.REGISTRY_KEY, BallisticOps.id("signal_goggles"));
    public static final Item SIGNAL_GOGGLES = register("signal_goggles", Item::new,
            new Item.Settings().maxCount(1)
                    .component(DataComponentTypes.EQUIPPABLE, EquippableComponent.builder(EquipmentSlot.HEAD).model(GOGGLES_ASSET).build()));

    public static final Item ASSEMBLY_TABLE = blockItem("assembly_table", ModBlocks.ASSEMBLY_TABLE, Rarity.UNCOMMON);
    public static final Item RADAR_MK1 = blockItem("radar_mk1", ModBlocks.RADAR_MK1, Rarity.COMMON);
    public static final Item RADAR_MK2 = blockItem("radar_mk2", ModBlocks.RADAR_MK2, Rarity.COMMON);
    public static final Item RADAR_MK3 = blockItem("radar_mk3", ModBlocks.RADAR_MK3, Rarity.UNCOMMON);
    public static final Item RADAR_MK4 = blockItem("radar_mk4", ModBlocks.RADAR_MK4, Rarity.RARE);
    public static final Item RADAR_MK5 = blockItem("radar_mk5", ModBlocks.RADAR_MK5, Rarity.EPIC);
    public static final Item SIREN = blockItem("siren", ModBlocks.SIREN, Rarity.COMMON);
    public static final Item INTERCEPTOR_LAUNCHER = blockItem("interceptor_launcher", ModBlocks.INTERCEPTOR_LAUNCHER, Rarity.RARE);
    public static final Item REINFORCED_CONCRETE = blockItem("reinforced_concrete", ModBlocks.REINFORCED_CONCRETE, Rarity.COMMON);

    public static final Item CIRCUIT_BOARD = register("circuit_board", Item::new, new Item.Settings());
    public static final Item GUIDANCE_CHIP = register("guidance_chip", Item::new, new Item.Settings().rarity(Rarity.UNCOMMON));
    public static final Item ROCKET_ENGINE = register("rocket_engine", Item::new, new Item.Settings().maxCount(16));
    public static final Item AIRFRAME_SMALL = register("airframe_small", Item::new, new Item.Settings().maxCount(16));
    public static final Item AIRFRAME_MEDIUM = register("airframe_medium", Item::new, new Item.Settings().maxCount(16).rarity(Rarity.UNCOMMON));
    public static final Item AIRFRAME_LARGE = register("airframe_large", Item::new, new Item.Settings().maxCount(4).rarity(Rarity.RARE));
    public static final Item LIGHT_WARHEAD = register("light_warhead", Item::new, new Item.Settings().maxCount(16));
    public static final Item CLUSTER_WARHEAD = register("cluster_warhead", Item::new, new Item.Settings().maxCount(16));
    public static final Item HEAVY_WARHEAD = register("heavy_warhead", Item::new,
            new Item.Settings().maxCount(16).rarity(Rarity.UNCOMMON));
    public static final Item PENETRATOR_WARHEAD = register("penetrator_warhead", Item::new,
            new Item.Settings().maxCount(16).rarity(Rarity.UNCOMMON));
    public static final Item NAPALM_WARHEAD = register("napalm_warhead", Item::new,
            new Item.Settings().maxCount(16).rarity(Rarity.UNCOMMON));
    public static final Item TITAN_WARHEAD = register("titan_warhead", Item::new,
            new Item.Settings().maxCount(1).rarity(Rarity.RARE));
    public static final Item INTERCEPTOR = register("interceptor", Item::new,
            new Item.Settings().maxCount(16).rarity(Rarity.UNCOMMON));
    public static final Item CRUISE_WARHEAD = register("cruise_warhead", Item::new,
            new Item.Settings().maxCount(16).rarity(Rarity.UNCOMMON));
    // 0.4 warheads
    public static final Item TACTICAL_WARHEAD = register("tactical_warhead", Item::new,
            new Item.Settings().maxCount(16).rarity(Rarity.UNCOMMON));
    public static final Item STRATEGIC_WARHEAD = register("strategic_warhead", Item::new,
            new Item.Settings().maxCount(16).rarity(Rarity.EPIC));
    public static final Item FUEL_AIR_WARHEAD = register("fuel_air_warhead", Item::new,
            new Item.Settings().maxCount(16).rarity(Rarity.RARE));
    public static final Item RAMJET_WARHEAD = register("ramjet_warhead", Item::new,
            new Item.Settings().maxCount(16).rarity(Rarity.RARE));

    // Material chain
    public static final Item PROPELLANT_MIX = register("propellant_mix", Item::new, new Item.Settings());
    public static final Item PROPELLANT_GRAIN = register("propellant_grain", Item::new, new Item.Settings());
    public static final Item FUEL_CANISTER = register("fuel_canister", Item::new, new Item.Settings().maxCount(16));
    public static final Item EXPLOSIVE_COMPOUND = register("explosive_compound", Item::new, new Item.Settings());
    public static final Item HE_CHARGE = register("he_charge", Item::new, new Item.Settings().rarity(Rarity.UNCOMMON));
    public static final Item SILICON_WAFER = register("silicon_wafer", Item::new, new Item.Settings());

    public static final Item FUEL_TANK = blockItem("fuel_tank", ModBlocks.FUEL_TANK, Rarity.COMMON);
    public static final Item RADAR_JAMMER = blockItem("radar_jammer", ModBlocks.RADAR_JAMMER, Rarity.RARE);
    public static final Item SILO_HATCH = blockItem("silo_hatch", ModBlocks.SILO_HATCH, Rarity.UNCOMMON);
    // 0.6 blast hatches
    public static final Item BLAST_HATCH_1 = hatch(1, Rarity.COMMON);
    public static final Item BLAST_HATCH_2 = hatch(2, Rarity.UNCOMMON);
    public static final Item BLAST_HATCH_3 = hatch(3, Rarity.UNCOMMON);
    public static final Item BLAST_HATCH_4 = hatch(4, Rarity.RARE);
    public static final Item BLAST_HATCH_5 = hatch(5, Rarity.RARE);

    private static Item hatch(int n, Rarity rarity) {
        return register("blast_hatch_" + n, s -> new com.ballisticops.item.BlastHatchItem(n, s), new Item.Settings().rarity(rarity));
    }
    public static final Item BLAST_DOOR = register("blast_door", s -> new TallBlockItem(ModBlocks.BLAST_DOOR, s),
            new Item.Settings().useBlockPrefixedTranslationKey().rarity(Rarity.UNCOMMON));
    public static final Item CHARRED_LOG = blockItem("charred_log", ModBlocks.CHARRED_LOG, Rarity.COMMON);

    public static final Item MISSILE_STRIKER = missile("missile_striker", MissileTier.STRIKER, Rarity.UNCOMMON);
    public static final Item MISSILE_TEMPEST = missile("missile_tempest", MissileTier.TEMPEST, Rarity.RARE);
    public static final Item MISSILE_TITAN = missile("missile_titan", MissileTier.TITAN, Rarity.EPIC);
    public static final Item MISSILE_CLUSTER = missile("missile_cluster", MissileTier.CLUSTER, Rarity.UNCOMMON);
    public static final Item MISSILE_PERFORATOR = missile("missile_perforator", MissileTier.PERFORATOR, Rarity.RARE);
    public static final Item MISSILE_NAPALM = missile("missile_napalm", MissileTier.NAPALM, Rarity.RARE);
    public static final Item MISSILE_CRUISE = missile("missile_cruise", MissileTier.CRUISE, Rarity.RARE);
    public static final Item LAUNCHER_TRUCK = register("launcher_truck", com.ballisticops.item.LauncherTruckItem::new,
            new Item.Settings().maxCount(1).rarity(Rarity.RARE));
    public static final Item MISSILE_TACTICAL = missile("missile_tactical", MissileTier.TACTICAL, Rarity.RARE);
    public static final Item MISSILE_ICBM = missile("missile_icbm", MissileTier.ICBM, Rarity.EPIC);
    public static final Item MISSILE_THERMOBARIC = missile("missile_thermobaric", MissileTier.THERMOBARIC, Rarity.RARE);
    public static final Item MISSILE_SUPERSONIC = missile("missile_supersonic", MissileTier.SUPERSONIC, Rarity.EPIC);

    public static final Item SCORCHED_STONE = blockItem("scorched_stone", ModBlocks.SCORCHED_STONE, Rarity.COMMON);
    public static final Item SCORCHED_DIRT = blockItem("scorched_dirt", ModBlocks.SCORCHED_DIRT, Rarity.COMMON);
    public static final Item ASH_LAYER = blockItem("ash_layer", ModBlocks.ASH_LAYER, Rarity.COMMON);

    // 0.5 air war
    public static final Item PLANE_DIVE = plane("plane_dive", PlaneType.DIVE, Rarity.RARE);
    public static final Item PLANE_MEDIUM = plane("plane_medium", PlaneType.MEDIUM, Rarity.RARE);
    public static final Item PLANE_HEAVY = plane("plane_heavy", PlaneType.HEAVY, Rarity.EPIC);
    // 0.6 fighters
    public static final Item PLANE_FIGHTER_LIGHT = plane("plane_fighter_light", PlaneType.FIGHTER_LIGHT, Rarity.RARE);
    public static final Item PLANE_FIGHTER_MID = plane("plane_fighter_mid", PlaneType.FIGHTER_MID, Rarity.RARE);
    public static final Item PLANE_FIGHTER_HEAVY = plane("plane_fighter_heavy", PlaneType.FIGHTER_HEAVY, Rarity.EPIC);
    public static final Item BOMB_250 = bomb("bomb_250", BombType.GP250, Rarity.COMMON, 16);
    public static final Item BOMB_500 = bomb("bomb_500", BombType.GP500, Rarity.UNCOMMON, 16);
    public static final Item BOMB_INCENDIARY = bomb("bomb_incendiary", BombType.INCENDIARY, Rarity.UNCOMMON, 16);
    public static final Item BOMB_TALLBOY = bomb("bomb_tallboy", BombType.TALLBOY, Rarity.RARE, 1);
    public static final Item BOMB_GRANDSLAM = bomb("bomb_grandslam", BombType.GRAND_SLAM, Rarity.EPIC, 1);
    public static final Item BOMB_MOAB = bomb("bomb_moab", BombType.MOAB, Rarity.EPIC, 1);
    public static final Item FLAK = blockItem("flak", ModBlocks.FLAK, Rarity.RARE);
    // 0.6 radio
    public static final Item RADIO = register("radio", com.ballisticops.item.RadioItem::new, new Item.Settings().maxCount(1).rarity(Rarity.UNCOMMON));

    public static final RegistryKey<ItemGroup> GROUP = RegistryKey.of(RegistryKeys.ITEM_GROUP, BallisticOps.id("main"));

    private ModItems() {
    }

    public static Item missileFor(MissileTier tier) {
        return switch (tier) {
            case STRIKER -> MISSILE_STRIKER;
            case TEMPEST -> MISSILE_TEMPEST;
            case TITAN -> MISSILE_TITAN;
            case CLUSTER -> MISSILE_CLUSTER;
            case PERFORATOR -> MISSILE_PERFORATOR;
            case NAPALM -> MISSILE_NAPALM;
            case CRUISE -> MISSILE_CRUISE;
            case TACTICAL -> MISSILE_TACTICAL;
            case ICBM -> MISSILE_ICBM;
            case THERMOBARIC -> MISSILE_THERMOBARIC;
            case SUPERSONIC -> MISSILE_SUPERSONIC;
        };
    }

    public static Item planeFor(PlaneType type) {
        return switch (type) {
            case DIVE -> PLANE_DIVE;
            case MEDIUM -> PLANE_MEDIUM;
            case HEAVY -> PLANE_HEAVY;
            case FIGHTER_LIGHT -> PLANE_FIGHTER_LIGHT;
            case FIGHTER_MID -> PLANE_FIGHTER_MID;
            case FIGHTER_HEAVY -> PLANE_FIGHTER_HEAVY;
        };
    }

    public static Item bombFor(BombType type) {
        return switch (type) {
            case GP250 -> BOMB_250;
            case GP500 -> BOMB_500;
            case INCENDIARY -> BOMB_INCENDIARY;
            case TALLBOY -> BOMB_TALLBOY;
            case GRAND_SLAM -> BOMB_GRANDSLAM;
            case MOAB -> BOMB_MOAB;
        };
    }

    private static Item plane(String name, PlaneType type, Rarity rarity) {
        return register(name, s -> new com.ballisticops.item.PlaneItem(s, type), new Item.Settings().maxCount(1).rarity(rarity));
    }

    private static Item bomb(String name, BombType type, Rarity rarity, int stack) {
        return register(name, s -> new com.ballisticops.item.BombItem(s, type), new Item.Settings().maxCount(stack).rarity(rarity));
    }

    private static Item missile(String name, MissileTier tier, Rarity rarity) {
        return register(name, s -> new MissileItem(s, tier), new Item.Settings().maxCount(1).rarity(rarity));
    }

    private static Item register(String name, Function<Item.Settings, Item> factory, Item.Settings settings) {
        RegistryKey<Item> key = RegistryKey.of(RegistryKeys.ITEM, BallisticOps.id(name));
        return Registry.register(Registries.ITEM, key, factory.apply(settings.registryKey(key)));
    }

    private static Item blockItem(String name, Block block, Rarity rarity) {
        return register(name, s -> new BlockItem(block, s), new Item.Settings().useBlockPrefixedTranslationKey().rarity(rarity));
    }

    public static void init() {
        Registry.register(Registries.ITEM_GROUP, GROUP, FabricItemGroup.builder()
                .icon(() -> new ItemStack(MISSILE_TITAN))
                .displayName(Text.translatable("itemGroup.ballisticops.main"))
                .entries((context, entries) -> {
                    // 1) Command & launch
                    entries.add(LAPTOP);
                    entries.add(LAUNCH_PAD);
                    entries.add(LAUNCHER_TRUCK);
                    entries.add(FUEL_TANK);
                    entries.add(BLAST_HATCH_1);
                    entries.add(BLAST_HATCH_2);
                    entries.add(BLAST_HATCH_3);
                    entries.add(BLAST_HATCH_4);
                    entries.add(BLAST_HATCH_5);
                    entries.add(ASSEMBLY_TABLE);
                    entries.add(SIGNAL_LINKER);
                    entries.add(SIGNAL_GOGGLES);
                    // 2) Ballistic missiles by strength
                    entries.add(MISSILE_STRIKER);
                    entries.add(MISSILE_TEMPEST);
                    entries.add(MISSILE_TITAN);
                    entries.add(MISSILE_TACTICAL);
                    entries.add(MISSILE_ICBM);
                    // 3) Special missiles
                    entries.add(MISSILE_CRUISE);
                    entries.add(MISSILE_CLUSTER);
                    entries.add(MISSILE_PERFORATOR);
                    entries.add(MISSILE_NAPALM);
                    entries.add(MISSILE_THERMOBARIC);
                    entries.add(MISSILE_SUPERSONIC);
                    // 3b) Air war
                    entries.add(PLANE_DIVE);
                    entries.add(PLANE_MEDIUM);
                    entries.add(PLANE_HEAVY);
                    entries.add(PLANE_FIGHTER_LIGHT);
                    entries.add(PLANE_FIGHTER_MID);
                    entries.add(PLANE_FIGHTER_HEAVY);
                    entries.add(BOMB_250);
                    entries.add(BOMB_500);
                    entries.add(BOMB_INCENDIARY);
                    entries.add(BOMB_TALLBOY);
                    entries.add(BOMB_GRANDSLAM);
                    entries.add(BOMB_MOAB);
                    entries.add(FLAK);
                    // 4) Defense
                    entries.add(RADAR_MK1);
                    entries.add(RADAR_MK2);
                    entries.add(RADAR_MK3);
                    entries.add(RADAR_MK4);
                    entries.add(RADAR_MK5);
                    entries.add(RADAR_JAMMER);
                    entries.add(SIREN);
                    entries.add(RADIO);
                    entries.add(INTERCEPTOR_LAUNCHER);
                    entries.add(INTERCEPTOR);
                    entries.add(REINFORCED_CONCRETE);
                    entries.add(BLAST_DOOR);
                    // 5) Warheads
                    entries.add(LIGHT_WARHEAD);
                    entries.add(HEAVY_WARHEAD);
                    entries.add(TITAN_WARHEAD);
                    entries.add(CRUISE_WARHEAD);
                    entries.add(CLUSTER_WARHEAD);
                    entries.add(PENETRATOR_WARHEAD);
                    entries.add(NAPALM_WARHEAD);
                    entries.add(TACTICAL_WARHEAD);
                    entries.add(STRATEGIC_WARHEAD);
                    entries.add(FUEL_AIR_WARHEAD);
                    entries.add(RAMJET_WARHEAD);
                    // 6) Missile parts
                    entries.add(AIRFRAME_SMALL);
                    entries.add(AIRFRAME_MEDIUM);
                    entries.add(AIRFRAME_LARGE);
                    entries.add(ROCKET_ENGINE);
                    entries.add(GUIDANCE_CHIP);
                    entries.add(CIRCUIT_BOARD);
                    // 7) Materials
                    entries.add(PROPELLANT_MIX);
                    entries.add(PROPELLANT_GRAIN);
                    entries.add(FUEL_CANISTER);
                    entries.add(EXPLOSIVE_COMPOUND);
                    entries.add(HE_CHARGE);
                    entries.add(SILICON_WAFER);
                    // 8) Aftermath
                    entries.add(SCORCHED_STONE);
                    entries.add(SCORCHED_DIRT);
                    entries.add(CHARRED_LOG);
                    entries.add(ASH_LAYER);
                })
                .build());
    }
}
