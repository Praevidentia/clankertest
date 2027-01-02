package com.example.dodgeroll.client;

import java.util.ArrayList;
import java.util.List;

import com.example.dodgeroll.ModItems;
import com.example.dodgeroll.RiftBlock;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.phys.Vec3;

/** Draws the glowing tear for each nearby challenge rift. */
final class ChallengeRiftRenderer {
    private static final double SIZE = 3.0; // blocks
    private static List<BlockPos> rifts = List.of();
    private static int ticks;

    static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (client.level == null || client.player == null) rifts = List.of();
            else if (++ticks % 20 == 0) rifts = find(client);
        });
        LevelRenderEvents.BEFORE_GIZMOS.register(context -> draw());
    }

    private static List<BlockPos> find(Minecraft client) {
        var level = client.level;
        List<BlockPos> found = new ArrayList<>();
        BlockPos origin = client.player.blockPosition();
        for (int cx = (origin.getX() >> 4) - 4; cx <= (origin.getX() >> 4) + 4; cx++) {
            for (int cz = (origin.getZ() >> 4) - 4; cz <= (origin.getZ() >> 4) + 4; cz++) {
                if (!level.hasChunk(cx, cz)) continue;
                LevelChunkSection[] sections = level.getChunk(cx, cz).getSections();
                for (int i = 0; i < sections.length; i++) {
                    if (!sections[i].maybeHas(state -> state.is(ModItems.CHALLENGE_RIFT))) continue;
                    int baseY = level.getSectionYFromSectionIndex(i) << 4;
                    for (int n = 0; n < 4096; n++) {
                        int x = n & 15, z = (n >> 4) & 15, y = n >> 8;
                        if (sections[i].getBlockState(x, y, z).is(ModItems.CHALLENGE_RIFT)) {
                            found.add(new BlockPos((cx << 4) + x, baseY + y, (cz << 4) + z));
                        }
                    }
                }
            }
        }
        return found;
    }

    private static void draw() {
        var client = Minecraft.getInstance();
        if (client.level == null || client.player == null) return;
        Vec3 viewer = client.player.getEyePosition();
        for (BlockPos pos : rifts) {
            BlockState state = client.level.getBlockState(pos);
            if (!state.is(ModItems.CHALLENGE_RIFT)) continue;

            Vec3 center = new Vec3(pos.getX() + 0.5, pos.getY() + 1.2, pos.getZ() + 0.5);
            Vec3 toViewer = viewer.subtract(center);
            Vec3 right = new Vec3(toViewer.z, 0, -toViewer.x).normalize();
            // A slow pulse.
            double pixel = SIZE / 32 * (1 + 0.04 * Math.sin((ticks + pos.getX()) * 0.15));
            String art = ChallengeArt.RUNS[state.getValue(RiftBlock.KIND)];
            for (int i = 0; i + 12 <= art.length(); i += 12) {
                int x = Integer.parseInt(art, i, i + 2, 16), y = Integer.parseInt(art, i + 2, i + 4, 16);
                int w = Integer.parseInt(art, i + 4, i + 6, 16);
                int color = 0xFF000000 | Integer.parseInt(art, i + 6, i + 12, 16);
                Vec3 topLeft = center.add(right.scale((x - 16) * pixel)).add(0, (16 - y) * pixel, 0);
                Vec3 across = right.scale(w * pixel), down = new Vec3(0, -pixel, 0);
                Gizmos.rect(topLeft, topLeft.add(down), topLeft.add(down).add(across), topLeft.add(across),
                        GizmoStyle.fill(color));
            }
        }
    }
}
