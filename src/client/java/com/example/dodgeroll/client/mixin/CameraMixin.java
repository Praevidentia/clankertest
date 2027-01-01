package com.example.dodgeroll.client.mixin;

import com.example.dodgeroll.client.DodgeRollClient;
import com.example.dodgeroll.FinisherType;
import com.example.dodgeroll.client.FinisherClient;
import com.example.dodgeroll.client.WitherDeathClient;
import net.minecraft.util.Mth;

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
        float shake = WitherDeathClient.shake(partialTick);
        if (shake > 0 && entity != null) {
            double time = System.currentTimeMillis() / 1000.0;
            setRotation(yRot + shake * (float) Math.sin(time * 47), xRot + shake * (float) Math.sin(time * 61));
        }
        if (entity != client.player || entity == null || !client.options.getCameraType().isFirstPerson()) return;

        // Finisher: the view winds to the right, then whips left with the swing.
        float swing = FinisherClient.swing(entity.getId(), partialTick);
        if (swing >= 0) {
            FinisherType type = FinisherClient.kind(entity.getId());
            float t = swing * type.length;
            float turn = 0, dip = 0;
            if (type == FinisherType.AXE) {
                turn = swing < 0.4F ? 20 * swing / 0.4F
                        : swing < 0.6F ? 20 - 55 * (swing - 0.4F) / 0.2F
                        : -35 * (1 - swing) / 0.4F;
            } else if (type == FinisherType.SWORD && t > 4 && t < 28) {
                dip = 3 * Math.max(0, Mth.cos((t - 6) * Mth.TWO_PI / 5));
            } else if (type == FinisherType.RANGED && t > 24 && t < 36) {
                turn = 360 * (t - 24) / 12;
            }
            setRotation(yRot + turn, xRot + dip);
            return;
        }

        float p = DodgeRollClient.progress(entity.getId(), partialTick);
        if (p < 0) return;
        float eased = p * p * (3 - 2 * p); // gentle start and finish
        setRotation(yRot, xRot + 360 * eased);
    }
}
