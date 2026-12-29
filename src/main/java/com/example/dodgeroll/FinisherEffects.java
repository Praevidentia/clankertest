package com.example.dodgeroll;

import java.util.ArrayList;
import java.util.List;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** The server side of each finisher: movement, sounds, particles and props. */
final class FinisherEffects {
    private record Crack(ServerLevel level, BlockPos pos, int id, long until) {}
    private record Prop(ItemEntity entity, long until) {}

    private static final List<Crack> CRACKS = new ArrayList<>();
    private static final List<Prop> PROPS = new ArrayList<>();
    private static int nextCrackId = -1000; // negative so it never matches a real entity

    static {
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            CRACKS.removeIf(crack -> {
                if (crack.level().getGameTime() < crack.until()) return false;
                crack.level().destroyBlockProgress(crack.id(), crack.pos(), -1);
                return true;
            });
            PROPS.removeIf(prop -> {
                if (prop.entity().level().getGameTime() < prop.until()) return false;
                prop.entity().discard();
                return true;
            });
        });
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
            PROPS.forEach(prop -> prop.entity().discard());
            PROPS.clear();
            CRACKS.clear();
        });
    }

    static void sound(ServerLevel level, Vec3 at, String name, float pitch) {
        level.playSound(null, BlockPos.containing(at), SoundEvent.createVariableRangeEvent(
                Identifier.withDefaultNamespace(name)), SoundSource.PLAYERS, 1.0F, pitch);
    }

    static void tick(FinisherType type, ServerPlayer player, LivingEntity victim, int t) {
        ServerLevel level = (ServerLevel) victim.level();
        Vec3 chest = victim.position().add(0, victim.getBbHeight() * 0.6, 0);
        Vec3 toward = victim.position().subtract(player.position()).multiply(1, 0, 1);
        double distance = toward.length();
        Vec3 ahead = distance < 0.01 ? Vec3.ZERO : toward.scale(1 / distance);

        switch (type) {
            case SWORD -> {
                if (t >= 6 && t <= 26 && (t - 6) % 5 == 0) {
                    level.sendParticles(ParticleTypes.CRIT, chest.x, chest.y, chest.z, 12, 0.2, 0.3, 0.2, 0.2);
                    sound(level, chest, "entity.player.attack.strong", 0.9F + t / 60F);
                }
            }
            case TRIDENT -> {
                if (t == 2) {
                    push(player, new Vec3(0, 1.1, 0));
                    sound(level, player.position(), "item.trident.riptide_1", 1);
                }
                if (t >= 12 && t <= 20) push(player, new Vec3(0, 0.04, 0)); // hang in the air
                if (t == 18) {
                    Vec3 from = player.getEyePosition();
                    prop(level, from, Items.TRIDENT, chest.subtract(from).scale(1.0 / 8), 8);
                    sound(level, from, "item.trident.throw", 1);
                }
                if (t == FinisherType.TRIDENT.killAt) {
                    var bolt = BuiltInRegistries.ENTITY_TYPE.getValue(Identifier.withDefaultNamespace("lightning_bolt"))
                            .create(level, EntitySpawnReason.TRIGGERED);
                    if (bolt instanceof LightningBolt lightning) {
                        lightning.setVisualOnly(true); // no fire or splash damage
                        lightning.setPos(victim.getX(), victim.getY(), victim.getZ());
                        level.addFreshEntity(lightning);
                    }
                }
            }
            case MACE -> {
                if (t == 2) push(player, ahead.scale(distance / 16).add(0, 1.2, 0));
                if (t == 15) push(player, ahead.scale(0.15).add(0, -1.6, 0));
                if (t == FinisherType.MACE.killAt) {
                    sound(level, victim.position(), "item.mace.smash_ground_heavy", 1);
                    crackGround(level, victim.blockPosition());
                }
            }
            case SPEAR -> {
                if (t >= 1 && t <= 9) push(player, ahead.scale(-0.3).add(0, player.getDeltaMovement().y, 0));
                if (t >= 14 && t < FinisherType.SPEAR.killAt) {
                    // Stop just short of the victim.
                    double speed = Math.clamp((distance - 1.2) / 2, 0.0, 0.9);
                    push(player, ahead.scale(speed).add(0, player.getDeltaMovement().y, 0));
                }
                if (t == 14) sound(level, player.position(), "entity.player.attack.knockback", 0.8F);
                if (t == FinisherType.SPEAR.killAt) {
                    push(player, Vec3.ZERO);
                    sound(level, chest, "item.trident.hit", 0.8F);
                    level.sendParticles(ParticleTypes.CRIT, chest.x, chest.y, chest.z, 30, 0.2, 0.3, 0.2, 0.5);
                }
            }
            case RANGED -> {
                if (t == 6 || t == 12 || t == 18) shoot(level, player.getEyePosition(), chest);
                if (t == 24) push(player, new Vec3(0, 0.75, 0));
                if (t == 36) shoot(level, player.getEyePosition(), victim.getEyePosition());
            }
            default -> {}
        }
    }

    private static void push(ServerPlayer player, Vec3 velocity) {
        player.setDeltaMovement(velocity);
        player.syncVelocity = true;
    }

    private static void shoot(ServerLevel level, Vec3 from, Vec3 to) {
        Vec3 line = to.subtract(from);
        for (int i = 1; i <= 12; i++) {
            Vec3 point = from.add(line.scale(i / 12.0));
            level.sendParticles(ParticleTypes.CRIT, point.x, point.y, point.z, 1, 0, 0, 0, 0);
        }
        prop(level, from, Items.ARROW, line.scale(1.0 / 3), 3);
        sound(level, from, "entity.arrow.shoot", 1);
        sound(level, to, "entity.arrow.hit", 1);
    }

    /** A flying item that's only for show: it can't be picked up and soon vanishes. */
    private static void prop(ServerLevel level, Vec3 from, net.minecraft.world.item.Item item, Vec3 velocity, int life) {
        ItemEntity entity = new ItemEntity(level, from.x, from.y, from.z, new ItemStack(item));
        entity.setDeltaMovement(velocity);
        entity.setNoGravity(true);
        entity.setNeverPickUp();
        level.addFreshEntity(entity);
        PROPS.add(new Prop(entity, level.getGameTime() + life));
    }

    /** Draws the mining crack overlay on the ground. No blocks are actually damaged. */
    private static void crackGround(ServerLevel level, BlockPos center) {
        for (BlockPos column : BlockPos.betweenClosed(center.offset(-3, 0, -3), center.offset(3, 0, 3))) {
            double distance = Math.sqrt(column.distSqr(center));
            if (distance > 3.5) continue;
            for (int dy = 0; dy >= -2; dy--) {
                BlockPos pos = column.offset(0, dy, 0);
                BlockState state = level.getBlockState(pos);
                if (state.isAir() || !level.getBlockState(pos.above()).getCollisionShape(level, pos.above()).isEmpty()) continue;
                int id = nextCrackId--;
                level.destroyBlockProgress(id, pos, Math.max(1, 8 - (int) (distance * 2)));
                level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, state),
                        pos.getX() + 0.5, pos.getY() + 1.1, pos.getZ() + 0.5, 6, 0.3, 0.1, 0.3, 0.1);
                CRACKS.add(new Crack(level, pos, id, level.getGameTime() + 100));
                break;
            }
        }
    }
}
