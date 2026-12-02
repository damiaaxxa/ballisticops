package com.ballisticops.item;

import com.ballisticops.registry.ModEntities;
import com.ballisticops.util.Fx;
import com.ballisticops.vehicle.PlaneEntity;
import com.ballisticops.vehicle.PlaneType;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemUsageContext;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;

/** Places a bomber on the ground, facing the way the player looks. */
public class PlaneItem extends Item {
    public final PlaneType type;

    public PlaneItem(Settings settings, PlaneType type) {
        super(settings);
        this.type = type;
    }

    @Override
    public ActionResult useOnBlock(ItemUsageContext context) {
        if (!(context.getWorld() instanceof ServerWorld world)) return ActionResult.SUCCESS;
        BlockPos pos = context.getBlockPos();
        BlockPos at = world.getBlockState(pos).isReplaceable() ? pos : pos.offset(context.getSide());
        PlayerEntity player = context.getPlayer();
        PlaneEntity plane = new PlaneEntity(ModEntities.planeType(type), world, type);
        float yaw = player != null ? player.getYaw() : 0.0f;
        plane.refreshPositionAndAngles(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, yaw, -type.groundPitch);
        if (!world.isSpaceEmpty(plane)) {
            if (player != null) Fx.actionBar(player, Text.literal("Not enough room for the plane here").formatted(Formatting.RED));
            return ActionResult.FAIL;
        }
        world.spawnEntity(plane);
        if (player != null) {
            context.getStack().decrementUnlessCreative(1, player);
            Fx.actionBar(player, Text.literal(type.displayName + " ready. Right-click it with bombs to load them, right-click to fly. "
                    + "Sneak + hit it to pick it up.").formatted(Formatting.GREEN));
        }
        Fx.soundAround(world, Vec3d.ofCenter(at), SoundEvents.BLOCK_ANVIL_PLACE, 24, 0.7f, 0.5f);
        return ActionResult.SUCCESS;
    }
}
