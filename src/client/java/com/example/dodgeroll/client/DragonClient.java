package com.example.dodgeroll.client;

import com.example.dodgeroll.DodgeRoll;
import com.example.dodgeroll.DragonParts;
import com.example.dodgeroll.DragonPayload;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.phys.Vec3;

/** Everything you see and hear in the second half of the dragon fight. */
public final class DragonClient {
    private static final double RIFT_WIDTH = 60; // blocks
    private static final int RIFT_TICKS = 30;    // to open or close

    private static DragonPayload pose, eye;
    private static int poseAge, eyeAge, flash;
    private static float pitch, roll, flap;
    private static Vec3 rift;
    private static long ticks, riftChanged;
    private static boolean closing;
    private static SoundInstance theme;

    /** Read by the dragon model mixin, in radians. */
    public static float pitch() { return (float) Math.toRadians(pitch); }
    public static float roll() { return (float) Math.toRadians(roll); }

    static void register() {
        ClientPlayNetworking.registerGlobalReceiver(DragonPayload.TYPE,
                (payload, context) -> receive(context.client(), payload));
        ClientTickEvents.END_CLIENT_TICK.register(DragonClient::tick);
        LevelRenderEvents.BEFORE_GIZMOS.register(context -> draw());
        HudElementRegistry.addLast(DodgeRoll.id("dragon_flash"), (graphics, delta) -> {
            if (flash <= 0) return;
            graphics.fill(0, 0, graphics.guiWidth(), graphics.guiHeight(), (flash * 18) << 24 | 0xE0B0FF);
        });
    }

    private static void receive(Minecraft client, DragonPayload p) {
        switch (p.kind()) {
            case DragonPayload.POSE -> {
                pose = p;
                poseAge = 0;
                pitch = p.b();
            }
            case DragonPayload.SPIN -> roll = p.a() % 360;
            case DragonPayload.FLASH -> flash = 8;
            case DragonPayload.RIFT -> {
                boolean justOpened = p.a() == 1;
                if (rift == null || closing) riftChanged = justOpened ? ticks : ticks - RIFT_TICKS;
                rift = new Vec3(p.x(), p.y(), p.z());
                closing = false;
                if (justOpened) {
                    flash = 12;
                    play(client, "riftshatter");
                }
                if (theme == null) theme = play(client, "dragon_theme");
            }
            case DragonPayload.CLOSE -> {
                if (rift != null) {
                    closing = true;
                    riftChanged = ticks;
                }
                stopTheme(client);
                pose = eye = null;
                pitch = roll = 0;
            }
            case DragonPayload.EYE -> {
                eye = p.b() == 0 ? null : p;
                eyeAge = 0;
            }
            default -> {}
        }
    }

    private static SoundInstance play(Minecraft client, String name) {
        SoundInstance sound = SimpleSoundInstance.forUI(
                SoundEvent.createVariableRangeEvent(DodgeRoll.id(name)), 1.0F, 1.0F);
        client.getSoundManager().play(sound);
        return sound;
    }

    private static void stopTheme(Minecraft client) {
        if (theme != null) client.getSoundManager().stop(theme);
        theme = null;
    }

    private static void tick(Minecraft client) {
        if (client.level == null || client.player == null) {
            stopTheme(client);
            pose = eye = null;
            rift = null;
            pitch = roll = 0;
            flash = 0;
            return;
        }
        if (client.isPaused()) return;
        ticks++;
        if (flash > 0) flash--;
        if (eye != null && ++eyeAge > 5) eye = null;
        if (closing && ticks - riftChanged > RIFT_TICKS) rift = null;
        if (rift != null && !closing && ++poseAge > 100) {
            // No updates: we've left the fight.
            rift = null;
            stopTheme(client);
            pitch = roll = 0;
        }
        if (theme != null) client.getMusicManager().stopPlaying(); // no vanilla music over it

        if (pose != null && client.level.getEntity(pose.id()) instanceof EnderDragon dragon) {
            dragon.setOldPosAndRot();
            dragon.setPos(pose.x(), pose.y(), pose.z());
            dragon.setYRot(pose.a());
            // The renderer turns the model using this history, and wings using flap time.
            dragon.flightHistory.record(dragon.getY(), pose.a());
            flap += 0.06F;
            dragon.oFlapTime = flap - 0.06F;
            dragon.flapTime = flap;
            DragonParts.place(dragon, pose.a(), pose.b());
        }
    }

    // ---------------- drawing ----------------

    private static void draw() {
        var player = Minecraft.getInstance().player;
        if (player == null) return;
        Vec3 viewer = player.getEyePosition();
        if (rift != null) drawRift(viewer);
        if (eye != null) drawEye(viewer);
    }

    private static Vec3 rightOf(Vec3 center, Vec3 viewer) {
        Vec3 toViewer = viewer.subtract(center);
        Vec3 right = new Vec3(toViewer.z, 0, -toViewer.x);
        return right.lengthSqr() < 0.01 ? new Vec3(1, 0, 0) : right.normalize();
    }

    private static void drawRift(Vec3 viewer) {
        double open = Math.min(1, (ticks - riftChanged) / (double) RIFT_TICKS);
        if (closing) open = 1 - open;
        if (open <= 0) return;
        Vec3 right = rightOf(rift, viewer);
        Vec3 up = viewer.subtract(rift).normalize().cross(right).normalize();
        // It tears open sideways first, then widens.
        double pixelX = RIFT_WIDTH / RiftArt.SIZE * Math.min(1, open * 2);
        double pixelY = RIFT_WIDTH / RiftArt.SIZE * open * open * (1 + 0.02 * Math.sin(ticks * 0.3));
        String data = RiftArt.RECTS;
        for (int i = 0; i + 9 <= data.length(); i += 9) {
            int x = Integer.parseInt(data, i, i + 2, 16), y = Integer.parseInt(data, i + 2, i + 4, 16);
            int w = Integer.parseInt(data, i + 4, i + 6, 16), h = Integer.parseInt(data, i + 6, i + 8, 16);
            int color = RiftArt.COLORS[Character.digit(data.charAt(i + 8), 16)];
            quad(rift, right, up, (x - 64) * pixelX, (64 - y) * pixelY, w * pixelX, h * pixelY, color);
        }
    }

    /** A rectangle in the billboard's plane; (x, y) is its top left. */
    private static void quad(Vec3 center, Vec3 right, Vec3 up, double x, double y, double w, double h, int color) {
        Vec3 topLeft = center.add(right.scale(x)).add(up.scale(y));
        Vec3 across = right.scale(w), down = up.scale(-h);
        Gizmos.rect(topLeft, topLeft.add(down), topLeft.add(down).add(across), topLeft.add(across),
                GizmoStyle.fill(color));
    }

    private static void drawEye(Vec3 viewer) {
        Vec3 center = new Vec3(0.5, eye.b(), 0.5);
        Vec3 right = rightOf(center, viewer);
        Vec3 up = viewer.subtract(center).normalize().cross(right).normalize();
        double pixel = 0.5 * Math.min(1, 0.15 + eye.a() / 60.0); // grows while charging
        // An Eye of Ender: green ball, pale ring, dark slit pupil.
        for (int y = -8; y < 8; y++) {
            for (int x = -8; x < 8; x++) {
                double d = Math.hypot(x + 0.5, y + 0.5);
                if (d > 8) continue;
                int color = d > 6.5 ? 0xFF0B4D3B : d > 4.5 ? 0xFF2E9E73 : 0xFFB8F28A;
                if (Math.abs(x + 0.5) * 2.6 + Math.abs(y + 0.5) * 0.8 < 4.5) color = 0xFF04140F;
                quad(center, right, up, x * pixel, (y + 1) * pixel, pixel, pixel, color);
            }
        }
        if (eye.a() > 60) {
            Vec3 aim = new Vec3(eye.x(), eye.y(), eye.z());
            prism(center, aim, 0.3, 0xF0D0FFE0);
            prism(center, aim, 0.75, 0x6040FF90);
        }
    }

    private static void prism(Vec3 from, Vec3 to, double size, int color) {
        Vec3 along = to.subtract(from).normalize();
        Vec3 side = along.cross(new Vec3(0, 1, 0.001)).normalize().scale(size);
        Vec3 up = side.cross(along).normalize().scale(size);
        Vec3[] corners = {side.add(up), side.subtract(up), side.scale(-1).subtract(up), up.subtract(side)};
        for (int i = 0; i < 4; i++) {
            Vec3 a = corners[i], b = corners[(i + 1) % 4];
            Gizmos.rect(from.add(a), to.add(a), to.add(b), from.add(b), GizmoStyle.fill(color));
        }
    }
}
