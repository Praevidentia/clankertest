package com.example.dodgeroll.client;

import com.example.dodgeroll.DodgeRoll;
import com.example.dodgeroll.ParryPayload;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvent;

final class ParryFlash {
    private static final int FLASH_TICKS = 6;
    private static final SoundEvent SOUND = SoundEvent.createVariableRangeEvent(DodgeRoll.id("parry"));
    private static int remaining;

    static void register() {
        ClientPlayNetworking.registerGlobalReceiver(ParryPayload.TYPE,
                (payload, context) -> {
                    remaining = FLASH_TICKS;
                    context.client().getSoundManager().play(SimpleSoundInstance.forUI(SOUND, 1.0F, 1.0F));
                });
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (remaining > 0) remaining--;
        });
        HudElementRegistry.addLast(DodgeRoll.id("parry_flash"), (graphics, delta) -> {
            if (remaining <= 0) return;
            int alpha = 200 * remaining / FLASH_TICKS; // fades out
            graphics.fill(0, 0, graphics.guiWidth(), graphics.guiHeight(), alpha << 24 | 0xFFFFFF);
        });
    }
}
