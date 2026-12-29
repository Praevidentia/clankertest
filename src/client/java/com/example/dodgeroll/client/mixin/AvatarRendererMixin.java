package com.example.dodgeroll.client.mixin;

import com.example.dodgeroll.FinisherType;
import com.example.dodgeroll.client.DodgeRollClient;
import com.example.dodgeroll.client.FinisherClient;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.util.Mth;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Somersaults the player model (third person and other players). */
@Mixin(AvatarRenderer.class)
public class AvatarRendererMixin {
    @Inject(method = "setupRotations(Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;FF)V",
            at = @At("TAIL"))
    private void dodgeroll$spin(AvatarRenderState state, PoseStack pose, float bodyRot, float scale, CallbackInfo ci) {
        // Ranged finisher: a full spin during the jump.
        float finisher = FinisherClient.swing(state.id, Mth.frac(state.ageInTicks));
        if (finisher >= 0 && FinisherClient.kind(state.id) == FinisherType.RANGED) {
            float t = finisher * FinisherType.RANGED.length;
            if (t > 24 && t < 36) pose.rotateDegrees(Axis.YP, 360 * (t - 24) / 12);
        }

        float p = DodgeRollClient.progress(state.id, Mth.frac(state.ageInTicks));
        if (p < 0) return;
        float middle = state.boundingBoxHeight / 2;
        pose.translate(0, middle, 0);
        pose.rotateDegrees(Axis.XP, -360 * p);
        pose.translate(0, -middle, 0);
    }
}
