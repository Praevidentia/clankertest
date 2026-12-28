package com.example.dodgeroll.client.mixin;

import com.example.dodgeroll.client.DodgeRollClient;

import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** First-person somersault. Only the view turns; the player's aim is unchanged. */
@Mixin(Camera.class)
public abstract class CameraMixin {
    @Shadow private Entity entity;
    @Shadow private float xRot;
    @Shadow private float yRot;

    @Shadow protected abstract void setRotation(float yRot, float xRot);

    @Inject(method = "alignWithEntity(F)V", at = @At("TAIL"))
    private void dodgeroll$roll(float partialTick, CallbackInfo ci) {
        Minecraft client = Minecraft.getInstance();
        if (entity != client.player || entity == null || !client.options.getCameraType().isFirstPerson()) return;

        float p = DodgeRollClient.progress(entity.getId(), partialTick);
        if (p < 0) return;
        float eased = p * p * (3 - 2 * p); // gentle start and finish
        setRotation(yRot, xRot + 360 * eased);
    }
}
