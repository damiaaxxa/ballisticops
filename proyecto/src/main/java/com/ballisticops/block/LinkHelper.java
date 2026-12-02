package com.ballisticops.block;

import com.ballisticops.registry.ModBlocks;
import com.ballisticops.registry.ModComponents;
import com.ballisticops.registry.ModSounds;
import com.ballisticops.util.Fx;
import net.minecraft.block.BlockState;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

/**
 * Signal Linker logic. Click one device, then another. Valid links:
 * Launch Pad - Laptop, Radar - Laptop, Radar - Siren, Radar - Interceptor Launcher.
 */
public final class LinkHelper {
    public enum Kind {
        PAD("Launch Pad", "now right-click a Laptop"),
        LAPTOP("Laptop", "now right-click a Launch Pad or a Radar"),
        RADAR("Radar", "now right-click a Laptop, a Siren or an Interceptor Launcher"),
        SIREN("Siren", "now right-click a Radar"),
        DEFENSE("Interceptor Launcher", "now right-click a Radar"),
        NONE("?", "");

        final String label;
        final String hint;

        Kind(String label, String hint) {
            this.label = label;
            this.hint = hint;
        }
    }

    private LinkHelper() {
    }

    public static BlockPos normalize(World world, BlockPos pos) {
        BlockState s = world.getBlockState(pos);
        if (s.isOf(ModBlocks.LAUNCH_PAD_FRAME)) return LaunchPadFrameBlock.corePos(pos, s);
        if (s.isOf(ModBlocks.MISSILE_SEGMENT)) return pos.down(s.get(MissileSegmentBlock.SEG) + 1);
        return pos.toImmutable();
    }

    public static Kind kindAt(World world, BlockPos pos) {
        BlockEntity be = world.getBlockEntity(pos);
        if (be instanceof LaunchPadBlockEntity) return Kind.PAD;
        if (be instanceof LaptopBlockEntity) return Kind.LAPTOP;
        if (be instanceof RadarBlockEntity) return Kind.RADAR;
        if (be instanceof SirenBlockEntity) return Kind.SIREN;
        if (be instanceof DefenseBlockEntity) return Kind.DEFENSE;
        return Kind.NONE;
    }

    public static ActionResult use(World world, BlockPos clicked, PlayerEntity player, ItemStack stack) {
        BlockPos pos = normalize(world, clicked);
        Kind kind = kindAt(world, pos);
        if (kind == Kind.NONE) return ActionResult.PASS;
        if (!(world instanceof ServerWorld sw)) return ActionResult.SUCCESS;

        BlockPos src = stack.get(ModComponents.LINK_SOURCE);
        Kind srcKind = src == null ? Kind.NONE : kindAt(sw, src);
        if (src == null || src.equals(pos) || srcKind == Kind.NONE) {
            stack.set(ModComponents.LINK_SOURCE, pos);
            Fx.actionBar(player, Text.literal(kind.label + " selected - " + kind.hint).formatted(Formatting.AQUA));
            Fx.soundAround(sw, Vec3d.ofCenter(pos), ModSounds.LINK_BEEP, 16, 0.8f, 1.0f);
            return ActionResult.SUCCESS;
        }
        stack.remove(ModComponents.LINK_SOURCE);
        link(sw, src, srcKind, pos, kind, player);
        return ActionResult.SUCCESS;
    }

    private static boolean pair(Kind a, Kind b, Kind x, Kind y) {
        return (a == x && b == y) || (a == y && b == x);
    }

    private static void link(ServerWorld w, BlockPos aPos, Kind a, BlockPos bPos, Kind b, PlayerEntity player) {
        Text msg;
        BlockPos beepAt = bPos;
        if (pair(a, b, Kind.PAD, Kind.LAPTOP)) {
            BlockPos laptopPos = a == Kind.LAPTOP ? aPos : bPos;
            BlockPos padPos = a == Kind.PAD ? aPos : bPos;
            LaptopBlockEntity laptop = (LaptopBlockEntity) w.getBlockEntity(laptopPos);
            msg = result(laptop.addLink(padPos), "LAUNCH PAD", LaptopBlockEntity.MAX_LINKS);
        } else if (pair(a, b, Kind.RADAR, Kind.LAPTOP)) {
            BlockPos laptopPos = a == Kind.LAPTOP ? aPos : bPos;
            BlockPos radarPos = a == Kind.RADAR ? aPos : bPos;
            LaptopBlockEntity laptop = (LaptopBlockEntity) w.getBlockEntity(laptopPos);
            msg = result(laptop.addRadar(radarPos), "RADAR", LaptopBlockEntity.MAX_RADARS);
        } else if (pair(a, b, Kind.RADAR, Kind.SIREN)) {
            BlockPos radarPos = a == Kind.RADAR ? aPos : bPos;
            BlockPos sirenPos = a == Kind.SIREN ? aPos : bPos;
            RadarBlockEntity radar = (RadarBlockEntity) w.getBlockEntity(radarPos);
            msg = result(radar.addSiren(sirenPos), "SIREN", RadarBlockEntity.MAX_DEVICES);
        } else if (pair(a, b, Kind.RADAR, Kind.DEFENSE)) {
            BlockPos radarPos = a == Kind.RADAR ? aPos : bPos;
            BlockPos defPos = a == Kind.DEFENSE ? aPos : bPos;
            RadarBlockEntity radar = (RadarBlockEntity) w.getBlockEntity(radarPos);
            DefenseBlockEntity def = (DefenseBlockEntity) w.getBlockEntity(defPos);
            int r = radar.addDefense(defPos);
            if (r >= 0) def.addRadar(radarPos);
            msg = result(r, "INTERCEPTOR LAUNCHER", RadarBlockEntity.MAX_DEVICES);
        } else {
            msg = Text.literal("A " + a.label + " can't be linked to a " + b.label).formatted(Formatting.RED);
        }
        Fx.actionBar(player, msg);
        Fx.soundAround(w, Vec3d.ofCenter(beepAt), ModSounds.LINK_BEEP, 16, 1.0f, 1.4f);
    }

    private static Text result(int r, String name, int max) {
        if (r == -1) return Text.literal("Already linked").formatted(Formatting.YELLOW);
        if (r == -2) return Text.literal("Limit reached (" + max + ")").formatted(Formatting.RED);
        return Text.literal("Signal link established: " + name + " " + (r + 1)).formatted(Formatting.GREEN);
    }
}
