package com.example.dodgeroll;

import net.minecraft.core.Direction;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;

public final class Walls {
    /** Is there a wall at least 2 blocks tall right beside the player in this direction? */
    public static boolean touching(Player player, Direction dir, double reach) {
        // Check beside the lower block of the player and beside the upper one.
        return solidAt(player, dir, reach, 0.5) && solidAt(player, dir, reach, 1.5);
    }

    private static boolean solidAt(Player player, Direction dir, double reach, double height) {
        AABB body = player.getBoundingBox();
        AABB slice = new AABB(body.minX, body.minY + height - 0.05, body.minZ,
                body.maxX, body.minY + height + 0.05, body.maxZ)
                .move(dir.getStepX() * reach, 0, dir.getStepZ() * reach);
        return !player.level().noCollision(player, slice);
    }
}
