package com.example.dodgeroll.client.mixin;

import com.example.dodgeroll.client.FinisherClient;
import com.example.dodgeroll.client.FinisherState;
import com.example.dodgeroll.client.WitherDeathClient;

import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.world.entity.LivingEntity;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LivingEntityRenderer.class)
public class LivingRendererMixin {
    @Inject(method = "extractRenderState(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;F)V",
            at = @At("TAIL"))
    private void dodgeroll$extract(LivingEntity entity, LivingEntityRenderState state, float partialTick, CallbackInfo ci) {
        ((FinisherState) state).dodgeroll$set(
                FinisherClient.swing(entity.getId(), partialTick), FinisherClient.headless(entity.getId()),
                FinisherClient.kind(entity.getId()).ordinal());
        ((FinisherState) state).dodgeroll$setTilt(WitherDeathClient.tilt(entity.getId(), partialTick));
    }
}
