package com.example.dodgeroll;

import java.util.List;

import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.component.CustomModelData;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * A bow that fires a beam, powered by one Void Crystal per shot.
 * Carrying an Overcharged Void Crystal switches it to the overcharged shot.
 */
public class DecimatorItem extends BowItem {
    private static final int TICKS_PER_STAGE = 40;       // 2 s
    private static final double RANGE = 64;
    private static final double[] WIDTH = {0.15, 0.4, 0.9, 2.0}; // hit radius; last is overcharged
    private static final int OVERCHARGED = 4;
    private static final float BLAST_POWER = 6.0F;       // TNT is 4

    public DecimatorItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        if (!player.hasInfiniteMaterials() && findCrystal(player, ModItems.VOID_CRYSTAL) == null
                && findCrystal(player, ModItems.OVERCHARGED_VOID_CRYSTAL) == null) return InteractionResult.FAIL;
        player.startUsingItem(hand);
        return InteractionResult.CONSUME;
    }

    @Override
    public boolean releaseUsing(ItemStack stack, Level level, LivingEntity entity, int remaining) {
        if (!(entity instanceof Player player)) return false;
        int stage = Math.min(3, (getUseDuration(stack, entity) - remaining) / TICKS_PER_STAGE);
        if (stage < 1) return false; // not charged enough: nothing is used

        ItemStack crystal = findCrystal(player, ModItems.OVERCHARGED_VOID_CRYSTAL);
        if (crystal != null) {
            if (stage < 3) return false; // overcharged needs a full 6 second charge
            stage = OVERCHARGED;
        } else {
            crystal = findCrystal(player, ModItems.VOID_CRYSTAL);
        }
        if (crystal == null && !player.hasInfiniteMaterials()) return false;
        if (!(level instanceof ServerLevel server) || !(player instanceof ServerPlayer shooter)) return true;

        if (!player.hasInfiniteMaterials()) crystal.shrink(1);
        fire(server, shooter, stage);
        // 5, 10 or 15 s, and 60 s when overcharged
        player.getCooldowns().addCooldown(stack, stage == OVERCHARGED ? 1200 : stage * 100);
        stack.hurtAndBreak(1, player, player.getUsedItemHand());
        return true;
    }

    // Switches the texture while an overcharged crystal is being carried.
    @Override
    public void inventoryTick(ItemStack stack, ServerLevel level, Entity entity, EquipmentSlot slot) {
        if (!(entity instanceof Player player) || player.isUsingItem()) return;
        boolean charged = findCrystal(player, ModItems.OVERCHARGED_VOID_CRYSTAL) != null;
        CustomModelData data = new CustomModelData(List.of(), List.of(charged), List.of(), List.of());
        if (!data.equals(stack.get(DataComponents.CUSTOM_MODEL_DATA))) {
            stack.set(DataComponents.CUSTOM_MODEL_DATA, data);
        }
    }

    private static ItemStack findCrystal(Player player, Item type) {
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            ItemStack stack = player.getInventory().getItem(i);
            if (stack.is(type)) return stack;
        }
        return null;
    }

    private static void fire(ServerLevel level, ServerPlayer player, int stage) {
        Vec3 eye = player.getEyePosition();
        Vec3 look = player.getLookAngle();
        // Stops at the first solid block; passes through every creature before it.
        HitResult wall = level.clip(new ClipContext(eye, eye.add(look.scale(RANGE)),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
        Vec3 end = wall.getLocation();
        double width = WIDTH[stage - 1];

        Vec3 firstHit = null;
        for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class,
                new AABB(eye, end).inflate(width + 1), e -> e != player && e.isAlive())) {
            AABB box = target.getBoundingBox().inflate(width);
            if (box.contains(eye) || box.clip(eye, end).isPresent()) {
                Vec3 middle = target.getBoundingBox().getCenter();
                if (firstHit == null || middle.distanceToSqr(eye) < firstHit.distanceToSqr(eye)) firstHit = middle;
                // 5, 10, 15 or (overcharged) 50 hearts; armor doesn't reduce it.
                target.hurtServer(level, level.damageSources().indirectMagic(player, player),
                        stage == OVERCHARGED ? 100.0F : stage * 10.0F);
            }
        }

        if (stage == OVERCHARGED) {
            // Explode where the beam meets a block, or else on the first creature it struck.
            Vec3 blast = wall.getType() != HitResult.Type.MISS ? end : firstHit;
            if (blast != null) {
                // The shooter is the source, so the blast itself doesn't hurt them. The fire still can.
                level.explode(player, blast.x, blast.y, blast.z, BLAST_POWER, true, Level.ExplosionInteraction.TNT);
            }
            level.playSound(null, player.blockPosition(),
                    SoundEvent.createVariableRangeEvent(DodgeRoll.id("decimator_overcharge")),
                    SoundSource.PLAYERS, 4.0F, 1.0F);
        } else {
            FinisherEffects.sound(level, player.position(), "entity.wither.spawn", 1.0F);
        }
        // Start the visual a little below the eyes so the shooter can see it.
        BeamPayload beam = new BeamPayload(eye.add(look).add(0, -0.35, 0), end, stage);
        send(player, beam);
        for (ServerPlayer other : PlayerLookup.tracking(player)) {
            if (other != player) send(other, beam);
        }
    }

    private static void send(ServerPlayer to, BeamPayload beam) {
        if (ServerPlayNetworking.canSend(to, BeamPayload.TYPE)) ServerPlayNetworking.send(to, beam);
    }
}
