package com.example.dodgeroll.mixin;

import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.HitResult;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Lets us trigger a projectile's own hit effect. */
@Mixin(Projectile.class)
public interface ProjectileInvoker {
    @Invoker("onHit")
    void dodgeroll$onHit(HitResult result);
}
