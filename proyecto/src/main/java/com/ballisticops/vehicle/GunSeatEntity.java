package com.ballisticops.vehicle;

import com.ballisticops.block.FlakBlockEntity;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityDimensions;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.storage.ReadView;
import net.minecraft.storage.WriteView;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

/**
 * 0.6: the gun layer's seat of a flak gun. Invisible; it turns with the gun carriage so the barrel is always in
 * front of the gunner, and disappears as soon as nobody sits on it.
 */
public class GunSeatEntity extends Entity {
    private static final TrackedData<BlockPos> GUN = DataTracker.registerData(GunSeatEntity.class, TrackedDataHandlerRegistry.BLOCK_POS);

    public GunSeatEntity(EntityType<?> type, World world) {
        super(type, world);
        this.noClip = true;
        this.setNoGravity(true);
        this.setInvisible(true);
    }

    public void setGun(BlockPos pos) {
        this.dataTracker.set(GUN, pos.toImmutable());
    }

    public BlockPos gun() {
        return this.dataTracker.get(GUN);
    }

    @Override
    protected void initDataTracker(DataTracker.Builder builder) {
        builder.add(GUN, BlockPos.ORIGIN);
    }

    @Override
    public void tick() {
        super.tick();
        if (this.getEntityWorld() instanceof ServerWorld world) {
            if (!this.hasPassengers() || !(world.getBlockEntity(gun()) instanceof FlakBlockEntity)) this.discard();
        }
    }

    /** Where the gunner sits for this carriage yaw: behind the breech, a little to the left. */
    public static Vec3d seatPos(BlockPos gun, float yaw) {
        Vec3d fwd = Vec3d.fromPolar(0.0f, yaw);
        Vec3d left = new Vec3d(fwd.z, 0.0, -fwd.x);
        return Vec3d.ofBottomCenter(gun).add(fwd.multiply(-0.95)).add(left.multiply(0.25)).add(0.0, 0.25, 0.0);
    }

    @Override
    protected Vec3d getPassengerAttachmentPos(Entity passenger, EntityDimensions dimensions, float scaleFactor) {
        return Vec3d.ZERO;
    }

    @Override
    protected void removePassenger(Entity passenger) {
        super.removePassenger(passenger);
        if (this.getEntityWorld() instanceof ServerWorld world && world.getBlockEntity(gun()) instanceof FlakBlockEntity flak) {
            flak.gunnerLeft(passenger);
        }
    }

    @Override
    public Vec3d updatePassengerForDismount(net.minecraft.entity.LivingEntity passenger) {
        return Vec3d.ofBottomCenter(gun()).add(Vec3d.fromPolar(0.0f, this.getYaw()).multiply(-1.6)).add(0.0, 0.2, 0.0);
    }

    @Override
    public boolean damage(ServerWorld world, DamageSource source, float amount) {
        return false;
    }

    @Override
    public boolean canHit() {
        return false;
    }

    @Override
    protected void readCustomData(ReadView view) {
    }

    @Override
    protected void writeCustomData(WriteView view) {
    }
}
