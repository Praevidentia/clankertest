package com.example.dodgeroll.client.mixin;

import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundEngine;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The game won't play anything below pitch 0.5, so allow the cursed bell's 0.1. */
@Mixin(SoundEngine.class)
public class SoundPitchMixin {
    // require = 0: if this method ever changes, the bell just plays at 0.5 instead of crashing.
    @Inject(method = "calculatePitch", at = @At("HEAD"), cancellable = true, require = 0)
    private void dodgeroll$deepBell(SoundInstance sound, CallbackInfoReturnable<Float> cir) {
        if (sound.getPitch() == 0.1F) cir.setReturnValue(0.1F);
    }
}
