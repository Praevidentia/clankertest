package com.example.dodgeroll.client;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import com.example.dodgeroll.ModItems;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.phys.Vec3;

/** Draws a see-through green sphere around nearby Blocks of Parium. */
final class ForceField {
    private static final double RADIUS = 3;   // matches PariumField
    private static final int COLOR = 0x3000FF60; // alpha, red, green, blue
    private static final int CHUNKS = 4;      // search distance around the player
    private static final int MAX_FIELDS = 32; // only the nearest are drawn
    private static final int SIDES = 24, RINGS = 12;

    private static List<BlockPos> blocks = List.of();
    private static int ticks;

    static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (client.level == null || client.player == null) blocks = List.of();
            else if (++ticks % 10 == 0) blocks = find(client);
        });

        LevelRenderEvents.BEFORE_GIZMOS.register(context -> {
            var level = Minecraft.getInstance().level;
            if (level == null) return;
            for (BlockPos pos : blocks) {
                // Disappear straight away when the block is broken.
                if (level.getBlockState(pos).is(ModItems.PARIUM_BLOCK)) drawSphere(Vec3.atCenterOf(pos));
            }
        });
    }

    private static List<BlockPos> find(Minecraft client) {
        var level = client.level;
        List<BlockPos> found = new ArrayList<>();
        BlockPos origin = client.player.blockPosition();

        for (int cx = (origin.getX() >> 4) - CHUNKS; cx <= (origin.getX() >> 4) + CHUNKS; cx++) {
            for (int cz = (origin.getZ() >> 4) - CHUNKS; cz <= (origin.getZ() >> 4) + CHUNKS; cz++) {
                if (!level.hasChunk(cx, cz)) continue;
                LevelChunk chunk = level.getChunk(cx, cz);
                LevelChunkSection[] sections = chunk.getSections();
                for (int i = 0; i < sections.length; i++) {
                    // Skip whole sections that can't contain the block.
                    if (!sections[i].maybeHas(state -> state.is(ModItems.PARIUM_BLOCK))) continue;
                    int baseY = level.getSectionYFromSectionIndex(i) << 4;
                    for (int n = 0; n < 4096; n++) {
                        int x = n & 15, z = (n >> 4) & 15, y = n >> 8;
                        if (sections[i].getBlockState(x, y, z).is(ModItems.PARIUM_BLOCK)) {
                            found.add(new BlockPos((cx << 4) + x, baseY + y, (cz << 4) + z));
                        }
                    }
                }
            }
        }
        found.sort(Comparator.comparingDouble(pos -> pos.distSqr(origin)));
        return List.copyOf(found.subList(0, Math.min(found.size(), MAX_FIELDS)));
    }

    private static void drawSphere(Vec3 center) {
        GizmoStyle style = GizmoStyle.fill(COLOR);
        for (int ring = 0; ring < RINGS; ring++) {
            for (int side = 0; side < SIDES; side++) {
                Gizmos.rect(point(center, ring, side), point(center, ring + 1, side),
                        point(center, ring + 1, side + 1), point(center, ring, side + 1), style);
            }
        }
    }

    private static Vec3 point(Vec3 center, int ring, int side) {
        double down = Math.PI * ring / RINGS;
        double around = 2 * Math.PI * side / SIDES;
        return center.add(RADIUS * Math.sin(down) * Math.cos(around), RADIUS * Math.cos(down),
                RADIUS * Math.sin(down) * Math.sin(around));
    }
}
