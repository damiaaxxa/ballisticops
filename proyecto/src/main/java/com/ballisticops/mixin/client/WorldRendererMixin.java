package com.ballisticops.mixin.client;

import com.ballisticops.client.FarPlanes;
import com.ballisticops.vehicle.PlaneEntity;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.Frustum;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.client.render.WorldRenderer;
import net.minecraft.client.render.entity.state.EntityRenderState;
import net.minecraft.client.render.state.WorldRenderState;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 0.6: planes are drawn far away. A real plane is drawn even when its chunk is outside the rendered terrain,
 * and the long-range stand-ins (see {@link FarPlanes}) are added to the entities of the frame.
 */
@Mixin(WorldRenderer.class)
public abstract class WorldRendererMixin {
    @Shadow
    protected abstract EntityRenderState getAndUpdateRenderState(Entity entity, float tickProgress);

    @WrapOperation(method = "fillEntityRenderStates", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/render/WorldRenderer;isRenderingReady(Lnet/minecraft/util/math/BlockPos;)Z"))
    private boolean ballisticops$planesEverywhere(WorldRenderer self, BlockPos pos, Operation<Boolean> original, @Local Entity entity) {
        return entity instanceof PlaneEntity || original.call(self, pos);
    }

    @Inject(method = "fillEntityRenderStates", at = @At("TAIL"))
    private void ballisticops$farPlanes(Camera camera, Frustum frustum, RenderTickCounter tickCounter, WorldRenderState renderStates,
                                        CallbackInfo ci) {
        if (FarPlanes.ghosts().isEmpty()) return;
        float tp = tickCounter.getTickProgress(true);
        for (PlaneEntity p : FarPlanes.ghosts()) {
            double s = p.type.halfSpan + 2.0;
            Box box = p.getBoundingBox().expand(s, 3.0, s);
            if (!frustum.isVisible(box)) continue;
            renderStates.entityRenderStates.add(getAndUpdateRenderState(p, tp));
        }
    }
}
