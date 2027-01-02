package com.example.dodgeroll;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.mojang.serialization.Codec;

import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.enderdragon.phases.EnderDragonPhase;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** The second half of the Ender Dragon fight. */
final class DragonFight {
    private static final AttachmentType<Boolean> SECOND_PHASE =
            AttachmentRegistry.createPersistent(DodgeRoll.id("dragon_second_phase"), Codec.BOOL);
    private static final AttachmentType<Boolean> RIFT_OPENED =
            AttachmentRegistry.createPersistent(DodgeRoll.id("dragon_rift_opened"), Codec.BOOL);

    // Ticks of the opening cinematic.
    private static final int ARRIVED = 60, TILTED = 90, GONE = 115, BLACKOUT = 125, OPENS = 265;
    private static final int THEME_DROP = 300; // 15 s after the rift opens

    private static final Map<EnderDragon, Fight> FIGHTS = new HashMap<>();

    private enum Attack { NONE, RAIN, DIVE, ENDERMEN, TELEPORT, EYE, STUNNED }

    private static final class Fight {
        int ticks;
        boolean open;             // the rift is open and it's fighting
        int sinceOpen;
        Vec3 center;              // top of the exit portal
        Vec3 from;
        Vec3 pos;
        float yaw, pitch;
        double orbit;
        Attack attack = Attack.NONE;
        int attackTicks;
        int cooldown = 60;
        Vec3 dive;
        Vec3 aim;                 // the eye's beam
        final List<Mob> endermen = new ArrayList<>();
    }

    static void register() {
        PayloadTypeRegistry.clientboundPlay().register(DragonPayload.TYPE, DragonPayload.CODEC);

        ServerTickEvents.END_SERVER_TICK.register(server -> {
            ServerLevel end = server.getLevel(Level.END);
            if (end == null) return;
            for (Entity entity : Entities.all(end)) {
                if (entity instanceof EnderDragon dragon && dragon.isAlive() && !FIGHTS.containsKey(dragon)
                        && (dragon.getAttachedOrElse(SECOND_PHASE, false)
                                || dragon.getHealth() <= dragon.getMaxHealth() / 2)
                        && dragon.getHealth() > 1.5F) {
                    begin(end, dragon);
                }
            }
            FIGHTS.entrySet().removeIf(entry -> tick(end, entry.getKey(), entry.getValue()));
        });

        // Nothing can hurt it during the cinematic.
        ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> {
            Fight fight = FIGHTS.get(entity);
            return fight == null || fight.open || source.is(DamageTypeTags.BYPASSES_INVULNERABILITY);
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> FIGHTS.clear());
    }

    private static void begin(ServerLevel level, EnderDragon dragon) {
        Fight fight = new Fight();
        int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING, 0, 0);
        fight.center = new Vec3(0.5, y, 0.5);
        fight.from = fight.pos = dragon.position();
        fight.yaw = dragon.getYRot();
        // Out of any perching phase, so damage and death behave normally.
        dragon.getPhaseManager().setPhase(EnderDragonPhase.HOLDING_PATTERN);
        dragon.setNoAi(true);
        dragon.setAttached(SECOND_PHASE, true);
        // After a reload in the middle of the fight, skip straight back into it.
        if (dragon.getAttachedOrElse(RIFT_OPENED, false)) {
            fight.open = true;
            fight.sinceOpen = THEME_DROP;
        }
        FIGHTS.put(dragon, fight);
    }

    private static boolean tick(ServerLevel level, EnderDragon dragon, Fight fight) {
        if (dragon.isRemoved() || dragon.level() != level) return true;
        if (dragon.getHealth() <= 1.5F) { // beaten: hand it back for the normal death
            send(level, new DragonPayload(DragonPayload.CLOSE, dragon.getId(), 0, 0, 0, 0, 0));
            dragon.setNoAi(false);
            dragon.getPhaseManager().setPhase(EnderDragonPhase.DYING);
            return true;
        }
        fight.ticks++;
        if (fight.open) combat(level, dragon, fight);
        else cinematic(level, dragon, fight);

        dragon.teleportTo(fight.pos.x, fight.pos.y, fight.pos.z);
        dragon.setYRot(fight.yaw);
        dragon.setDeltaMovement(Vec3.ZERO);
        DragonParts.place(dragon, fight.yaw, fight.pitch);
        send(level, new DragonPayload(DragonPayload.POSE, dragon.getId(),
                fight.pos.x, fight.pos.y, fight.pos.z, fight.yaw, fight.pitch));
        return false;
    }

    // ---------------- the cinematic ----------------

    private static void cinematic(ServerLevel level, EnderDragon dragon, Fight fight) {
        int t = fight.ticks;
        Vec3 above = fight.center.add(0, 22, 0);
        if (t <= ARRIVED) {
            face(fight, above);
            fight.pos = fight.from.lerp(above, t / (double) ARRIVED);
        } else if (t <= TILTED) {
            fight.pitch = 90.0F * (t - ARRIVED) / (TILTED - ARRIVED);
        } else if (t <= GONE) {
            fight.pos = fight.pos.add(0, (t - TILTED) * 0.35, 0); // launch
            if (t == TILTED + 1) sound(level, fight.center, "entity.ender_dragon.growl", 0.6F);
        } else {
            fight.pos = fight.center.add(0, 400, 0); // out of sight
            fight.pitch = 0;
        }
        if (t == GONE) dragon.setInvisible(true);

        if (t == BLACKOUT) regrowCrystals(level, fight);
        if (t >= BLACKOUT && t < OPENS) {
            if (t % 20 == 5) {
                for (ServerPlayer player : players(level)) {
                    player.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 60, 0, false, false));
                }
            }
            if ((t - BLACKOUT) % 23 == 10 || (t - BLACKOUT) % 37 == 20) {
                send(level, new DragonPayload(DragonPayload.FLASH, 0, 0, 0, 0, 0, 0));
                sound(level, fight.center, "entity.lightning_bolt.thunder", 0.5F);
            }
            heal(level, dragon, fight);
        }
        if (t == OPENS) open(level, dragon, fight);
    }

    private static Vec3 rift(Fight fight) {
        return fight.center.add(0, 55, 0);
    }

    private static void open(ServerLevel level, EnderDragon dragon, Fight fight) {
        players(level).forEach(player -> player.removeEffect(MobEffects.DARKNESS));
        for (Entity entity : Entities.all(level)) {
            if (entity instanceof EndCrystal crystal) crystal.setBeamTarget(null);
            else if (isType(entity, "enderman") && entity.position().distanceTo(fight.center) < 250) entity.discard();
        }
        fight.open = true;
        fight.pos = rift(fight);
        dragon.setInvisible(false);
        dragon.setAttached(RIFT_OPENED, true);
        Vec3 r = rift(fight);
        send(level, new DragonPayload(DragonPayload.RIFT, 0, r.x, r.y, r.z, 1, 0));
    }

    private static void regrowCrystals(ServerLevel level, Fight fight) {
        Vec3 r = rift(fight);
        BlockPos beam = BlockPos.containing(r);
        for (int i = 0; i < 10; i++) { // the ten obsidian pillars
            double angle = 2.0 * (-Math.PI + Math.PI / 10 * i);
            int x = (int) Math.floor(42.0 * Math.cos(angle));
            int z = (int) Math.floor(42.0 * Math.sin(angle));
            int y = 130;
            while (y > 40 && !level.getBlockState(new BlockPos(x, y, z)).is(Blocks.BEDROCK)
                    && !level.getBlockState(new BlockPos(x, y, z)).is(Blocks.OBSIDIAN)) y--;
            if (y <= 40) continue;
            BlockPos base = new BlockPos(x, y + 1, z);
            level.getEntitiesOfClass(EndCrystal.class, new AABB(base).inflate(2)).forEach(Entity::discard);

            Entity entity = type("end_crystal").create(level, EntitySpawnReason.EVENT);
            if (entity instanceof EndCrystal crystal) {
                crystal.setPos(x + 0.5, y + 1, z + 0.5);
                crystal.setBeamTarget(beam);
                level.addFreshEntity(crystal);
            }
            // Iron bar cage.
            for (int dx = -2; dx <= 2; dx++) {
                for (int dz = -2; dz <= 2; dz++) {
                    for (int dy = 0; dy <= 3; dy++) {
                        boolean wall = Math.abs(dx) == 2 || Math.abs(dz) == 2;
                        if (wall || dy == 3) level.setBlock(base.offset(dx, dy, dz), Blocks.IRON_BARS.defaultBlockState(), 3);
                    }
                }
            }
            level.sendParticles(ParticleTypes.EXPLOSION, x + 0.5, y + 2, z + 0.5, 3, 1, 1, 1, 0);
        }
        sound(level, fight.center, "block.end_portal.spawn", 1.0F);
    }

    /** Crystals can now only bring it back to just under half health. */
    private static void heal(ServerLevel level, EnderDragon dragon, Fight fight) {
        float cap = dragon.getMaxHealth() / 2 - 1;
        if (fight.ticks % 10 != 0 || dragon.getHealth() >= cap) return;
        boolean near = !fight.open || !level.getEntitiesOfClass(EndCrystal.class,
                new AABB(BlockPos.containing(fight.pos)).inflate(32)).isEmpty();
        if (near) dragon.setHealth(Math.min(cap, dragon.getHealth() + 1));
    }

    // ---------------- the fight ----------------

    private static void combat(ServerLevel level, EnderDragon dragon, Fight fight) {
        fight.sinceOpen++;
        heal(level, dragon, fight);
        if (fight.sinceOpen % 40 == 0) { // for anyone who has just arrived
            Vec3 r = rift(fight);
            send(level, new DragonPayload(DragonPayload.RIFT, 0, r.x, r.y, r.z, 0, 0));
        }
        keepEndermenAngry(level, fight);

        List<ServerPlayer> targets = players(level).stream()
                .filter(p -> p.isAlive() && !p.isCreative() && !p.isSpectator()
                        && p.position().distanceTo(fight.center) < 160)
                .toList();
        ServerPlayer target = targets.isEmpty() ? null
                : targets.get((fight.sinceOpen / 200) % targets.size());

        if (fight.attack == Attack.NONE || fight.attack == Attack.RAIN || fight.attack == Attack.ENDERMEN
                || fight.attack == Attack.EYE) {
            orbit(fight);
        }
        if (fight.sinceOpen < THEME_DROP || target == null) {
            if (fight.attack == Attack.EYE) endEye(level, dragon, fight);
            fight.attack = Attack.NONE;
            return;
        }

        fight.attackTicks++;
        switch (fight.attack) {
            case NONE -> {
                // The ordinary attack: a breath fireball now and then.
                if (fight.sinceOpen % 70 == 0) {
                    shoot(level, dragon, "dragon_fireball", fight.pos, target.position(), 1.1);
                }
                if (--fight.cooldown <= 0) choose(level, dragon, fight, target);
            }
            case RAIN -> {
                if (fight.attackTicks % 4 == 0) {
                    Vec3 spot = fight.center.add(level.getRandom().nextInt(70) - 35, 0,
                            level.getRandom().nextInt(70) - 35);
                    // Every third one falls near the player.
                    if (fight.attackTicks % 12 == 0) spot = target.position();
                    shoot(level, dragon, "dragon_fireball", rift(fight), spot, 1.4);
                }
                if (fight.attackTicks >= 100) finish(fight, 80);
            }
            case DIVE -> dive(level, dragon, fight, target);
            case STUNNED -> {
                fight.pitch = 25;
                if (fight.attackTicks % 5 == 0) {
                    level.sendParticles(ParticleTypes.CRIT, fight.pos.x, fight.pos.y + 4, fight.pos.z,
                            20, 3, 1, 3, 0.1);
                }
                if (fight.attackTicks >= 100) {
                    fight.pitch = 0;
                    finish(fight, 40);
                }
            }
            case ENDERMEN -> finish(fight, 100);
            case TELEPORT -> {
                face(fight, target.position());
                if (fight.attackTicks >= 30) startDive(level, fight, target);
            }
            case EYE -> eye(level, dragon, fight, target);
        }

        // Wings and jaws still knock you about if you're in the way.
        if (fight.attack != Attack.DIVE && fight.attack != Attack.STUNNED && fight.sinceOpen % 10 == 0) {
            for (ServerPlayer player : targets) {
                if (player.position().distanceTo(fight.pos.add(0, 2, 0)) < 5) {
                    strike(level, dragon, fight, player, 10);
                }
            }
        }
    }

    private static void choose(ServerLevel level, EnderDragon dragon, Fight fight, ServerPlayer target) {
        fight.attackTicks = 0;
        int roll = level.getRandom().nextInt(5);
        switch (roll) {
            case 0 -> {
                fight.attack = Attack.RAIN;
                sound(level, fight.center, "entity.ender_dragon.growl", 0.8F);
            }
            case 1 -> startDive(level, fight, target);
            case 2 -> {
                fight.attack = Attack.ENDERMEN;
                summon(level, fight, target);
            }
            case 3 -> {
                fight.attack = Attack.TELEPORT;
                double angle = level.getRandom().nextDouble() * Math.PI * 2;
                level.sendParticles(ParticleTypes.PORTAL, fight.pos.x, fight.pos.y + 2, fight.pos.z, 200, 3, 2, 3, 1);
                fight.pos = target.position().add(Math.cos(angle) * 14, 7, Math.sin(angle) * 14);
                face(fight, target.position());
                level.sendParticles(ParticleTypes.PORTAL, fight.pos.x, fight.pos.y + 2, fight.pos.z, 200, 3, 2, 3, 1);
                sound(level, fight.pos, "entity.enderman.teleport", 0.5F);
            }
            default -> {
                fight.attack = Attack.EYE;
                fight.aim = fight.center.add(0, 1, 0);
                sound(level, fight.center, "block.end_portal_frame.fill", 0.5F);
            }
        }
    }

    private static void finish(Fight fight, int cooldown) {
        fight.attack = Attack.NONE;
        fight.cooldown = cooldown;
        fight.attackTicks = 0;
    }

    private static void orbit(Fight fight) {
        fight.orbit += 0.022;
        Vec3 goal = fight.center.add(Math.cos(fight.orbit) * 45, 24 + Math.sin(fight.orbit * 2) * 5,
                Math.sin(fight.orbit) * 45);
        Vec3 step = goal.subtract(fight.pos);
        if (step.length() > 1.3) step = step.normalize().scale(1.3);
        face(fight, fight.pos.add(step));
        fight.pos = fight.pos.add(step);
    }

    private static void face(Fight fight, Vec3 to) {
        double x = to.x - fight.pos.x, z = to.z - fight.pos.z;
        if (x * x + z * z > 0.01) fight.yaw = (float) Math.toDegrees(Math.atan2(x, -z));
    }

    private static void startDive(ServerLevel level, Fight fight, ServerPlayer target) {
        fight.attack = Attack.DIVE;
        fight.attackTicks = 0;
        fight.dive = null; // aimed after the wind-up
        sound(level, fight.pos, "entity.ender_dragon.growl", 1.4F);
    }

    private static void dive(ServerLevel level, EnderDragon dragon, Fight fight, ServerPlayer target) {
        if (fight.attackTicks < 25) { // wind up, giving the player time to move
            face(fight, target.position());
            fight.pos = fight.pos.add(0, 0.25, 0);
            return;
        }
        if (fight.dive == null) {
            fight.dive = target.position().subtract(fight.pos).normalize().scale(1.7);
        }
        face(fight, fight.pos.add(fight.dive));
        fight.pos = fight.pos.add(fight.dive);
        send(level, new DragonPayload(DragonPayload.SPIN, 0, 0, 0, 0, fight.attackTicks * 36.0F, 0));

        for (ServerPlayer player : players(level)) {
            if (player.position().distanceTo(fight.pos.add(0, 1, 0)) < 5.5) {
                strike(level, dragon, fight, player, 20);
            }
        }
        if (hitPillar(level, fight)) {
            fight.pos = fight.pos.subtract(fight.dive.scale(2));
            fight.attack = Attack.STUNNED;
            fight.attackTicks = 0;
            send(level, new DragonPayload(DragonPayload.SPIN, 0, 0, 0, 0, 0, 0));
            sound(level, fight.pos, "entity.ender_dragon.hurt", 0.5F);
            level.sendParticles(ParticleTypes.EXPLOSION, fight.pos.x, fight.pos.y + 2, fight.pos.z, 10, 2, 2, 2, 0);
        } else if (fight.attackTicks > 70 || fight.pos.y < fight.center.y - 6) {
            send(level, new DragonPayload(DragonPayload.SPIN, 0, 0, 0, 0, 0, 0));
            finish(fight, 60);
        }
    }

    private static boolean hitPillar(ServerLevel level, Fight fight) {
        Vec3 nose = fight.pos.add(fight.dive.normalize().scale(4)).add(0, 1, 0);
        for (BlockPos pos : BlockPos.betweenClosed(BlockPos.containing(nose.add(-1.5, -1.5, -1.5)),
                BlockPos.containing(nose.add(1.5, 1.5, 1.5)))) {
            BlockState state = level.getBlockState(pos);
            // Only the pillars count, which stand well away from the portal.
            if ((state.is(Blocks.OBSIDIAN) || state.is(Blocks.IRON_BARS))
                    && Math.hypot(pos.getX(), pos.getZ()) > 25) return true;
        }
        return false;
    }

    private static void strike(ServerLevel level, EnderDragon dragon, Fight fight, ServerPlayer player, float damage) {
        if (player.hurtServer(level, level.damageSources().mobAttack(dragon), damage)) {
            Vec3 away = player.position().subtract(fight.pos).multiply(1, 0, 1).normalize();
            player.setDeltaMovement(away.x * 1.8, 0.8, away.z * 1.8);
            player.syncVelocity = true;
        }
    }

    private static void summon(ServerLevel level, Fight fight, ServerPlayer target) {
        fight.endermen.removeIf(e -> !e.isAlive() || e.isRemoved());
        int count = Math.min(3 + level.getRandom().nextInt(3), 10 - fight.endermen.size());
        for (int i = 0; i < count; i++) {
            int x = target.blockPosition().getX() + level.getRandom().nextInt(11) - 5;
            int z = target.blockPosition().getZ() + level.getRandom().nextInt(11) - 5;
            int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);
            if (y <= level.getMinY() + 1) continue;
            if (type("enderman").create(level, EntitySpawnReason.MOB_SUMMONED) instanceof Mob enderman) {
                enderman.setPos(x + 0.5, y, z + 0.5);
                level.addFreshEntity(enderman);
                enderman.setTarget(target);
                fight.endermen.add(enderman);
                level.sendParticles(ParticleTypes.PORTAL, x + 0.5, y + 1.5, z + 0.5, 30, 0.3, 1, 0.3, 0.5);
            }
        }
    }

    private static void keepEndermenAngry(ServerLevel level, Fight fight) {
        if (fight.sinceOpen % 10 != 0) return;
        fight.endermen.removeIf(e -> !e.isAlive() || e.isRemoved());
        for (Mob enderman : fight.endermen) {
            ServerPlayer nearest = players(level).stream()
                    .filter(p -> p.isAlive() && !p.isCreative() && !p.isSpectator())
                    .min((a, b) -> Float.compare(a.distanceTo(enderman), b.distanceTo(enderman)))
                    .orElse(null);
            if (nearest != null) enderman.setTarget(nearest);
        }
    }

    // 3 s to charge, then 10 s of beam.
    private static void eye(ServerLevel level, EnderDragon dragon, Fight fight, ServerPlayer target) {
        float height = (float) fight.center.y + 16;
        Vec3 source = new Vec3(fight.center.x, height, fight.center.z);
        if (fight.attackTicks <= 60) {
            fight.aim = target.position();
        } else {
            Vec3 toward = target.position().add(0, 0.8, 0).subtract(fight.aim);
            if (toward.length() > 0.2) toward = toward.normalize().scale(0.2); // slow enough to outrun
            fight.aim = fight.aim.add(toward);
            if (fight.attackTicks % 10 == 0) {
                Vec3 end = fight.aim.add(fight.aim.subtract(source).normalize().scale(3));
                for (ServerPlayer player : players(level)) {
                    AABB box = player.getBoundingBox().inflate(0.7);
                    if (box.contains(fight.aim) || box.clip(source, end).isPresent()) {
                        player.hurtServer(level, level.damageSources().indirectMagic(dragon, dragon), 5);
                    }
                }
                sound(level, fight.aim, "block.beacon.ambient", 2.0F);
            }
        }
        send(level, new DragonPayload(DragonPayload.EYE, 0, fight.aim.x, fight.aim.y, fight.aim.z,
                fight.attackTicks, height));
        if (fight.attackTicks >= 260) {
            endEye(level, dragon, fight);
            finish(fight, 80);
        }
    }

    private static void endEye(ServerLevel level, EnderDragon dragon, Fight fight) {
        Vec3 source = fight.center.add(0, 16, 0);
        send(level, new DragonPayload(DragonPayload.EYE, 0, 0, 0, 0, 0, 0));
        level.sendParticles(ParticleTypes.END_ROD, source.x, source.y, source.z, 150, 2, 2, 2, 0.4);
        sound(level, source, "block.glass.break", 0.5F);
    }

    // ---------------- helpers ----------------

    private static void shoot(ServerLevel level, EnderDragon dragon, String name, Vec3 from, Vec3 to, double speed) {
        if (!(type(name).create(level, EntitySpawnReason.MOB_SUMMONED) instanceof Projectile ball)) return;
        Vec3 direction = to.subtract(from).normalize();
        Vec3 start = from.add(direction.scale(8));
        ball.setPos(start.x, start.y, start.z);
        ball.setOwner(dragon);
        ball.setDeltaMovement(direction.scale(speed));
        level.addFreshEntity(ball);
    }

    private static net.minecraft.world.entity.EntityType<?> type(String name) {
        return BuiltInRegistries.ENTITY_TYPE.getValue(Identifier.withDefaultNamespace(name));
    }

    private static boolean isType(Entity entity, String name) {
        return BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).getPath().equals(name);
    }

    /** Everyone fighting, measured flat so height doesn't matter. */
    private static List<ServerPlayer> players(ServerLevel level) {
        return level.players().stream().filter(p -> Math.hypot(p.getX(), p.getZ()) < 250).toList();
    }

    private static void sound(ServerLevel level, Vec3 at, String name, float pitch) {
        // Loud enough to carry across the island.
        level.playSound(null, BlockPos.containing(at), net.minecraft.sounds.SoundEvent.createVariableRangeEvent(
                Identifier.withDefaultNamespace(name)), net.minecraft.sounds.SoundSource.HOSTILE, 8.0F, pitch);
    }

    private static void send(ServerLevel level, DragonPayload payload) {
        for (ServerPlayer player : players(level)) {
            if (ServerPlayNetworking.canSend(player, DragonPayload.TYPE)) ServerPlayNetworking.send(player, payload);
        }
    }
}
