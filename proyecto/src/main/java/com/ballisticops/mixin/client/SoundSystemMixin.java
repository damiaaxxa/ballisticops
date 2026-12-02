package com.ballisticops.mixin.client;

import com.ballisticops.client.Deafen;
import net.minecraft.client.sound.SoundSystem;
import net.minecraft.sound.SoundCategory;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Muffles every game sound while the player's ears are ringing after a close blast. */
@Mixin(SoundSystem.class)
public abstract class SoundSystemMixin {
    @Inject(method = "getAdjustedVolume(FLnet/minecraft/sound/SoundCategory;)F", at = @At("RETURN"), cancellable = true, require = 0)
    private void ballisticops$deafen(float volume, SoundCategory category, CallbackInfoReturnable<Float> cir) {
        if (category == SoundCategory.MASTER) return;
        float f = Deafen.factor();
        if (f < 0.999f) cir.setReturnValue(cir.getReturnValue() * f);
    }
}
