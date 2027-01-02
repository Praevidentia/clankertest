package com.example.dodgeroll;

import java.util.ArrayList;
import java.util.List;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.Vec3;

/** A sword hit on a player's back does 50% more damage. */
final class Backstab {
    private static final net.minecraft.resources.Identifier ID = DodgeRoll.id("backstab");
    private static final List<ServerPlayer> BOOSTED = new ArrayList<>();

    static void register() {
        AttackEntityCallback.EVENT.register((user, level, hand, target, hit) -> {
            if (!(user instanceof ServerPlayer player) || !(target instanceof ServerPlayer victim)) {
                return InteractionResult.PASS;
            }
            AttributeInstance damage = player.getAttribute(Attributes.ATTACK_DAMAGE);
            if (damage == null) return InteractionResult.PASS;
            damage.removeModifier(ID);

            // Behind means the attacker is within 60 degrees of straight behind the victim.
            Vec3 facing = Vec3.directionFromRotation(0, victim.getYRot());
            Vec3 toAttacker = player.position().subtract(victim.position()).multiply(1, 0, 1).normalize();
            if (player.getMainHandItem().is(ItemTags.SWORDS) && facing.dot(toAttacker) < -0.5) {
                // A boost that lasts just for this swing.
                damage.addOrUpdateTransientModifier(new AttributeModifier(ID, 0.5,
                        AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
                BOOSTED.add(player);
                ((ServerLevel) level).sendParticles(ParticleTypes.CRIT, victim.getX(), victim.getY() + 1.2,
                        victim.getZ(), 15, 0.3, 0.4, 0.3, 0.3);
            }
            return InteractionResult.PASS;
        });

        ServerTickEvents.END_SERVER_TICK.register(server -> {
            for (ServerPlayer player : BOOSTED) {
                AttributeInstance damage = player.getAttribute(Attributes.ATTACK_DAMAGE);
                if (damage != null) damage.removeModifier(ID);
            }
            BOOSTED.clear();
        });
    }
}
