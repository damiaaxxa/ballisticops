package com.ballisticops.registry;

import com.ballisticops.BallisticOps;
import com.ballisticops.block.AssemblyTableBlock;
import com.ballisticops.block.DefenseBlock;
import com.ballisticops.block.FuelTankBlock;
import com.ballisticops.block.JammerBlock;
import com.ballisticops.block.HotScorchedBlock;
import com.ballisticops.block.LaptopBlock;
import com.ballisticops.block.LaunchPadCoreBlock;
import com.ballisticops.block.LaunchPadFrameBlock;
import com.ballisticops.block.MissileSegmentBlock;
import com.ballisticops.block.RadarBlock;
import com.ballisticops.block.SirenBlock;
import net.minecraft.block.AbstractBlock;
import net.minecraft.block.Block;
import net.minecraft.block.BlockSetType;
import net.minecraft.block.CarpetBlock;
import net.minecraft.block.DoorBlock;
import net.minecraft.block.MapColor;
import net.minecraft.block.PillarBlock;
import net.minecraft.block.TrapdoorBlock;
import net.minecraft.block.piston.PistonBehavior;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.sound.BlockSoundGroup;

import java.util.function.Function;

public final class ModBlocks {
    public static final Block LAPTOP = register("laptop", LaptopBlock::new,
            AbstractBlock.Settings.create().mapColor(MapColor.GRAY).strength(1.5f, 6.0f)
                    .sounds(BlockSoundGroup.METAL).nonOpaque());

    public static final Block LAUNCH_PAD_FRAME = register("launch_pad_frame", LaunchPadFrameBlock::new,
            AbstractBlock.Settings.create().mapColor(MapColor.IRON_GRAY).strength(5.0f, 1200.0f)
                    .sounds(BlockSoundGroup.METAL).nonOpaque().dropsNothing());

    public static final Block LAUNCH_PAD_CORE = register("launch_pad_core", LaunchPadCoreBlock::new,
            AbstractBlock.Settings.create().mapColor(MapColor.IRON_GRAY).strength(5.0f, 1200.0f)
                    .sounds(BlockSoundGroup.METAL).nonOpaque().dropsNothing());

    public static final Block MISSILE_SEGMENT = register("missile_segment", MissileSegmentBlock::new,
            AbstractBlock.Settings.create().mapColor(MapColor.WHITE).strength(3.0f, 50.0f)
                    .sounds(BlockSoundGroup.METAL).nonOpaque().dropsNothing());
    /** Model holder for the launcher truck renderer (never placed in the world). */
    public static final Block TRUCK_PART = register("truck_part", com.ballisticops.block.TruckPartBlock::new,
            AbstractBlock.Settings.create().mapColor(MapColor.DARK_GREEN).strength(3.0f, 50.0f)
                    .sounds(BlockSoundGroup.METAL).nonOpaque().noCollision().dropsNothing());

    public static final Block SCORCHED_STONE = register("scorched_stone", Block::new,
            AbstractBlock.Settings.create().mapColor(MapColor.BLACK).strength(1.8f, 6.0f)
                    .requiresTool().sounds(BlockSoundGroup.STONE));

    public static final Block SCORCHED_DIRT = register("scorched_dirt", Block::new,
            AbstractBlock.Settings.create().mapColor(MapColor.BROWN).strength(0.6f)
                    .sounds(BlockSoundGroup.GRAVEL));

    public static final Block HOT_SCORCHED_STONE = register("hot_scorched_stone",
            s -> new HotScorchedBlock(s, () -> ModBlocks.SCORCHED_STONE),
            AbstractBlock.Settings.create().mapColor(MapColor.ORANGE).strength(1.8f, 6.0f)
                    .requiresTool().sounds(BlockSoundGroup.STONE).luminance(state -> 6));

    public static final Block HOT_SCORCHED_DIRT = register("hot_scorched_dirt",
            s -> new HotScorchedBlock(s, () -> ModBlocks.SCORCHED_DIRT),
            AbstractBlock.Settings.create().mapColor(MapColor.ORANGE).strength(0.6f)
                    .sounds(BlockSoundGroup.GRAVEL).luminance(state -> 5));

    public static final Block ASH_LAYER = register("ash_layer", CarpetBlock::new,
            AbstractBlock.Settings.create().mapColor(MapColor.GRAY).strength(0.1f)
                    .sounds(BlockSoundGroup.SAND).replaceable());

    public static final Block REINFORCED_CONCRETE = register("reinforced_concrete", Block::new,
            AbstractBlock.Settings.create().mapColor(MapColor.STONE_GRAY).strength(5.0f, 18.0f)
                    .requiresTool().sounds(BlockSoundGroup.STONE));

    public static final Block ASSEMBLY_TABLE = register("assembly_table", AssemblyTableBlock::new,
            AbstractBlock.Settings.create().mapColor(MapColor.IRON_GRAY).strength(3.5f, 6.0f)
                    .sounds(BlockSoundGroup.METAL).nonOpaque());

    public static final Block RADAR_MK1 = register("radar_mk1", s -> new RadarBlock(s, 1), radarSettings());
    public static final Block RADAR_MK2 = register("radar_mk2", s -> new RadarBlock(s, 2), radarSettings());
    public static final Block RADAR_MK3 = register("radar_mk3", s -> new RadarBlock(s, 3), radarSettings());
    public static final Block RADAR_MK4 = register("radar_mk4", s -> new RadarBlock(s, 4), radarSettings());
    public static final Block RADAR_MK5 = register("radar_mk5", s -> new RadarBlock(s, 5), radarSettings());

    public static final Block SIREN = register("siren", SirenBlock::new,
            AbstractBlock.Settings.create().mapColor(MapColor.RED).strength(3.0f, 6.0f)
                    .sounds(BlockSoundGroup.METAL).nonOpaque()
                    .luminance(state -> state.get(SirenBlock.ACTIVE) ? 13 : 0));

    public static final Block INTERCEPTOR_LAUNCHER = register("interceptor_launcher", DefenseBlock::new,
            AbstractBlock.Settings.create().mapColor(MapColor.IRON_GRAY).strength(5.0f, 12.0f)
                    .sounds(BlockSoundGroup.METAL).nonOpaque());

    public static final Block FUEL_TANK = register("fuel_tank", FuelTankBlock::new,
            AbstractBlock.Settings.create().mapColor(MapColor.RED).strength(4.0f, 8.0f)
                    .sounds(BlockSoundGroup.METAL).nonOpaque());

    public static final Block RADAR_JAMMER = register("radar_jammer", JammerBlock::new,
            AbstractBlock.Settings.create().mapColor(MapColor.IRON_GRAY).strength(3.5f, 6.0f)
                    .sounds(BlockSoundGroup.METAL).nonOpaque()
                    .luminance(state -> state.get(JammerBlock.ACTIVE) ? 7 : 0));

    public static final Block SILO_HATCH = register("silo_hatch", s -> new TrapdoorBlock(BlockSetType.IRON, s),
            AbstractBlock.Settings.create().mapColor(MapColor.IRON_GRAY).strength(8.0f, 1200.0f)
                    .requiresTool().sounds(BlockSoundGroup.METAL).nonOpaque().pistonBehavior(PistonBehavior.BLOCK));

    // 0.6 blast hatches (1x1 to 5x5): one core block per size, invisible part blocks for the rest of the square
    public static final Block BLAST_HATCH_1 = hatch(1);
    public static final Block BLAST_HATCH_2 = hatch(2);
    public static final Block BLAST_HATCH_3 = hatch(3);
    public static final Block BLAST_HATCH_4 = hatch(4);
    public static final Block BLAST_HATCH_5 = hatch(5);
    public static final Block BLAST_HATCH_PART = register("blast_hatch_part", com.ballisticops.block.BlastHatchPartBlock::new,
            AbstractBlock.Settings.create().mapColor(MapColor.IRON_GRAY).strength(8.0f, 1200.0f).requiresTool()
                    .sounds(BlockSoundGroup.METAL).nonOpaque().pistonBehavior(PistonBehavior.BLOCK).dropsNothing());

    private static Block hatch(int n) {
        return register("blast_hatch_" + n, s -> new com.ballisticops.block.BlastHatchBlock(n, s),
                AbstractBlock.Settings.create().mapColor(MapColor.IRON_GRAY).strength(8.0f, 1200.0f).requiresTool()
                        .sounds(BlockSoundGroup.METAL).nonOpaque().pistonBehavior(PistonBehavior.BLOCK).dropsNothing());
    }

    public static final Block BLAST_DOOR = register("blast_door", s -> new DoorBlock(BlockSetType.IRON, s),
            AbstractBlock.Settings.create().mapColor(MapColor.IRON_GRAY).strength(10.0f, 1200.0f)
                    .requiresTool().sounds(BlockSoundGroup.METAL).nonOpaque().pistonBehavior(PistonBehavior.BLOCK));

    public static final Block CHARRED_LOG = register("charred_log", PillarBlock::new,
            AbstractBlock.Settings.create().mapColor(MapColor.BLACK).strength(1.5f)
                    .sounds(BlockSoundGroup.WOOD));

    public static final Block FLAK = register("flak", com.ballisticops.block.FlakBlock::new,
            AbstractBlock.Settings.create().mapColor(MapColor.IRON_GRAY).strength(5.0f, 12.0f)
                    .sounds(BlockSoundGroup.METAL).nonOpaque());

    private ModBlocks() {
    }

    private static AbstractBlock.Settings radarSettings() {
        return AbstractBlock.Settings.create().mapColor(MapColor.IRON_GRAY).strength(3.5f, 6.0f)
                .sounds(BlockSoundGroup.METAL).nonOpaque();
    }

    private static Block register(String name, Function<AbstractBlock.Settings, Block> factory, AbstractBlock.Settings settings) {
        RegistryKey<Block> key = RegistryKey.of(RegistryKeys.BLOCK, BallisticOps.id(name));
        Block block = factory.apply(settings.registryKey(key));
        return Registry.register(Registries.BLOCK, key, block);
    }

    public static void init() {
    }
}
