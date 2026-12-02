package com.ballisticops.mixin.client;

import com.ballisticops.vehicle.PlaneEntity;
import net.minecraft.client.render.Camera;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import org.joml.Quaternionf;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Bombers (0.5): the third person camera stands back far enough to see the whole plane, and in the cockpit
 * the view leans with the plane when it banks (half the bank angle, and only while looking ahead).
 */
@Mixin(Camera.class)
public abstract class CameraMixin {
    @Shadow
    @Final
    private Quaternionf rotation;

    @Shadow
    public abstract Entity getFocusedEntity();

    @ModifyArg(method = "update", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/render/Camera;clipToSpace(F)F"))
    private float ballisticops$planeDistance(float distance) {
        Entity e = getFocusedEntity();
        if (e != null && e.getVehicle() instanceof PlaneEntity plane) return Math.max(distance, plane.type.cameraDistance);
        return distance;
    }

    @Inject(method = "update", at = @At("TAIL"))
    private void ballisticops$planeBank(World area, Entity focusedEntity, boolean thirdPerson, boolean inverseView, float tickProgress,
                                        CallbackInfo ci) {
        if (thirdPerson || focusedEntity == null || !(focusedEntity.getVehicle() instanceof PlaneEntity plane)) return;
        float roll = plane.roll(tickProgress);
        if (Math.abs(roll) < 0.1f) return;
        Vec3d look = Vec3d.fromPolar(focusedEntity.getPitch(tickProgress), focusedEntity.getYaw(tickProgress));
        Vec3d nose = Vec3d.fromPolar(plane.getPitch(tickProgress), plane.getYaw(tickProgress));
        double ahead = MathHelper.clamp(look.dotProduct(nose), 0.0, 1.0);
        this.rotation.rotateZ(-roll * 0.5f * (float) ahead * MathHelper.RADIANS_PER_DEGREE);
    }
}
