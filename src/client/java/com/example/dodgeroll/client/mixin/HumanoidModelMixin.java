package com.example.dodgeroll.client.mixin;

import com.example.dodgeroll.FinisherType;
import com.example.dodgeroll.client.FinisherState;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.util.Mth;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Finisher arm poses, and the missing head on the victim. */
@Mixin(HumanoidModel.class)
public class HumanoidModelMixin {
    @Shadow @Final public ModelPart head;
    @Shadow @Final public ModelPart rightArm;
    @Shadow @Final public ModelPart leftArm;

    @Inject(method = "setupAnim(Lnet/minecraft/client/renderer/entity/state/HumanoidRenderState;)V", at = @At("TAIL"))
    private void dodgeroll$finisher(HumanoidRenderState state, CallbackInfo ci) {
        FinisherState finisher = (FinisherState) state;
        head.visible = !finisher.dodgeroll$headless(); // set every time: models are shared

        float p = finisher.dodgeroll$swing();
        if (p < 0) return;
        FinisherType type = FinisherType.values()[finisher.dodgeroll$kind()];
        float t = p * type.length; // ticks into the animation
        float pitch, yaw = 0, leftPitch, leftYaw = 0;

        switch (type) {
            case SWORD -> {
                // Five stabs, one every 5 ticks, landing on ticks 6, 11, 16, 21 and 26.
                float thrust = t < 2 || t > 28 ? 0 : Math.max(0, Mth.cos((t - 6) * Mth.TWO_PI / 5));
                pitch = -0.6F - 1.0F * thrust;
                yaw = -0.3F * thrust;
                leftPitch = -0.5F;
            }
            case TRIDENT -> {
                // Held high on the way up, drawn back, then thrown.
                pitch = t < 18 ? -3.0F : -1.0F;
                leftPitch = t < 18 ? -0.4F : -1.6F;
            }
            case MACE -> {
                pitch = t < 16 ? -3.0F : -0.5F;
                leftPitch = pitch;
                yaw = -0.3F;
                leftYaw = 0.3F;
            }
            case SPEAR -> {
                pitch = t < 14 ? -0.4F : -1.5F;
                leftPitch = t < 14 ? -0.2F : -1.3F;
                leftYaw = 0.6F;
            }
            case RANGED -> {
                pitch = -1.57F;
                leftPitch = -1.5F;
                yaw = -0.1F;
                leftYaw = 0.6F;
            }
            default -> {
                // Axe: raise over the right shoulder, then sweep across.
                float windUp = Mth.clamp(p / 0.4F, 0, 1);
                float slash = Mth.clamp((p - 0.4F) / 0.2F, 0, 1);
                pitch = -2.2F * windUp + 0.7F * slash;
                yaw = 0.9F * windUp - 1.9F * slash;
                leftPitch = pitch;
                leftYaw = yaw - 0.5F;
            }
        }
        rightArm.xRot = pitch;
        rightArm.yRot = yaw;
        leftArm.xRot = leftPitch;
        leftArm.yRot = leftYaw;
    }
}
