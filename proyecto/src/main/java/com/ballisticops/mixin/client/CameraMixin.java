package com.ballisticops.mixin.client;

import com.ballisticops.client.PlaneClient;
import com.ballisticops.vehicle.PlaneEntity;
import net.minecraft.client.render.Camera;
import net.minecraft.entity.Entity;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import net.minecraft.world.World;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Bombers and fighters: the third person camera stands back far enough to see the whole plane, and in free flight
 * (0.6) it becomes a chase camera locked behind the plane: it follows loops, rolls and inverted flight.
 */
@Mixin(Camera.class)
public abstract class CameraMixin {
    @Shadow
    @Final
    private Quaternionf rotation;
    @Shadow
    @Final
    private Vector3f horizontalPlane;
    @Shadow
    @Final
    private Vector3f verticalPlane;
    @Shadow
    @Final
    private Vector3f diagonalPlane;
    @Shadow
    private float yaw;
    @Shadow
    private float pitch;

    @Shadow
    public abstract Entity getFocusedEntity();

    @Shadow
    protected abstract void setPos(Vec3d pos);

    @ModifyArg(method = "update", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/render/Camera;clipToSpace(F)F"))
    private float ballisticops$planeDistance(float distance) {
        Entity e = getFocusedEntity();
        if (e != null && e.getVehicle() instanceof PlaneEntity plane) return Math.max(distance, plane.type.cameraDistance);
        return distance;
    }

    @Inject(method = "update", at = @At("TAIL"))
    private void ballisticops$chase(World area, Entity focusedEntity, boolean thirdPerson, boolean inverseView, float tickProgress,
                                    CallbackInfo ci) {
        if (focusedEntity == null || !(focusedEntity.getVehicle() instanceof PlaneEntity plane)) return;
        if (!thirdPerson || inverseView || plane.getControllingPassenger() != focusedEntity) return;
        if (!PlaneClient.freeMode || (PlaneClient.freeLook != null && PlaneClient.freeLook.isPressed())) return;
        Quaternionf q = plane.orientation(tickProgress);
        double px = MathHelper.lerp(tickProgress, plane.lastX, plane.getX());
        double py = MathHelper.lerp(tickProgress, plane.lastY, plane.getY());
        double pz = MathHelper.lerp(tickProgress, plane.lastZ, plane.getZ());
        Vec3d center = new Vec3d(px, py + plane.type.axisY, pz);
        float dist = plane.type.cameraDistance;
        Vector3f off = q.transform(new Vector3f(0.0f, dist * 0.24f, dist));
        Vec3d want = center.add(off.x, off.y, off.z);
        // don't put the camera inside a hill or a building
        BlockHitResult hit = area.raycast(new RaycastContext(center, want, RaycastContext.ShapeType.VISUAL,
                RaycastContext.FluidHandling.NONE, focusedEntity));
        if (hit.getType() != HitResult.Type.MISS) {
            Vec3d d = want.subtract(center);
            double len = d.length();
            double keep = Math.max(1.5, hit.getPos().distanceTo(center) - 0.4);
            want = center.add(d.multiply(keep / Math.max(len, 1.0E-4)));
        }
        // fighters look along the guns (the gunsight sits near the middle), bombers look down a little more
        Quaternionf view = new Quaternionf(q).rotateX(plane.type.fighter() ? -0.07f : -0.19f);
        setPos(want);
        rotation.set(view);
        horizontalPlane.set(0.0f, 0.0f, -1.0f).rotate(view);
        verticalPlane.set(0.0f, 1.0f, 0.0f).rotate(view);
        diagonalPlane.set(-1.0f, 0.0f, 0.0f).rotate(view);
        yaw = (float) (MathHelper.atan2(-horizontalPlane.x, horizontalPlane.z) * MathHelper.DEGREES_PER_RADIAN);
        pitch = (float) (-Math.asin(MathHelper.clamp(horizontalPlane.y, -1.0f, 1.0f)) * MathHelper.DEGREES_PER_RADIAN);
    }
}
