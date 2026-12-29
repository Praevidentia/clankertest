package com.example.dodgeroll.client;

import java.util.ArrayList;
import java.util.List;

import com.example.dodgeroll.BeamPayload;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.world.phys.Vec3;

/** Magenta beacon-style beam: a bright core inside a see-through glow. */
final class BeamRenderer {
    private static final int LIFE = 12;      // ticks
    private static final int BIG_LIFE = 40;  // overcharged
    private static final double[] SIZE = {0.08, 0.22, 0.55, 1.6}; // half width; last is overcharged

    private record Beam(BeamPayload data, long end) {}

    private static final List<Beam> BEAMS = new ArrayList<>();
    private static long ticks;

    static void register() {
        ClientPlayNetworking.registerGlobalReceiver(BeamPayload.TYPE,
                (payload, context) -> BEAMS.add(new Beam(payload, ticks + life(payload))));
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            ticks++;
            if (client.level == null) BEAMS.clear();
            else BEAMS.removeIf(beam -> ticks >= beam.end());
        });
        LevelRenderEvents.BEFORE_GIZMOS.register(context -> {
            for (Beam beam : BEAMS) {
                double fade = (double) (beam.end() - ticks) / life(beam.data());
                double size = SIZE[beam.data().stage() - 1] * (0.4 + 0.6 * fade);
                prism(beam.data().from(), beam.data().to(), size * 0.45, 0xF0FFB0FF);
                prism(beam.data().from(), beam.data().to(), size, 0x70FF00FF);
            }
        });
    }

    private static int life(BeamPayload beam) {
        return beam.stage() == 4 ? BIG_LIFE : LIFE;
    }

    private static void prism(Vec3 from, Vec3 to, double size, int color) {
        Vec3 along = to.subtract(from).normalize();
        Vec3 side = along.cross(Math.abs(along.y) > 0.99 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0))
                .normalize().scale(size);
        Vec3 up = side.cross(along).normalize().scale(size);
        Vec3[] corners = {side.add(up), side.subtract(up), side.scale(-1).subtract(up), up.subtract(side)};
        GizmoStyle style = GizmoStyle.fill(color);
        for (int i = 0; i < 4; i++) {
            Vec3 a = corners[i], b = corners[(i + 1) % 4];
            Gizmos.rect(from.add(a), to.add(a), to.add(b), from.add(b), style);
        }
    }
}
