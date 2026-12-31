package com.example.dodgeroll;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.Vec3;

/** Endermen slowly sink into Void Sludge, slowing down until they're stuck. */
final class SludgeSink {
    static final double MAX_DEPTH = 0.9;          // blocks
    private static final double PER_TICK = 0.01;  // about 4.5 s to get fully stuck
    private static final Identifier SLOW = DodgeRoll.id("sludge_sink");

    private static final Map<Entity, Sink> SINKING = new ConcurrentHashMap<>();

    private static final class Sink {
        double depth;
        Vec3 stuckAt;
    }

    static double depth(Entity entity) {
        Sink sink = SINKING.get(entity);
        return sink == null ? 0 : sink.depth;
    }

    private static boolean onSludge(ServerLevel level, double x, double y, double z) {
        return level.getBlockState(BlockPos.containing(x, y - 0.01, z)).is(ModItems.VOID_SLUDGE);
    }

    static void tick(ServerLevel level) {
        for (Entity entity : level.getAllEntities()) {
            if (entity instanceof LivingEntity living
                    && BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).getPath().equals("enderman")
                    && onSludge(level, entity.getX(), entity.getY(), entity.getZ())) {
                SINKING.putIfAbsent(living, new Sink());
            }
        }

        SINKING.entrySet().removeIf(entry -> {
            Entity entity = entry.getKey();
            if (entity.level() != level) return entity.isRemoved();
            Sink sink = entry.getValue();
            Vec3 at = sink.stuckAt != null ? sink.stuckAt : entity.position();

            // Freed if it dies, leaves the sludge, or the sludge is dug away.
            if (entity.isRemoved() || !entity.isAlive() || !onSludge(level, at.x, at.y, at.z)) {
                slow((LivingEntity) entity, 0);
                return true;
            }
            if (sink.stuckAt == null) {
                sink.depth = Math.min(MAX_DEPTH, sink.depth + PER_TICK);
                slow((LivingEntity) entity, sink.depth / MAX_DEPTH);
                // Settled at the bottom.
                if (sink.depth >= MAX_DEPTH && entity.onGround()) sink.stuckAt = entity.position();
            } else {
                // Pulls it back even if it tries to teleport away.
                entity.teleportTo(at.x, at.y, at.z);
                entity.setDeltaMovement(Vec3.ZERO);
            }
            return false;
        });
    }

    private static void slow(LivingEntity entity, double amount) {
        AttributeInstance speed = entity.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed == null) return;
        if (amount <= 0) speed.removeModifier(SLOW);
        else speed.addOrUpdateTransientModifier(new AttributeModifier(SLOW, -amount,
                AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
    }

    static void clear() {
        SINKING.clear();
    }
}
