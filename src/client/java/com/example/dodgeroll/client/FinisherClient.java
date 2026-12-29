package com.example.dodgeroll.client;

import java.util.HashMap;
import java.util.Map;

import com.example.dodgeroll.DodgeRoll;
import com.example.dodgeroll.FinisherChoosePayload;
import com.example.dodgeroll.FinisherPlayPayload;
import com.example.dodgeroll.FinisherPromptPayload;
import com.example.dodgeroll.FinisherType;
import com.mojang.blaze3d.platform.InputConstants;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

public final class FinisherClient {
    private static final Map<Integer, Long> SWINGS = new HashMap<>();   // player id -> start
    private static final Map<Integer, Long> VICTIMS = new HashMap<>();  // mob id -> start
    private static final Map<Integer, FinisherType> KINDS = new HashMap<>(); // player and mob ids
    private static long ticks, promptUntil;
    private static int targetId = -1;

    static void register(KeyMapping.Category category) {
        KeyMapping key = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.dodgeroll.finisher", InputConstants.Type.KEYBOARD, InputConstants.KEY_G, category));

        ClientPlayNetworking.registerGlobalReceiver(FinisherPromptPayload.TYPE,
                (payload, context) -> promptUntil = payload.mobId() < 0 ? 0 : ticks + 100);
        ClientPlayNetworking.registerGlobalReceiver(FinisherPlayPayload.TYPE, (payload, context) -> {
            FinisherType type = FinisherType.values()[payload.kind()];
            KINDS.put(payload.playerId(), type);
            KINDS.put(payload.mobId(), type);
            SWINGS.put(payload.playerId(), ticks);
            VICTIMS.put(payload.mobId(), ticks);
            var player = context.client().player;
            if (player != null && player.getId() == payload.playerId()) {
                promptUntil = 0;
                targetId = payload.mobId();
            }
        });

        ClientTickEvents.START_CLIENT_TICK.register(client -> {
            ticks++;
            if (client.level == null) {
                SWINGS.clear();
                VICTIMS.clear();
                KINDS.clear();
                promptUntil = 0;
                return;
            }
            SWINGS.entrySet().removeIf(e -> ticks - e.getValue() >= kind(e.getKey()).length);
            if (client.player != null && SWINGS.containsKey(client.player.getId())) perform(client);
            VICTIMS.values().removeIf(start -> ticks - start >= 60);
            while (key.consumeClick()) {
                if (ticks < promptUntil) ClientPlayNetworking.send(new FinisherChoosePayload(0));
            }
        });

        HudElementRegistry.addLast(DodgeRoll.id("finisher_prompt"), (graphics, delta) -> {
            if (ticks >= promptUntil) return;
            Component text = Component.literal("[")
                    .append(key.getTranslatedKeyMessage())
                    .append("] Finisher    [Left-click] Kill");
            graphics.centeredText(Minecraft.getInstance().font, text,
                    graphics.guiWidth() / 2, graphics.guiHeight() / 2 + 20, 0xFFFFD040);
        });
    }

    public static FinisherType kind(int entityId) {
        return KINDS.getOrDefault(entityId, FinisherType.AXE);
    }

    /** Keeps the performer facing the victim, and still unless the finisher moves them. */
    private static void perform(Minecraft client) {
        var player = client.player;
        var target = client.level.getEntity(targetId);
        if (target != null) {
            double x = target.getX() - player.getX(), z = target.getZ() - player.getZ();
            double y = target.getEyeY() - player.getEyeY();
            if (x * x + z * z > 0.25) player.setYRot((float) Math.toDegrees(Math.atan2(-x, z)));
            player.setXRot((float) -Math.toDegrees(Math.atan2(y, Math.sqrt(x * x + z * z))));
        }
        FinisherType type = kind(player.getId());
        if (type == FinisherType.AXE || type == FinisherType.SWORD) {
            player.setDeltaMovement(0, player.getDeltaMovement().y, 0);
        }
    }

    /** 0..1 while the player is performing a finisher, otherwise -1. */
    public static float swing(int playerId, float partialTick) {
        Long start = SWINGS.get(playerId);
        if (start == null) return -1;
        float p = (ticks - start + partialTick) / kind(playerId).length;
        return p < 1 ? p : -1;
    }

    public static boolean headless(int mobId) {
        Long start = VICTIMS.get(mobId);
        return start != null && kind(mobId) == FinisherType.AXE && ticks - start >= FinisherType.AXE.killAt;
    }
}
