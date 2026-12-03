package com.ballisticops.mixin.client;

import com.ballisticops.client.PlaneClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 0.6 free flight: while piloting, the mouse moves the plane's control stick instead of the player's head. */
@Mixin(Entity.class)
public abstract class MouseStickMixin {
    @Inject(method = "changeLookDirection", at = @At("HEAD"), cancellable = true)
    private void ballisticops$stick(double cursorDeltaX, double cursorDeltaY, CallbackInfo ci) {
        if ((Object) this instanceof ClientPlayerEntity p && PlaneClient.capturesMouse(p)) {
            PlaneClient.stick(cursorDeltaX, cursorDeltaY);
            ci.cancel();
        }
    }
}
