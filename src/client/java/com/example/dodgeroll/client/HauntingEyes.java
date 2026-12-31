package com.example.dodgeroll.client;

import java.util.ArrayList;
import java.util.List;

import com.example.dodgeroll.InsomniaPayload;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Glowing eyes that watch a sleepless player. Only that player sees them.
 * Each pixel of the eye art is drawn as an unlit quad, so it glows in the dark.
 */
final class HauntingEyes {
    // From the eye textures: '#' is the outline color, '*' the bright pupil.
    private static final String[] ART = {
            ".......#.......",
            "......###......",
            "....##.*.##....",
            "..##...*...##..",
            "....##.*.##....",
            "......###......",
            ".......#......."};
    private static final int[][] COLORS = { // outline, pupil
            {0xFF7600B6, 0xFFA200FF}, {0xFFB60000, 0xFFFF0000},
            {0xFF00B3B6, 0xFF00F2FF}, {0xFF03B600, 0xFF04FF00}};
    private static final double PIXEL = 0.04; // blocks, so an eye is 0.6 wide
    private static final double MIN = 5, MAX = 7;
    private static final int MAX_EYES = 7;

    private record Eye(Vec3 pos, int color, long born, long dies) {}

    private static final List<Eye> EYES = new ArrayList<>();
    private static final RandomSource RANDOM = RandomSource.create();
    private static long ticks, hauntedUntil;

    static void register() {
        ClientPlayNetworking.registerGlobalReceiver(InsomniaPayload.TYPE,
                (payload, context) -> hauntedUntil = payload.haunted() == 1 ? ticks + 40 : 0);
        ClientTickEvents.END_CLIENT_TICK.register(HauntingEyes::tick);
        LevelRenderEvents.BEFORE_GIZMOS.register(context -> draw());
    }

    private static void tick(Minecraft client) {
        if (client.level == null || client.player == null) {
            EYES.clear();
            hauntedUntil = 0;
            return;
        }
        if (client.isPaused()) return;
        ticks++;
        if (ticks >= hauntedUntil) {
            EYES.clear();
            return;
        }

        Vec3 head = client.player.getEyePosition();
        // Vanish when they expire, when you get too close or far, or when a block covers them.
        EYES.removeIf(eye -> ticks >= eye.dies() || eye.pos().distanceTo(head) < MIN
                || eye.pos().distanceTo(head) > MAX || !isClear(client, eye.pos()));

        if (ticks % 8 == 0 && EYES.size() < MAX_EYES) {
            for (int attempt = 0; attempt < 8; attempt++) {
                double angle = RANDOM.nextDouble() * Math.PI * 2;
                double height = RANDOM.nextDouble() * 3 - 0.8;
                double distance = MIN + 0.2 + RANDOM.nextDouble() * (MAX - MIN - 0.4);
                double flat = Math.sqrt(distance * distance - height * height);
                Vec3 pos = head.add(Math.cos(angle) * flat, height, Math.sin(angle) * flat);
                if (!isClear(client, pos)) continue;
                // Keep them apart from each other.
                if (EYES.stream().anyMatch(other -> other.pos().distanceTo(pos) < 1.5)) continue;
                EYES.add(new Eye(pos, RANDOM.nextInt(COLORS.length), ticks, ticks + 60 + RANDOM.nextInt(100)));
                break;
            }
        }
    }

    /** True if the whole eye is outside every block, including plants and water. */
    private static boolean isClear(Minecraft client, Vec3 pos) {
        AABB box = AABB.ofSize(pos, 0.7, 0.4, 0.7);
        for (BlockPos block : BlockPos.betweenClosed(
                BlockPos.containing(box.minX, box.minY, box.minZ),
                BlockPos.containing(box.maxX, box.maxY, box.maxZ))) {
            if (!client.level.getBlockState(block).isAir()) return false;
        }
        return true;
    }

    private static void draw() {
        var player = Minecraft.getInstance().player;
        if (player == null) return;
        Vec3 head = player.getEyePosition();

        for (Eye eye : EYES) {
            // Turn each eye to face the player.
            Vec3 toPlayer = head.subtract(eye.pos()).normalize();
            Vec3 right = new Vec3(toPlayer.z, 0, -toPlayer.x).normalize().scale(PIXEL);
            Vec3 up = toPlayer.cross(right).normalize().scale(PIXEL);
            // Open when appearing, closed when leaving, with an occasional blink.
            long age = ticks - eye.born(), left = eye.dies() - ticks;
            double open = Math.min(1, Math.min(age, left) / 6.0);
            if (age % 50 > 46) open *= 0.15;
            up = up.scale(Math.max(0.05, open));

            for (int row = 0; row < ART.length; row++) {
                for (int col = 0; col < ART[row].length(); col++) {
                    char pixel = ART[row].charAt(col);
                    if (pixel == '.') continue;
                    Vec3 corner = eye.pos().add(right.scale(col - 7.5)).add(up.scale(3.5 - row));
                    Gizmos.rect(corner, corner.subtract(up), corner.subtract(up).add(right), corner.add(right),
                            GizmoStyle.fill(COLORS[eye.color()][pixel == '*' ? 1 : 0]));
                }
            }
        }
    }
}
