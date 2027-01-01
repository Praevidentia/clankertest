package com.example.dodgeroll.client;

import java.util.HashMap;
import java.util.Map;

import com.example.dodgeroll.DodgeRoll;
import com.example.dodgeroll.WitherDeathPayload;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/** Light beams and tilt while the Wither dies, then the white flash and screen shake. */
public final class WitherDeathClient {
    private static final int BEAMS = 28;
    private static final SoundEvent DEATH_SOUND = SoundEvent.createVariableRangeEvent(DodgeRoll.id("wither_death"));
    private static final int WHITE_TICKS = 12;  // fully white
    private static final int FADE_TICKS = 60;   // fading back in, still shaking

    private static final Map<Integer, Long> DYING = new HashMap<>(); // wither id -> start
    private static long ticks, flashStart = -1000;

    static void register() {
        ClientPlayNetworking.registerGlobalReceiver(WitherDeathPayload.TYPE, (payload, context) -> {
            if (payload.exploded() == 0) {
                DYING.put(payload.entityId(), ticks);
            } else {
                DYING.remove(payload.entityId());
                flashStart = ticks;
                context.client().getSoundManager().play(SimpleSoundInstance.forUI(DEATH_SOUND, 1.0F, 1.0F));
            }
        });
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (client.isPaused()) return;
            ticks++;
            if (client.level == null) {
                DYING.clear();
                flashStart = -1000;
            }
            DYING.values().removeIf(start -> ticks - start > 400); // safety net
        });
        LevelRenderEvents.BEFORE_GIZMOS.register(context -> beams());
        HudElementRegistry.addLast(DodgeRoll.id("wither_flash"), (graphics, delta) -> {
            long age = ticks - flashStart;
            if (age >= WHITE_TICKS + FADE_TICKS) return;
            int alpha = age < WHITE_TICKS ? 255 : (int) (255 * (WHITE_TICKS + FADE_TICKS - age) / FADE_TICKS);
            graphics.fill(0, 0, graphics.guiWidth(), graphics.guiHeight(), alpha << 24 | 0xFFFFFF);
        });
    }

    /** How far the dying Wither leans back, in degrees. */
    public static float tilt(int entityId, float partialTick) {
        Long start = DYING.get(entityId);
        return start == null ? 0 : Math.min(25, (ticks - start + partialTick) * 0.4F);
    }

    /** Camera shake in degrees, dying away as the screen fades back in. */
    public static float shake(float partialTick) {
        float age = ticks - flashStart + partialTick;
        float total = WHITE_TICKS + FADE_TICKS;
        return age >= total ? 0 : 3.0F * (1 - age / total);
    }

    private static void beams() {
        var level = Minecraft.getInstance().level;
        if (level == null) return;
        for (var entry : DYING.entrySet()) {
            Entity wither = level.getEntity(entry.getKey());
            if (wither == null) continue;
            long age = ticks - entry.getValue();
            Vec3 middle = wither.getBoundingBox().getCenter();
            // More and longer beams as time goes on, like the Ender Dragon.
            int count = (int) Math.min(BEAMS, 3 + age / 5);
            RandomSource random = RandomSource.create(entry.getKey());
            for (int i = 0; i < count; i++) {
                double y = random.nextDouble() * 2 - 1;
                double angle = random.nextDouble() * Math.PI * 2 + age * 0.01;
                double flat = Math.sqrt(1 - y * y);
                Vec3 direction = new Vec3(Math.cos(angle) * flat, y, Math.sin(angle) * flat);
                double length = 3 + random.nextDouble() * 5 + Math.min(6, age * 0.04);
                Vec3 side = direction.cross(new Vec3(0, 1, 0.01)).normalize().scale(length * 0.09);
                Vec3 tip = middle.add(direction.scale(length));
                GizmoStyle style = GizmoStyle.fill(0x70FFFFFF);
                // Two crossed blades, narrow at the body and wide at the end.
                Gizmos.rect(middle, tip.add(side), tip.subtract(side), middle, style);
                Vec3 other = direction.cross(side).normalize().scale(side.length());
                Gizmos.rect(middle, tip.add(other), tip.subtract(other), middle, style);
            }
        }
    }
}
