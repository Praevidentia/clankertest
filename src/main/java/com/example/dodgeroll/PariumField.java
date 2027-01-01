package com.example.dodgeroll;

import java.util.ArrayList;
import java.util.List;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Blocks of Parium destroy moving projectiles within 3 blocks and hit their shooters. */
final class PariumField {
    private static final double RADIUS = 3; // measured from the block's center

    static void register() {
        ServerTickEvents.START_SERVER_TICK.register(server -> {
            for (ServerLevel level : server.getAllLevels()) {
                // Collect first: hitting a shooter can add or remove entities.
                List<Projectile> caught = new ArrayList<>();
                for (Entity entity : level.getAllEntities()) {
                    if (entity instanceof Projectile projectile && !projectile.noPhysics
                            && projectile.getDeltaMovement().lengthSqr() >= 0.04
                            && nearParium(level, projectile)) {
                        caught.add(projectile);
                    }
                }
                for (Projectile projectile : caught) {
                    if (!projectile.isRemoved()) Parry.strikeShooter(null, projectile);
                }
            }
        });
    }

    private static boolean nearParium(ServerLevel level, Projectile projectile) {
        // Check the whole path for this tick so fast arrows can't skip past.
        Vec3 from = projectile.position();
        Vec3 path = projectile.getDeltaMovement();
        AABB area = new AABB(from, from.add(path)).inflate(RADIUS);

        for (BlockPos pos : BlockPos.betweenClosed(
                BlockPos.containing(area.minX, area.minY, area.minZ),
                BlockPos.containing(area.maxX, area.maxY, area.maxZ))) {
            if (!level.isLoaded(pos) || !level.getBlockState(pos).is(ModItems.PARIUM_BLOCK)) continue;
            Vec3 center = Vec3.atCenterOf(pos);
            double t = Math.clamp(center.subtract(from).dot(path) / path.lengthSqr(), 0.0, 1.0);
            if (center.distanceToSqr(from.add(path.scale(t))) <= RADIUS * RADIUS) return true;
        }
        return false;
    }
}
