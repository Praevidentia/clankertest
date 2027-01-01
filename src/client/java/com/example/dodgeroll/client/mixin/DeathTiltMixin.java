package com.example.dodgeroll.client.mixin;

import com.example.dodgeroll.client.FinisherState;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LivingEntityRenderer.class)
public class DeathTiltMixin {
    @Inject(method = "setupRotations(Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;FF)V",
            at = @At("TAIL"))
    private void dodgeroll$tilt(LivingEntityRenderState state, PoseStack pose, float bodyRot, float scale, CallbackInfo ci) {
        float tilt = ((FinisherState) state).dodgeroll$tilt();
        if (tilt <= 0) return;
        pose.translate(0, 1.75F, 0);
        pose.rotateDegrees(Axis.XP, tilt);
        pose.translate(0, -1.75F, 0);
    }
}
