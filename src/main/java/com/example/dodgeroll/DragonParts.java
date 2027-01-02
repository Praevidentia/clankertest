package com.example.dodgeroll;

import net.minecraft.world.entity.boss.enderdragon.EnderDragon;

/** With its AI off the dragon doesn't move its hitboxes, so we do, on both sides. */
public final class DragonParts {
    // Distance forward and height for: head, neck, body, three tail pieces, two wings.
    private static final double[] FORWARD = {6.5, 5.5, 0.5, -3.5, -5.5, -7.5, 0, 0};
    private static final double[] UP = {1, 1, 0, 1.5, 1.5, 1.5, 2, 2};
    private static final double[] SIDE = {0, 0, 0, 0, 0, 0, 4.5, -4.5};

    /** pitch is in degrees; at 90 the head is straight above the body. */
    public static void place(EnderDragon dragon, float yaw, float pitch) {
        var parts = dragon.getSubEntities();
        double sin = Math.sin(Math.toRadians(yaw)), cos = Math.cos(Math.toRadians(yaw));
        double up = Math.sin(Math.toRadians(pitch)), flat = Math.cos(Math.toRadians(pitch));
        for (int i = 0; i < parts.length && i < FORWARD.length; i++) {
            double forward = FORWARD[i] * flat;
            parts[i].setPos(dragon.getX() + sin * forward + cos * SIDE[i],
                    dragon.getY() + UP[i] + FORWARD[i] * up,
                    dragon.getZ() - cos * forward + sin * SIDE[i]);
        }
    }
}
