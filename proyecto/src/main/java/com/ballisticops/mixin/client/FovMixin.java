package com.ballisticops.mixin.client;

import com.ballisticops.client.FlakClient;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** 0.6: the flak gunner's optical sight zooms in (right mouse button). */
@Mixin(GameRenderer.class)
public abstract class FovMixin {
    @Inject(method = "getFov", at = @At("RETURN"), cancellable = true)
    private void ballisticops$zoom(Camera camera, float tickProgress, boolean changingFov, CallbackInfoReturnable<Float> cir) {
        float z = FlakClient.zoomFactor();
        if (z > 1.01f) cir.setReturnValue(cir.getReturnValue() / z);
    }
}
