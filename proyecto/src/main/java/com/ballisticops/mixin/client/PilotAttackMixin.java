package com.ballisticops.mixin.client;

import com.ballisticops.vehicle.PlaneEntity;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 0.6: the pilot's (or flak gunner's) left click fires the guns, so it must not also punch, break blocks or hit the plane.
 */
@Mixin(MinecraftClient.class)
public abstract class PilotAttackMixin {
    @Shadow
    @Nullable
    public ClientPlayerEntity player;

    private boolean ballisticops$piloting() {
        if (this.player == null) return false;
        if (this.player.getVehicle() instanceof com.ballisticops.vehicle.GunSeatEntity) return true;
        return this.player.getVehicle() instanceof PlaneEntity plane && plane.getControllingPassenger() == this.player;
    }

    /** On the flak gun the right button is the zoom, not "use item". */
    @Inject(method = "doItemUse", at = @At("HEAD"), cancellable = true)
    private void ballisticops$noUse(CallbackInfo ci) {
        if (this.player != null && this.player.getVehicle() instanceof com.ballisticops.vehicle.GunSeatEntity) ci.cancel();
    }

    @Inject(method = "doAttack", at = @At("HEAD"), cancellable = true)
    private void ballisticops$noAttack(CallbackInfoReturnable<Boolean> cir) {
        if (ballisticops$piloting()) cir.setReturnValue(false);
    }

    @Inject(method = "handleBlockBreaking", at = @At("HEAD"), cancellable = true)
    private void ballisticops$noBreaking(boolean breaking, CallbackInfo ci) {
        if (ballisticops$piloting()) ci.cancel();
    }
}
