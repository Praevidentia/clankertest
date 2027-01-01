package com.example.dodgeroll.client.mixin;

import com.example.dodgeroll.client.FinisherState;

import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(LivingEntityRenderState.class)
public class RenderStateMixin implements FinisherState {
    @Unique private float dodgeroll$swing = -1;
    @Unique private boolean dodgeroll$headless;
    @Unique private int dodgeroll$kind;
    @Unique private float dodgeroll$tilt;

    @Override public float dodgeroll$tilt() { return dodgeroll$tilt; }
    @Override public void dodgeroll$setTilt(float tilt) { dodgeroll$tilt = tilt; }

    @Override public float dodgeroll$swing() { return dodgeroll$swing; }
    @Override public boolean dodgeroll$headless() { return dodgeroll$headless; }

    @Override public int dodgeroll$kind() { return dodgeroll$kind; }

    @Override
    public void dodgeroll$set(float swing, boolean headless, int kind) {
        dodgeroll$kind = kind;
        dodgeroll$swing = swing;
        dodgeroll$headless = headless;
    }
}
