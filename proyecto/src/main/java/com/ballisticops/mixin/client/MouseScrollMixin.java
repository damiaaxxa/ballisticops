package com.ballisticops.mixin.client;

import com.ballisticops.client.FlakClient;
import net.minecraft.client.Mouse;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 0.6: on the flak gun the mouse wheel sets the shell fuse instead of changing the hotbar slot. */
@Mixin(Mouse.class)
public abstract class MouseScrollMixin {
    @Inject(method = "onMouseScroll", at = @At("HEAD"), cancellable = true)
    private void ballisticops$fuse(long window, double horizontal, double vertical, CallbackInfo ci) {
        if (FlakClient.scroll(vertical)) ci.cancel();
    }
}
