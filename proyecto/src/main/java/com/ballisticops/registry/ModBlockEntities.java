package com.ballisticops.registry;

import com.ballisticops.BallisticOps;
import com.ballisticops.block.DefenseBlockEntity;
import com.ballisticops.block.FuelTankBlockEntity;
import com.ballisticops.block.JammerBlockEntity;
import com.ballisticops.block.LaptopBlockEntity;
import com.ballisticops.block.LaunchPadBlockEntity;
import com.ballisticops.block.RadarBlockEntity;
import com.ballisticops.block.SirenBlockEntity;
import net.fabricmc.fabric.api.object.builder.v1.block.entity.FabricBlockEntityTypeBuilder;
import net.minecraft.block.entity.BlockEntityType;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;

public final class ModBlockEntities {
    public static final BlockEntityType<LaptopBlockEntity> LAPTOP = Registry.register(Registries.BLOCK_ENTITY_TYPE,
            BallisticOps.id("laptop"),
            FabricBlockEntityTypeBuilder.create(LaptopBlockEntity::new, ModBlocks.LAPTOP).build());

    public static final BlockEntityType<LaunchPadBlockEntity> LAUNCH_PAD = Registry.register(Registries.BLOCK_ENTITY_TYPE,
            BallisticOps.id("launch_pad"),
            FabricBlockEntityTypeBuilder.create(LaunchPadBlockEntity::new, ModBlocks.LAUNCH_PAD_CORE).build());

    public static final BlockEntityType<RadarBlockEntity> RADAR = Registry.register(Registries.BLOCK_ENTITY_TYPE,
            BallisticOps.id("radar"),
            FabricBlockEntityTypeBuilder.create(RadarBlockEntity::new, ModBlocks.RADAR_MK1, ModBlocks.RADAR_MK2,
                    ModBlocks.RADAR_MK3, ModBlocks.RADAR_MK4, ModBlocks.RADAR_MK5).build());

    public static final BlockEntityType<SirenBlockEntity> SIREN = Registry.register(Registries.BLOCK_ENTITY_TYPE,
            BallisticOps.id("siren"),
            FabricBlockEntityTypeBuilder.create(SirenBlockEntity::new, ModBlocks.SIREN).build());

    public static final BlockEntityType<com.ballisticops.block.BlastHatchBlockEntity> BLAST_HATCH = Registry.register(Registries.BLOCK_ENTITY_TYPE,
            BallisticOps.id("blast_hatch"),
            FabricBlockEntityTypeBuilder.create(com.ballisticops.block.BlastHatchBlockEntity::new, ModBlocks.BLAST_HATCH_1, ModBlocks.BLAST_HATCH_2,
                    ModBlocks.BLAST_HATCH_3, ModBlocks.BLAST_HATCH_4, ModBlocks.BLAST_HATCH_5).build());

    public static final BlockEntityType<com.ballisticops.block.AssemblyTableBlockEntity> ASSEMBLY_TABLE = Registry.register(
            Registries.BLOCK_ENTITY_TYPE, BallisticOps.id("assembly_table"),
            FabricBlockEntityTypeBuilder.create(com.ballisticops.block.AssemblyTableBlockEntity::new, ModBlocks.ASSEMBLY_TABLE).build());

    public static final BlockEntityType<DefenseBlockEntity> DEFENSE = Registry.register(Registries.BLOCK_ENTITY_TYPE,
            BallisticOps.id("interceptor_launcher"),
            FabricBlockEntityTypeBuilder.create(DefenseBlockEntity::new, ModBlocks.INTERCEPTOR_LAUNCHER).build());

    public static final BlockEntityType<com.ballisticops.block.FlakBlockEntity> FLAK = Registry.register(Registries.BLOCK_ENTITY_TYPE,
            BallisticOps.id("flak"),
            FabricBlockEntityTypeBuilder.create(com.ballisticops.block.FlakBlockEntity::new, ModBlocks.FLAK).build());

    public static final BlockEntityType<FuelTankBlockEntity> FUEL_TANK = Registry.register(Registries.BLOCK_ENTITY_TYPE,
            BallisticOps.id("fuel_tank"),
            FabricBlockEntityTypeBuilder.create(FuelTankBlockEntity::new, ModBlocks.FUEL_TANK).build());

    public static final BlockEntityType<JammerBlockEntity> JAMMER = Registry.register(Registries.BLOCK_ENTITY_TYPE,
            BallisticOps.id("radar_jammer"),
            FabricBlockEntityTypeBuilder.create(JammerBlockEntity::new, ModBlocks.RADAR_JAMMER).build());

    private ModBlockEntities() {
    }

    public static void init() {
    }
}
