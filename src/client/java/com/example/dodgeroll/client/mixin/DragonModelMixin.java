package com.example.dodgeroll.client.mixin;

import com.example.dodgeroll.client.DragonClient;

import net.minecraft.client.model.Model;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Tilts and spins the dragon's model. Optional: if the class has moved, the fight still works. */
@Pseudo
@Mixin(targets = "net.minecraft.client.model.monster.dragon.EnderDragonModel")
public class DragonModelMixin {
    @Inject(method = "setupAnim", at = @At("TAIL"), require = 0)
    private void dodgeroll$tilt(CallbackInfo ci) {
        var root = ((Model<?>) (Object) this).root();
        root.xRot = -DragonClient.pitch();
        root.zRot = DragonClient.roll();
    }
}
