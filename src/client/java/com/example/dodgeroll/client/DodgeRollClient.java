package com.example.dodgeroll.client;

import java.util.HashMap;
import java.util.Map;

import com.example.dodgeroll.DodgeRoll;
import com.example.dodgeroll.RollRequestPayload;
import com.example.dodgeroll.RollStartPayload;
import com.mojang.blaze3d.platform.InputConstants;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.phys.Vec3;

public class DodgeRollClient implements ClientModInitializer {
    private static final double SPEED = 0.45; // blocks per tick; raise for a longer roll

    private static final Map<Integer, Long> ROLLS = new HashMap<>(); // entity id -> start tick
    private static long ticks;
    private static double dirX, dirZ;

    /** 0..1 while the entity is rolling, otherwise -1. */
    public static float progress(int entityId, float partialTick) {
        Long start = ROLLS.get(entityId);
        if (start == null) return -1;
        float p = (ticks - start + partialTick) / DodgeRoll.ROLL_TICKS;
        return p < 1 ? p : -1;
    }

    @Override
    public void onInitializeClient() {
        WallRun.register();
        ParryFlash.register();
        ForceField.register();
        ChallengeRiftRenderer.register();
        DragonClient.register();
        WitherDeathClient.register();
        HauntingEyes.register();
        BeamRenderer.register();
        KeyMapping.Category category = KeyMapping.Category.register(DodgeRoll.id("main"));
        KeyMapping rollKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.dodgeroll.roll", InputConstants.Type.KEYBOARD, InputConstants.KEY_R, category));

        FinisherClient.register(category);

        ClientPlayNetworking.registerGlobalReceiver(RollStartPayload.TYPE, (payload, context) -> {
            ROLLS.put(payload.entityId(), ticks);
            LocalPlayer player = context.client().player;
            if (player != null && player.getId() == payload.entityId()) pickDirection(context.client(), player);
        });

        ClientTickEvents.START_CLIENT_TICK.register(client -> {
            ticks++;
            LocalPlayer player = client.player;
            if (player == null || client.level == null) {
                ROLLS.clear();
                return;
            }
            ROLLS.values().removeIf(start -> ticks - start >= DodgeRoll.ROLL_TICKS);

            while (rollKey.consumeClick()) {
                if (!player.getAbilities().flying && !player.isPassenger() && !player.isSpectator()
                        && ClientPlayNetworking.canSend(RollRequestPayload.TYPE)) {
                    ClientPlayNetworking.send(new RollRequestPayload(player.onGround() ? 0 : 1));
                }
            }

            // Player movement is client-side, so the roller pushes itself.
            if (ROLLS.containsKey(player.getId())) {
                Vec3 v = player.getDeltaMovement();
                player.setDeltaMovement(dirX * SPEED, v.y, dirZ * SPEED);
            }
        });
    }

    /** Roll where the movement keys point, or forward if none are held. */
    private static void pickDirection(Minecraft client, LocalPlayer player) {
        int forward = (client.options.keyUp.isDown() ? 1 : 0) - (client.options.keyDown.isDown() ? 1 : 0);
        int left = (client.options.keyLeft.isDown() ? 1 : 0) - (client.options.keyRight.isDown() ? 1 : 0);
        if (forward == 0 && left == 0) forward = 1;

        double yaw = Math.toRadians(player.getYRot());
        double x = -Math.sin(yaw) * forward + Math.cos(yaw) * left;
        double z = Math.cos(yaw) * forward + Math.sin(yaw) * left;
        double length = Math.sqrt(x * x + z * z);
        dirX = x / length;
        dirZ = z / length;
    }
}
