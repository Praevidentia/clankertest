package com.example.dodgeroll.client;

import com.example.dodgeroll.WallRunPayload;
import com.example.dodgeroll.Walls;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;

public final class WallRun {
    private static final int MIN_AIR_TICKS = 4;    // must be airborne this long first
    private static final int MAX_RUN_TICKS = 60;   // 3 s, then you lose your grip
    private static final double RUN_SPEED = 0.28;
    private static final double SLIDE_SPEED = 0.04;
    private static final double LAUNCH_AWAY = 0.35; // about 2-3 blocks
    private static final double LAUNCH_UP = 0.42;   // same as a normal jump

    private static int airTicks, runTicks;
    private static boolean gripLost;   // until jump is released or you land
    private static Direction wall;     // wall being run on, or null
    private static Direction lastWall; // can't be reused until landing or using another

    static void register() {
        ClientTickEvents.START_CLIENT_TICK.register(WallRun::tick);
    }

    private static void reset() {
        airTicks = runTicks = 0;
        wall = lastWall = null;
        gripLost = false;
    }

    private static void tick(Minecraft client) {
        LocalPlayer player = client.player;
        if (player == null || !ClientPlayNetworking.canSend(WallRunPayload.TYPE)) {
            reset();
            return;
        }
        if (client.isPaused()) return;
        if (player.onGround() || player.isInWater() || player.isInLava() || player.onClimbable()
                || player.isPassenger() || player.isFallFlying() || player.isSpectator()
                || player.getAbilities().flying || !player.isAlive()) {
            reset();
            return;
        }
        airTicks++;

        // Opening a menu drops you off the wall without launching.
        if (!client.mouseHandler.isMouseGrabbed()) {
            wall = null;
            return;
        }

        if (!client.options.keyJump.isDown()) {
            if (wall != null) launch(player);
            gripLost = false;
            return;
        }
        if (gripLost || airTicks < MIN_AIR_TICKS || DodgeRollClient.progress(player.getId(), 0) >= 0) {
            wall = null;
            return;
        }

        if (wall != null && !Walls.touching(player, wall, 0.15)) wall = null;
        if (wall == null) {
            for (Direction dir : Direction.Plane.HORIZONTAL) {
                if (dir != lastWall && Walls.touching(player, dir, 0.15)) {
                    wall = lastWall = dir;
                    runTicks = 0;
                    break;
                }
            }
        }
        if (wall == null) return;
        if (++runTicks > MAX_RUN_TICKS) {
            gripLost = true;
            wall = null;
            return;
        }

        // Run the way you're looking, flattened along the wall.
        Vec3 look = player.getLookAngle();
        boolean wallOnX = wall.getStepX() != 0;
        double alongX = wallOnX ? 0 : look.x;
        double alongZ = wallOnX ? look.z : 0;
        double along = wallOnX ? alongZ : alongX;
        double sign = Math.abs(along) < 0.2 ? 0 : Math.signum(along);

        // The small push into the wall keeps you attached.
        player.setDeltaMovement(
                wallOnX ? wall.getStepX() * 0.05 : sign * RUN_SPEED,
                -SLIDE_SPEED,
                wallOnX ? sign * RUN_SPEED : wall.getStepZ() * 0.05);
        ClientPlayNetworking.send(new WallRunPayload(0));
    }

    private static void launch(LocalPlayer player) {
        Vec3 v = player.getDeltaMovement();
        // Keep the momentum along the wall and push straight away from it.
        double x = wall.getStepX() != 0 ? -wall.getStepX() * LAUNCH_AWAY : v.x;
        double z = wall.getStepZ() != 0 ? -wall.getStepZ() * LAUNCH_AWAY : v.z;
        player.setDeltaMovement(x, LAUNCH_UP, z);
        wall = null;
    }
}
