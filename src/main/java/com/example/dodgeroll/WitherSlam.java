package com.example.dodgeroll;

import java.util.ArrayList;
import java.util.List;
import java.util.HashMap;
import java.util.Map;

import com.mojang.serialization.Codec;

import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.Vec3;

/**
 * The Wither's extra behavior. Above half health it blasts nearby players with soul fire;
 * below half it slams, summons skeletons, blights the land and throws faster, blighting skulls.
 */
final class WitherSlam {
    private static final int REPEAT_TICKS = 30 * 20;  // time between slams
    private static final int RISE_TICKS = 12;
    private static final int STAY_TICKS = 20;         // pause on the ground
    private static final int REACH = 3;               // 7 x 7 x 7 around the impact
    private static final int SKELETONS = 3;
    private static final int MAX_SKELETONS = 12;      // nearby, so they don't pile up forever

    // Set once it has been above half health, so the charge-up when summoned doesn't count.
    private static final AttachmentType<Boolean> ARMED =
            AttachmentRegistry.createPersistent(DodgeRoll.id("wither_slam_armed"), Codec.BOOL);

    private static final Map<LivingEntity, Slam> SLAMS = new HashMap<>();
    private static final Map<LivingEntity, Long> NEXT = new HashMap<>();

    private static final int BLAST_COOLDOWN = 10 * 20;
    private static final double BLAST_TRIGGER = 6;    // how close a player has to get
    private static final int FIRE_REACH = 5;          // 11 x 11 x 11
    private static final int FIRE_TICKS = 8 * 20;     // how long the soul fire stays
    private static final int CHARGE_TICKS = 220;      // the vanilla summoning charge-up
    private static final double SKULL_SPEED = 2.2;

    private static final Map<LivingEntity, Integer> CHARGING = new HashMap<>();
    private static final Map<LivingEntity, Long> NEXT_BLAST = new HashMap<>();
    private static final Map<Projectile, Vec3[]> SKULLS = new HashMap<>(); // last position and velocity
    private static final List<Flame> FLAMES = new ArrayList<>();

    private record Flame(ServerLevel level, BlockPos pos, long until) {}

    private static final int ABSORB_COOLDOWN = 15 * 20;
    private static final int ABSORB_MIN_AGE = 8 * 20;    // fresh skeletons get to fight first
    private static final int ABSORB_TICKS = 40;          // time to be dragged in
    private static final float ABSORB_HEAL = 25;         // per skeleton
    private static final double ABSORB_RANGE = 24;

    private static final Map<LivingEntity, Long> NEXT_ABSORB = new HashMap<>();
    private static final Map<Mob, Absorb> ABSORBING = new HashMap<>();

    private static final class Absorb {
        LivingEntity wither;
        int ticks;
    }

    private static final class Slam {
        int ticks;
        int landed = -1;
        double groundY;
    }

    static void register() {
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            for (ServerLevel level : server.getAllLevels()) {
                for (Entity entity : level.getAllEntities()) {
                    if (entity instanceof LivingEntity wither && wither.isAlive() && isType(wither, "wither")
                            && !WitherDeath.isDying(wither)) {
                        health(level, wither);
                        soulBlast(level, wither);
                        watch(level, wither);
                        startAbsorbing(level, wither);
                    } else if (entity instanceof Projectile skull && isType(skull, "wither_skull")) {
                        fastSkull(level, skull);
                    }
                }
                skullImpacts(level);
                absorb(level);
            }
            SLAMS.keySet().removeIf(Entity::isRemoved);
            NEXT.keySet().removeIf(Entity::isRemoved);
            NEXT_BLAST.keySet().removeIf(Entity::isRemoved);
            NEXT_ABSORB.keySet().removeIf(Entity::isRemoved);
            CHARGING.keySet().removeIf(Entity::isRemoved);
            putOutFlames(false);
        });
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
            putOutFlames(true);
            ABSORBING.keySet().forEach(skeleton -> skeleton.setNoAi(false));
            ABSORBING.clear();
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
            SLAMS.clear();
            NEXT.clear();
            NEXT_BLAST.clear();
            CHARGING.clear();
            SKULLS.clear();
            NEXT_ABSORB.clear();
        });
    }

    private static boolean isType(Entity entity, String name) {
        return BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).getPath().equals(name);
    }

    /** 450, 600 or 750 health on easy, normal and hard. */
    private static void health(ServerLevel level, LivingEntity wither) {
        AttributeInstance max = wither.getAttribute(Attributes.MAX_HEALTH);
        double target = switch (level.getDifficulty()) {
            case EASY -> 450;
            case HARD -> 750;
            default -> 600;
        };
        if (max != null && max.getBaseValue() != target) {
            float fraction = wither.getHealth() / wither.getMaxHealth();
            max.setBaseValue(target);
            wither.setHealth((float) (fraction * target));
            // Just summoned: it still has to charge up to the new, higher total.
            if (wither.tickCount < 40 && fraction < 0.4F) CHARGING.put(wither, CHARGE_TICKS);
        }
        Integer left = CHARGING.get(wither);
        if (left == null) return;
        // Vanilla heals 220 while charging; this makes up the rest.
        float extra = (float) Math.max(0, wither.getMaxHealth() * 2 / 3 - 220) / CHARGE_TICKS;
        wither.setHealth(Math.min(wither.getMaxHealth(), wither.getHealth() + extra));
        if (left <= 1) CHARGING.remove(wither);
        else CHARGING.put(wither, left - 1);
    }

    /** First phase: getting too close sets off a burst of soul fire. */
    private static void soulBlast(ServerLevel level, LivingEntity wither) {
        if (wither.tickCount < CHARGE_TICKS || CHARGING.containsKey(wither)
                || wither.getHealth() <= wither.getMaxHealth() / 2
                || level.getGameTime() < NEXT_BLAST.getOrDefault(wither, 0L)) return;
        List<ServerPlayer> close = level.players().stream()
                .filter(p -> p.isAlive() && !p.isCreative() && !p.isSpectator()
                        && p.distanceTo(wither) <= BLAST_TRIGGER)
                .toList();
        if (close.isEmpty()) return;
        NEXT_BLAST.put(wither, level.getGameTime() + BLAST_COOLDOWN);

        Vec3 middle = wither.getBoundingBox().getCenter();
        FinisherEffects.sound(level, middle, "entity.blaze.shoot", 0.5F);
        // Points spread evenly over a sphere, in three shells.
        for (int i = 0; i < 300; i++) {
            double y = 1 - 2 * (i + 0.5) / 300;
            double ring = Math.sqrt(1 - y * y);
            double angle = i * 2.39996;
            double radius = 2 + 1.75 * (i % 3);
            level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, middle.x + Math.cos(angle) * ring * radius,
                    middle.y + y * radius, middle.z + Math.sin(angle) * ring * radius, 1, 0, 0, 0, 0.02);
        }

        for (ServerPlayer player : close) {
            Vec3 away = player.position().subtract(wither.position()).multiply(1, 0, 1);
            away = away.lengthSqr() < 0.01 ? new Vec3(1, 0, 0) : away.normalize();
            player.setDeltaMovement(away.x * 2.0, 0.8, away.z * 2.0);
            player.syncVelocity = true;
            player.igniteForSeconds(6);
        }

        BlockPos center = wither.blockPosition();
        for (BlockPos pos : BlockPos.betweenClosed(center.offset(-FIRE_REACH, -FIRE_REACH, -FIRE_REACH),
                center.offset(FIRE_REACH, FIRE_REACH, FIRE_REACH))) {
            if (!level.isEmptyBlock(pos)
                    || !level.getBlockState(pos.below()).isFaceSturdy(level, pos.below(), Direction.UP)) continue;
            // No neighbor updates, so it can sit on any block until we remove it.
            level.setBlock(pos, Blocks.SOUL_FIRE.defaultBlockState(), 2 | 16);
            FLAMES.add(new Flame(level, pos.immutable(), level.getGameTime() + FIRE_TICKS));
        }
    }

    private static void putOutFlames(boolean all) {
        FLAMES.removeIf(flame -> {
            if (!all && flame.level().getGameTime() < flame.until()) return false;
            if (flame.level().getBlockState(flame.pos()).is(Blocks.SOUL_FIRE)) {
                flame.level().setBlock(flame.pos(), Blocks.AIR.defaultBlockState(), 2 | 16);
            }
            return true;
        });
    }

    /** Second phase skulls are kept at high speed and remembered for their impact. */
    private static void fastSkull(ServerLevel level, Projectile skull) {
        if (!SKULLS.containsKey(skull)) {
            if (!(skull.getOwner() instanceof LivingEntity owner) || !isType(owner, "wither")
                    || WitherDeath.isDying(owner) // the death spray behaves normally
                    || owner.getHealth() > owner.getMaxHealth() / 2
                    || !owner.getAttachedOrElse(ARMED, false)) return;
        }
        Vec3 velocity = skull.getDeltaMovement();
        if (velocity.lengthSqr() > 1.0E-4) {
            velocity = velocity.normalize().scale(SKULL_SPEED);
            skull.setDeltaMovement(velocity);
            skull.syncVelocity = true;
        }
        SKULLS.put(skull, new Vec3[] {skull.position(), velocity});
    }

    private static void skullImpacts(ServerLevel level) {
        SKULLS.entrySet().removeIf(entry -> {
            Projectile skull = entry.getKey();
            if (skull.level() != level || !skull.isRemoved()) return false;
            Vec3 from = entry.getValue()[0];
            if (!level.isLoaded(BlockPos.containing(from))) return true;
            Vec3 hit = level.clip(new ClipContext(from, from.add(entry.getValue()[1].scale(1.5)),
                    ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, skull)).getLocation();
            blight(level, BlockPos.containing(hit), 1); // 3 x 3 x 3
            return true;
        });
    }

    /** Phase two: drags nearby Wither Skeletons in to heal, never past half health. */
    private static void startAbsorbing(ServerLevel level, LivingEntity wither) {
        if (!wither.getAttachedOrElse(ARMED, false) || SLAMS.containsKey(wither)
                || wither.getHealth() >= wither.getMaxHealth() / 2 - 1
                || level.getGameTime() < NEXT_ABSORB.getOrDefault(wither, 0L)) return;

        List<Mob> skeletons = level.getEntitiesOfClass(Mob.class, wither.getBoundingBox().inflate(ABSORB_RANGE),
                e -> isType(e, "wither_skeleton") && e.isAlive() && e.tickCount >= ABSORB_MIN_AGE
                        && !ABSORBING.containsKey(e));
        if (skeletons.isEmpty()) return;
        NEXT_ABSORB.put(wither, level.getGameTime() + ABSORB_COOLDOWN);
        FinisherEffects.sound(level, wither.position(), "entity.wither.ambient", 1.4F);
        for (Mob skeleton : skeletons) {
            Absorb absorb = new Absorb();
            absorb.wither = wither;
            skeleton.setNoAi(true);
            ABSORBING.put(skeleton, absorb);
        }
    }

    private static void absorb(ServerLevel level) {
        ABSORBING.entrySet().removeIf(entry -> {
            Mob skeleton = entry.getKey();
            if (skeleton.level() != level) return skeleton.isRemoved();
            Absorb absorb = entry.getValue();
            LivingEntity wither = absorb.wither;
            // Killing the skeleton on the way denies the heal.
            if (!skeleton.isAlive() || skeleton.isRemoved()) return true;
            if (!wither.isAlive() || wither.isRemoved() || WitherDeath.isDying(wither)) {
                skeleton.setNoAi(false);
                return true;
            }

            Vec3 from = skeleton.position();
            Vec3 to = wither.getBoundingBox().getCenter().add(0, -1, 0);
            int left = ABSORB_TICKS - absorb.ticks++;
            Vec3 next = from.add(to.subtract(from).scale(1.0 / Math.max(1, left)));
            skeleton.teleportTo(next.x, next.y, next.z);
            level.sendParticles(ParticleTypes.SOUL, next.x, next.y + 1.2, next.z, 2, 0.2, 0.5, 0.2, 0.02);

            if (left > 1 && from.distanceTo(to) > 1.5) return false;
            float half = wither.getMaxHealth() / 2;
            if (wither.getHealth() < half) wither.setHealth(Math.min(half, wither.getHealth() + ABSORB_HEAL));
            level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, to.x, to.y + 1, to.z, 20, 0.5, 0.5, 0.5, 0.05);
            FinisherEffects.sound(level, to, "entity.wither.shoot", 0.5F);
            skeleton.discard();
            return true;
        });
    }

    private static void watch(ServerLevel level, LivingEntity wither) {
        Slam slam = SLAMS.get(wither);
        if (slam != null) {
            if (tick(level, wither, slam)) SLAMS.remove(wither);
            return;
        }
        if (wither.getHealth() > wither.getMaxHealth() / 2) {
            wither.setAttached(ARMED, true);
            NEXT.remove(wither);
            return;
        }
        if (!wither.getAttachedOrElse(ARMED, false) || level.getGameTime() < NEXT.getOrDefault(wither, 0L)) return;

        BlockPos ground = groundBelow(level, wither.blockPosition());
        if (ground == null) return; // over the void: wait
        Slam started = new Slam();
        started.groundY = ground.getY();
        SLAMS.put(wither, started);
        NEXT.put(wither, level.getGameTime() + REPEAT_TICKS);
        FinisherEffects.sound(level, wither.position(), "entity.wither.ambient", 0.6F);
    }

    /** The first free block above solid ground, or null. */
    private static BlockPos groundBelow(ServerLevel level, BlockPos from) {
        for (int down = 0; down < 48; down++) {
            BlockPos pos = from.below(down);
            if (!level.getBlockState(pos.below()).getCollisionShape(level, pos.below()).isEmpty()) return pos;
        }
        return null;
    }

    /** Rise, dive, land. Returns true when the slam is over. */
    private static boolean tick(ServerLevel level, LivingEntity wither, Slam slam) {
        slam.ticks++;
        double y = wither.getY();
        if (slam.landed >= 0) {
            y = slam.groundY;
        } else if (slam.ticks <= RISE_TICKS) {
            y += 0.25;
        } else {
            y = Math.max(slam.groundY, y - 1.5);
            if (y == slam.groundY || slam.ticks > RISE_TICKS + 60) {
                slam.landed = slam.ticks;
                impact(level, wither, BlockPos.containing(wither.getX(), slam.groundY, wither.getZ()));
            }
        }
        wither.teleportTo(wither.getX(), y, wither.getZ());
        wither.setDeltaMovement(Vec3.ZERO);
        return slam.landed >= 0 && slam.ticks - slam.landed >= STAY_TICKS;
    }

    private static void impact(ServerLevel level, LivingEntity wither, BlockPos center) {
        FinisherEffects.sound(level, Vec3.atCenterOf(center), "entity.generic.explode", 0.7F);
        level.sendParticles(ParticleTypes.EXPLOSION, center.getX() + 0.5, center.getY() + 0.5, center.getZ() + 0.5,
                12, 2.0, 0.5, 2.0, 0);
        blight(level, center, REACH);
        summon(level, wither, center);
    }

    private static void blight(ServerLevel level, BlockPos center, int reach) {
        // Trees are torn apart.
        for (BlockPos pos : BlockPos.betweenClosed(center.offset(-reach, -reach, -reach),
                center.offset(reach, reach, reach))) {
            BlockState state = level.getBlockState(pos);
            if (state.is(BlockTags.LEAVES) || state.is(BlockTags.LOGS)) level.destroyBlock(pos, true);
        }
        // Soil first, so the new plants have something to stand on.
        for (BlockPos pos : BlockPos.betweenClosed(center.offset(-reach, -reach, -reach),
                center.offset(reach, reach, reach))) {
            if (level.getBlockState(pos).is(Blocks.GRASS_BLOCK)) {
                level.setBlock(pos, Blocks.COARSE_DIRT.defaultBlockState(), 2 | 16);
            }
        }
        for (BlockPos pos : BlockPos.betweenClosed(center.offset(-reach, -reach, -reach),
                center.offset(reach, reach, reach))) {
            BlockState state = level.getBlockState(pos);
            Block replacement;
            if (state.is(Blocks.SHORT_GRASS)) replacement = Blocks.SHORT_DRY_GRASS;
            else if (state.is(Blocks.TALL_GRASS)) replacement = Blocks.TALL_DRY_GRASS;
            else if (isFlower(state)) replacement = Blocks.WITHER_ROSE;
            else continue;

            if (state.getBlock() instanceof DoublePlantBlock) {
                // Handle tall plants from their lower half, removing the top without dropping items.
                if (state.getValue(DoublePlantBlock.HALF) != DoubleBlockHalf.LOWER) continue;
                level.setBlock(pos.above(), Blocks.AIR.defaultBlockState(), 2 | 16);
            }
            level.setBlock(pos, replacement.defaultBlockState(), 2 | 16);
        }
    }

    private static boolean isFlower(BlockState state) {
        if (state.is(Blocks.WITHER_ROSE)) return false;
        return state.is(BlockTags.SMALL_FLOWERS) || state.is(Blocks.SUNFLOWER) || state.is(Blocks.LILAC)
                || state.is(Blocks.ROSE_BUSH) || state.is(Blocks.PEONY) || state.is(Blocks.PITCHER_PLANT)
                || state.is(Blocks.WILDFLOWERS) || state.is(Blocks.PINK_PETALS);
    }

    private static void summon(ServerLevel level, LivingEntity wither, BlockPos center) {
        int nearby = level.getEntitiesOfClass(LivingEntity.class, wither.getBoundingBox().inflate(32),
                e -> isType(e, "wither_skeleton")).size();
        int wanted = Math.min(SKELETONS, MAX_SKELETONS - nearby);

        for (int i = 0; i < wanted; i++) {
            BlockPos spot = center;
            for (int attempt = 0; attempt < 20; attempt++) {
                BlockPos tried = groundBelow(level, center.offset(
                        level.getRandom().nextInt(9) - 4, 3, level.getRandom().nextInt(9) - 4));
                // Wither Skeletons need three blocks of headroom.
                if (tried != null && level.isEmptyBlock(tried.above()) && level.isEmptyBlock(tried.above(2))) {
                    spot = tried;
                    break;
                }
            }
            Entity skeleton = BuiltInRegistries.ENTITY_TYPE
                    .getValue(Identifier.withDefaultNamespace("wither_skeleton"))
                    .create(level, EntitySpawnReason.MOB_SUMMONED);
            if (!(skeleton instanceof LivingEntity living)) return;
            living.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.STONE_SWORD));
            living.setPos(spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5);
            level.addFreshEntity(living);
        }
    }
}
