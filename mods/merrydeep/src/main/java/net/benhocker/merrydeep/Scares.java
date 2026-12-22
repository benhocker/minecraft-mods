package net.benhocker.merrydeep;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Stream;

import com.mojang.serialization.Codec;
import net.benhocker.merrydeep.entity.AudienceEntity;
import net.benhocker.merrydeep.entity.FeltArmEntity;
import net.benhocker.merrydeep.entity.SetPieceEntity;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Everything that goes wrong on purpose: the jump scares, the glitches between them, the laugh
 * track and the quiet noises. Each player has their own, timed by {@link ScareClock}.
 *
 * <p>None of it hurts, moves or blocks anyone. It only runs while a player is actually playing: not
 * in the post office, a menu, a title card or spectator mode. If that changes halfway, it stops.
 */
public final class Scares {
    public static final String LAUGHS = "hold_for_laughs", DELIVERY = "special_delivery", HOUSE = "wrong_house", DOUBLE = "understudy",
            BLACKOUT = "cut_to_black", PUDDING = "pudding_surprise", SUN = "sun_drop", BEHIND = "behind_you",
            FULL_HOUSE = "full_house", SANDBAG = "sandbag", EXIT = "early_exit", CUTOUT = "cutout";
    public static final List<String> SCARES = List.of(LAUGHS, DELIVERY, HOUSE, DOUBLE, BLACKOUT, PUDDING, SUN, BEHIND, FULL_HOUSE, SANDBAG, EXIT, CUTOUT);
    private static final String SLIP = "color_slip", DROPOUT = "music_dropout", REPEAT = "say_again";
    /** Everything /merrydeep scare can play. */
    public static final List<String> NAMES = Stream.concat(SCARES.stream(), Stream.of(SLIP, DROPOUT, REPEAT, "laugh", "creepy")).toList();

    // "Hold for laughs", in ticks from the music stopping
    public static final int TURN = 34, FACE = 52, FACE_GONE = 70;
    // "Cut to black", in ticks from the lights going out
    public static final int RING = 18, LIGHTS_UP = 22, BLACK_AGAIN = 58, SCATTER = 65, BLACK_OVER = 74;
    /** How far down the street the understudy starts, how long you look before he runs, and how long he waits for that. */
    private static final int FAR = 30, NEAREST = 14, LOOK = 20, IMPATIENT = 220;
    /** "Behind you": how long the laughing waits to be looked for, and how long a face lasts. */
    private static final int IGNORED = 160, FACE_LASTS = 16;
    private static final double SIGHT = 24, MAILBOX_RANGE = 4.8;
    /** "Full house": how long they sit there. "Early exit": how many of them, and how fast. */
    private static final int SITTING = 34, RUNNERS = 9;
    private static final double RUN = 0.95;
    /** How long after a scare a jump or a dash is forgiven. */
    private static final int FLINCH = 40;
    /** Nothing at all happens for this long after a scare. */
    private static final int BREATHER = 8 * 20;

    /** The last two scares a player had, oldest first, kept so a new session doesn't open with one of them. */
    private static final AttachmentType<String> LAST = AttachmentRegistry.create(Merrydeep.id("last_scare"),
            b -> b.persistent(Codec.STRING).copyOnDeath());

    private static final Map<UUID, Session> SESSIONS = new HashMap<>();

    private static final class Session {
        final ScareClock clock;
        /** Until the client says otherwise. */
        boolean busy = true;
        String running, requested;
        int time, flinch, breather;
        final List<AudienceEntity> audience = new ArrayList<>(), extras = new ArrayList<>();
        Entity prop;
        /** Ticks of build-up before the scare itself, different every time. */
        int lead;
        /** How far along the ones that wait for you are, and for how long. */
        int phase, waited;
        float yaw;
        /** The real sun, while this player can't see it. */
        List<BlockPos> sun = List.of();
        int glitchIn, creepyIn, strayLaughIn;
        /** Ticks until the laugh for the last joke, or -1. */
        int laughIn = -1;
        String heard;
        Mission speaker;

        Session(ServerPlayer player) {
            RandomSource random = player.getRandom();
            this.clock = new ScareClock(SCARES, Config.get().scareLevel(), random::nextInt,
                    Stream.of(player.getAttachedOrElse(LAST, "").split(",")).filter(SCARES::contains).toList());
            this.glitchIn = seconds(random, 30, 70);
            this.creepyIn = seconds(random, 20, 60);
            this.strayLaughIn = seconds(random, 40, 90);
        }
    }

    private Scares() {}

    public static void register() {
        ServerPlayNetworking.registerGlobalReceiver(Busy.TYPE, (payload, context) -> {
            ServerPlayer player = context.player();
            if (!Show.inTown(player)) return;
            Session s = session(player);
            s.busy = payload.busy();
            if (s.busy) stop(player, s);
        });
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> Config.load());
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> forget(handler.getPlayer()));
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> SESSIONS.clear());
        ServerTickEvents.END_LEVEL_TICK.register(level -> {
            if (!level.dimension().equals(Merrydeep.LEVEL)) return;
            for (ServerPlayer player : List.copyOf(level.players())) tick(level, player, session(player));
        });
    }

    private static Session session(ServerPlayer player) {
        return SESSIONS.computeIfAbsent(player.getUUID(), id -> new Session(player));
    }

    /** The player is actually playing, somewhere scares are allowed. */
    private static boolean active(ServerPlayer player, Session s) {
        return !s.busy && !Missions.scaring(player) && player.isAlive() && !player.isSpectator() && !Town.inPostOffice(player);
    }

    private static void tick(ServerLevel level, ServerPlayer player, Session s) {
        if (s.flinch > 0) s.flinch--;
        if (s.running == null && s.laughIn >= 0 && s.laughIn-- == 0) laugh(level, player);
        if (!active(player, s)) {
            if (s.running != null) stop(player, s);
            return;
        }
        s.clock.advance(1);     // counted from the start of one to the start of the next
        if (s.running != null) {
            run(level, player, s);
            return;
        }
        RandomSource random = player.getRandom();
        if (s.requested != null) {
            if (!SCARES.contains(s.requested)) glitch(level, player, s, s.requested);
            else if (!start(level, player, s, s.requested, true)) return;
            s.requested = null;
            return;
        }
        if (Finale.calm(level)) return;     // after the last episode, only if you ask
        if (s.clock.due()) {
            for (String scare : s.clock.choices()) if (start(level, player, s, scare, s.clock.overdue())) return;
        }
        if (s.breather > 0) {
            s.breather--;
            return;
        }
        // Now and then a warning. Glitches come at other times too, so it can't be trusted.
        if (s.clock.left() == 60 && random.nextBoolean()) glitch(level, player, s, List.of(SLIP, DROPOUT, "creepy").get(random.nextInt(3)));
        if (--s.glitchIn <= 0) {
            s.glitchIn = seconds(random, 30, 70);
            glitch(level, player, s, List.of(SLIP, DROPOUT, REPEAT).get(random.nextInt(3)));
        }
        if (--s.creepyIn <= 0) {
            s.creepyIn = seconds(random, 35, 80);
            creepy(level, player);
        }
        if (stage(level) >= 2 && --s.strayLaughIn <= 0) {
            s.strayLaughIn = seconds(random, 40, 90);
            laugh(level, player);
        }
    }

    // ---------------------------------------------------------------- the big ones

    /** Starts a scare if this is a good moment for it or, when forced, a passable one. False if there's nowhere to put it. */
    private static boolean start(ServerLevel level, ServerPlayer player, Session s, String scare, boolean force) {
        RandomSource random = player.getRandom();
        s.lead = 0;
        switch (scare) {
            case LAUGHS -> {
                List<AudienceEntity> seen = level.getEntitiesOfClass(AudienceEntity.class, player.getBoundingBox().inflate(SIGHT),
                        a -> a.getType() == Merrydeep.AUDIENCE && a.hasLineOfSight(player));
                if (!force && seen.stream().noneMatch(a -> ahead(player, a.position()) > 0.5)) return false;
                s.audience.addAll(seen);
                for (AudienceEntity a : seen) a.setMood(AudienceEntity.Mood.FROZEN);
                Cue.send(player, Cue.Kind.MUSIC_CUT, FACE_GONE + 50);
            }
            case DELIVERY -> {
                FeltArmEntity arm = Merrydeep.FELT_ARM.create(level, EntitySpawnReason.EVENT);
                if (arm == null || !placeArm(level, player, arm, force)) return false;
                level.addFreshEntity(arm);
                s.prop = arm;
                Cue.send(player, Cue.Kind.MUSIC_CUT, 80);
                sting(player, DELIVERY);
            }
            case HOUSE -> {
                Town.House house = house(player, force);
                if (house == null) return false;
                s.phase = List.of(Town.HOUSES).indexOf(house);
                if (random.nextBoolean()) s.lead = 26;      // something knocks first, from inside
            }
            case DOUBLE -> {
                Vec3 at = farAlong(level, player, force);
                if (at == null) return false;
                AudienceEntity twin = extra(level, Merrydeep.UNDERSTUDY, at.x, at.y, at.z, 0f);
                twin.setMood(AudienceEntity.Mood.FROZEN);
                s.prop = twin;
                s.lead = 6 + random.nextInt(14);
                if (random.nextBoolean()) Cue.send(player, Cue.Kind.MUSIC_CUT, 100);
            }
            case BLACKOUT -> {
                if (ring(level, player).size() < 5) return false;
                s.lead = 1 + random.nextInt(3) * 25;
                if (s.lead > 1) hear(player, Merrydeep.STUDIO_HUM, SoundSource.AMBIENT, player.getEyePosition().add(0, 4, 0), 0.8f, 1f);
            }
            case PUDDING -> {
                Vec3 at = oldPudding(level, player);
                if (at == null && force) at = openAhead(level, player, 2.4);
                if (at == null) return false;
                s.lead = 16 + random.nextInt(24);
                s.prop = setPiece(level, Merrydeep.PUDDING_HAND, at, 0f, s.lead);
                hear(player, SoundEvents.SLIME_SQUISH_SMALL, SoundSource.NEUTRAL, at, 0.9f, 0.6f);
            }
            case SUN -> {
                if (blocked(level, player, Vec3.directionFromRotation(0, player.getYRot()).scale(6))) return false;
                s.lead = 24 + random.nextInt(30);
                s.sun = Town.sunBlocks(level);
                for (BlockPos p : s.sun) player.connection.send(new ClientboundBlockUpdatePacket(p, Blocks.WATER.defaultBlockState()));
                hear(player, Merrydeep.ROPE_CREAK, SoundSource.AMBIENT, player.getEyePosition().add(0, 9, 0), 1f, 0.8f);
            }
            case FULL_HOUSE -> {
                if (!Wick.behind(player)) return false;
                s.lead = 20 + random.nextInt(30);
                Cue.send(player, Cue.Kind.MUSIC_CUT, 100);
                hear(player, Merrydeep.FELT_DRAG, SoundSource.AMBIENT, Wick.seats().get(6), 1f, 0.9f);
            }
            case SANDBAG -> {
                if (!Wick.behind(player) || blocked(level, player, Vec3.directionFromRotation(0, player.getYRot()).scale(2.4))) return false;
                s.lead = 16 + random.nextInt(24);
                hear(player, Merrydeep.ROPE_CREAK, SoundSource.AMBIENT, player.getEyePosition().add(0, 6, 0), 1f, 1.1f);
            }
            case EXIT -> {
                Vec3 at = Math.abs(player.getZ() - 0.5) > 4 || player.getX() > Town.STREET_END ? null : farAlong(level, player, force);
                if (at == null) return false;
                s.yaw = at.x > player.getX() ? 90f : -90f;
                for (int i = 0; i < RUNNERS; i++) {
                    boolean last = i == RUNNERS - 1;           // the others go by on both sides; the last one is for you
                    double lane = last ? 0 : (i % 2 == 0 ? 1 : -1) * (1.3 + i % 3 * 0.7);
                    AudienceEntity a = extra(level, Merrydeep.AUDIENCE_RING, at.x + (s.yaw > 0 ? 1.4 : -1.4) * i, at.y, player.getZ() + lane, s.yaw);
                    a.setMood(AudienceEntity.Mood.FROZEN);
                    s.extras.add(a);
                }
            }
            case CUTOUT -> {
                Vec3 at = openAhead(level, player, 2.3);
                if (at == null || blocked(level, player, Vec3.directionFromRotation(0, player.getYRot()).scale(2.6))) return false;
                s.lead = 12 + random.nextInt(24);
                hear(player, SoundEvents.WOODEN_TRAPDOOR_OPEN, SoundSource.BLOCKS, at, 0.7f, 0.6f);
            }
            default -> {
                s.yaw = player.getYRot();
                if (random.nextBoolean()) Cue.send(player, Cue.Kind.MUSIC_CUT, 120);
                laughBehind(player, 1.5);
            }
        }
        s.running = scare;
        s.time = s.waited = 0;
        if (!scare.equals(HOUSE)) s.phase = 0;
        s.flinch = FLINCH;
        s.laughIn = -1;
        s.clock.restart(Config.get().scareLevel(), scare);
        player.setAttached(LAST, String.join(",", s.clock.recent()));
        return true;
    }

    /** Over a mailbox the player is passing or, when forced, over one that wasn't there a moment ago. */
    private static boolean placeArm(ServerLevel level, ServerPlayer player, FeltArmEntity arm, boolean force) {
        for (BlockPos pos : Town.MAILBOXES) {
            Vec3 at = Vec3.atBottomCenterOf(pos);
            double distance = at.subtract(player.position()).horizontalDistance();
            if (distance > MAILBOX_RANGE || distance < 1.2 || ahead(player, at) < 0.6 || !level.getBlockState(pos).is(Merrydeep.MAILBOX)) continue;
            arm.snapTo(at.x, at.y, at.z, pos.getZ() > 0 ? 180f : 0f, 0f);
            return true;
        }
        Vec3 at = force ? openAhead(level, player, 2.6) : null;
        if (at == null) return false;
        arm.snapTo(at.x, at.y, at.z, player.getYRot() + 180f, 0f);
        return true;
    }

    /** The middle of an empty spot on the ground a little way ahead, or null. */
    private static Vec3 openAhead(ServerLevel level, ServerPlayer player, double distance) {
        BlockPos pos = BlockPos.containing(player.position().add(Vec3.directionFromRotation(0, player.getYRot()).scale(distance)));
        return level.getBlockState(pos).is(Blocks.WATER) && level.getBlockState(pos.above()).is(Blocks.WATER)
                && !level.getBlockState(pos.below()).is(Blocks.WATER) ? Vec3.atBottomCenterOf(pos) : null;
    }

    /** The house whose front door the player is passing, or null. */
    private static Town.House house(ServerPlayer player, boolean force) {
        for (Town.House house : Town.HOUSES) {
            Vec3 door = Town.door(house);
            double distance = door.subtract(player.position()).horizontalDistance();
            if (distance > 2.5 && distance < (force ? 16 : 11) && ahead(player, door) > (force ? 0.4 : 0.7) && Math.abs(player.getZ()) < 7) return house;
        }
        return null;
    }

    /** Somewhere to start crossing the street a good way off, in plain sight, or null. */
    private static Vec3 farAlong(ServerLevel level, ServerPlayer player, boolean force) {
        double look = Vec3.directionFromRotation(0, player.getYRot()).x;
        if (!force && Math.abs(look) < 0.6) return null;
        for (int way : force ? new int[] {look > 0 ? 1 : -1, look > 0 ? -1 : 1} : new int[] {look > 0 ? 1 : -1}) {
            Vec3 at = new Vec3(Math.clamp(player.getX() + way * FAR, 2.5, Town.STREET_END - 4), Town.FLOOR + 1, player.getRandom().nextBoolean() ? 5.5 : -4.5);
            Vec3 middle = new Vec3(at.x, at.y + 1.5, 0.5);
            if (Math.abs(at.x - player.getX()) >= NEAREST && !blocked(level, player, middle.subtract(player.getEyePosition()))) return at;
        }
        return null;
    }

    /** Whether anything solid is in the way, from the player's eyes. */
    private static boolean blocked(ServerLevel level, ServerPlayer player, Vec3 way) {
        Vec3 eye = player.getEyePosition();
        return level.clip(new ClipContext(eye, eye.add(way), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player)).getType() != HitResult.Type.MISS;
    }

    /** A cold pudding close by and in view, or null. */
    private static Vec3 oldPudding(ServerLevel level, ServerPlayer player) {
        for (BlockPos p : BlockPos.betweenClosed(player.blockPosition().offset(-4, -1, -4), player.blockPosition().offset(4, 1, 4))) {
            Vec3 at = Vec3.atBottomCenterOf(p);
            if (level.getBlockState(p).is(Merrydeep.STALE_PUDDING) && at.subtract(player.position()).horizontalDistance() > 1.3 && ahead(player, at) > 0.6) return at;
        }
        return null;
    }

    /** Open spots in a circle around the player, on the ground they're standing on. */
    private static List<Vec3> ring(ServerLevel level, ServerPlayer player) {
        List<Vec3> spots = new ArrayList<>();
        double floor = Math.floor(player.getY() + 0.1);
        if (level.getBlockState(BlockPos.containing(player.getX(), floor - 1, player.getZ())).is(Blocks.WATER)) return spots;
        for (int i = 0; i < 10; i++) {
            Vec3 at = player.position().add(Vec3.directionFromRotation(0, player.getYRot() + 36f * i).scale(3));
            at = new Vec3(at.x, floor, at.z);
            if (level.noCollision(Merrydeep.AUDIENCE_RING.getDimensions().makeBoundingBox(at).deflate(0.05))) spots.add(at);
        }
        return spots;
    }

    /** An extra: one of the Audience who isn't one of the town's. */
    static AudienceEntity extra(ServerLevel level, EntityType<AudienceEntity> type, double x, double y, double z, float yaw) {
        AudienceEntity a = type.create(level, EntitySpawnReason.EVENT);
        a.setNoAi(true);
        a.setNoGravity(true);
        a.setPermanentlyInvulnerable(true);
        a.setSilent(true);
        a.noPhysics = true;
        a.setVariant(level.getRandom().nextInt(AudienceEntity.VARIANTS));
        a.snapTo(x, y, z, yaw, 0f);
        turn(a, yaw);
        level.addFreshEntity(a);
        return a;
    }

    private static SetPieceEntity setPiece(ServerLevel level, EntityType<SetPieceEntity> type, Vec3 at, float yaw, int detail) {
        SetPieceEntity piece = type.create(level, EntitySpawnReason.EVENT);
        piece.setDetail(detail);
        piece.snapTo(at.x, at.y, at.z, yaw, 0f);
        level.addFreshEntity(piece);
        return piece;
    }

    static void turn(AudienceEntity a, float yaw) {
        a.setYRot(yaw);
        a.setYBodyRot(yaw);
        a.setYHeadRot(yaw);
    }

    private static float yaw(Vec3 from, Vec3 to) {
        return (float) Math.toDegrees(Math.atan2(to.z - from.z, to.x - from.x)) - 90f;
    }

    /** Its own noise, and the colors jump. */
    static void sting(ServerPlayer player, String scare) {
        Cue.send(player, Cue.Kind.STING, SCARES.indexOf(scare));
        Cue.send(player, Cue.Kind.COLOR_SLIP, 20);
    }

    /** How squarely the player is facing somewhere: 1 straight at it, 0 side on, -1 behind. */
    private static double ahead(ServerPlayer player, Vec3 at) {
        Vec3 way = at.subtract(player.position()).multiply(1, 0, 1).normalize();
        return way.dot(Vec3.directionFromRotation(0, player.getYRot()));
    }

    private static void run(ServerLevel level, ServerPlayer player, Session s) {
        int t = ++s.time;
        s.flinch = FLINCH;
        switch (s.running) {
            case LAUGHS -> holdForLaughs(level, player, s, t);
            case DELIVERY -> {
                if (t > FeltArmEntity.LIFE) finish(player, s);
            }
            case HOUSE -> wrongHouse(level, player, s, t);
            case DOUBLE -> understudy(level, player, s, t);
            case BLACKOUT -> cutToBlack(level, player, s, t - s.lead);
            case PUDDING -> {
                if (t < s.lead && t % 9 == 0) hear(player, SoundEvents.SLIME_SQUISH_SMALL, SoundSource.NEUTRAL, s.prop.position(), 0.9f, 0.6f + 0.01f * t);
                if (t == s.lead) sting(player, PUDDING);
                if (t > s.lead + SetPieceEntity.HAND_LIFE) finish(player, s);
            }
            case SUN -> sunDrop(level, player, s, t - s.lead);
            case FULL_HOUSE -> fullHouse(level, player, s, t - s.lead);
            case SANDBAG -> {
                if (t == s.lead) s.prop = setPiece(level, Merrydeep.SANDBAG, player.position().add(Vec3.directionFromRotation(0, player.getYRot()).scale(1.7)), player.getYRot() + 180f, 0);
                if (t == s.lead + SetPieceEntity.BAG_FALL) sting(player, SANDBAG);
                if (t > s.lead + SetPieceEntity.BAG_LIFE) finish(player, s);
            }
            case EXIT -> earlyExit(level, player, s, t);
            case CUTOUT -> {
                if (t == s.lead) {
                    s.prop = setPiece(level, Merrydeep.CUTOUT, player.position().add(Vec3.directionFromRotation(0, player.getYRot()).scale(2)), player.getYRot() + 180f, 0);
                    sting(player, CUTOUT);
                }
                if (t > s.lead + SetPieceEntity.CUTOUT_LIFE) finish(player, s);
            }
            default -> behindYou(level, player, s, t);
        }
    }

    private static void holdForLaughs(ServerLevel level, ServerPlayer player, Session s, int t) {
        if (t >= TURN) {
            for (AudienceEntity a : s.audience) {
                a.setMood(AudienceEntity.Mood.STARING);
                turn(a, yaw(a.position(), player.position()));
            }
        }
        if (t == FACE) face(level, player, s, LAUGHS);
        if (t > FACE && s.prop != null) s.prop.setPos(player.position());
        if (t >= FACE_GONE) finish(player, s);
    }

    /** Close by is enough: the client draws it right in front of whoever is looking. */
    private static void face(ServerLevel level, ServerPlayer player, Session s, String scare) {
        s.prop = extra(level, Merrydeep.AUDIENCE_FACE, player.getX(), player.getY(), player.getZ(), 0f);
        sting(player, scare);
    }

    private static void wrongHouse(ServerLevel level, ServerPlayer player, Session s, int t) {
        Town.House house = Town.HOUSES[s.phase];
        Vec3 door = Town.door(house);
        if (t < s.lead) {
            if (t % 8 == 2) hear(player, SoundEvents.ZOMBIE_ATTACK_WOODEN_DOOR, SoundSource.BLOCKS, door.add(0, 2, 0), 0.5f, 0.7f);
        } else if (s.prop == null) {
            s.prop = setPiece(level, Merrydeep.WRONG_HOUSE, door.add(0, 0, -0.03 * house.side()), house.side() > 0 ? 180f : 0f, s.phase);
            sting(player, HOUSE);
        }
        if (t == s.lead + SetPieceEntity.DOOR_LIFE - 3) hear(player, SoundEvents.WOODEN_DOOR_CLOSE, SoundSource.BLOCKS, door.add(0, 2, 0), 1f, 0.6f);
        if (t > s.lead + SetPieceEntity.DOOR_LIFE) finish(player, s);
    }

    /** Phase 0: crossing the street, or standing at the far side of it. 1: seen, and seeing you. 2: coming. 3: here. */
    private static void understudy(ServerLevel level, ServerPlayer player, Session s, int t) {
        AudienceEntity twin = (AudienceEntity) s.prop;
        Vec3 at = twin.position(), to = player.position(), way = to.subtract(at);
        switch (s.phase) {
            case 0 -> {
                if (t == 1) s.yaw = at.z > 0 ? 180f : 0f;
                boolean across = s.yaw == 180f ? at.z <= -4.5 : at.z >= 5.5;
                if (!across) {
                    twin.setPos(at.add(0, 0, s.yaw == 180f ? -0.1 : 0.1));
                    turn(twin, s.yaw);
                } else {
                    turn(twin, yaw(at, to));
                }
                Vec3 eyes = at.add(0, 1, 0).subtract(player.getEyePosition());
                if (eyes.normalize().dot(player.getViewVector(1f)) > 0.96 && !blocked(level, player, eyes)) s.waited++;
                if (s.waited >= LOOK || t > IMPATIENT) next(s);
            }
            case 1 -> {
                turn(twin, yaw(at, to));
                if (++s.waited > s.lead) next(s);
            }
            case 2 -> {
                double distance = way.length(), step = Math.min(1.05, distance - 1.1);
                turn(twin, yaw(at, to));
                if (step > 0) twin.setPos(at.add(way.scale(step / distance)));
                if (s.waited++ % 4 == 0) hear(player, SoundEvents.PLAYER_ATTACK_WEAK, SoundSource.HOSTILE, at, 0.7f, 0.5f);
                if (distance < 3.2 || s.waited > 80) {
                    sting(player, DOUBLE);
                    next(s);
                }
            }
            default -> {
                double distance = way.length(), step = Math.min(1.05, distance - 1.1);
                if (step > 0) twin.setPos(at.add(way.scale(step / distance)));
                if (++s.waited > 7) finish(player, s);
            }
        }
    }

    private static void next(Session s) {
        s.phase++;
        s.waited = 0;
    }

    private static void cutToBlack(ServerLevel level, ServerPlayer player, Session s, int t) {
        if (t == 0) {
            Cue.send(player, Cue.Kind.BLACKOUT, LIGHTS_UP);
            Cue.send(player, Cue.Kind.MUSIC_CUT, BLACK_OVER);
            hear(player, SoundEvents.LEVER_CLICK, SoundSource.AMBIENT, player.getEyePosition(), 1f, 0.5f);
        }
        if (t == RING) {
            for (AudienceEntity a : level.getEntities(Merrydeep.AUDIENCE, e -> true)) {
                a.setMood(AudienceEntity.Mood.HIDDEN);      // they aren't over there any more
                s.audience.add(a);
            }
            for (Vec3 at : ring(level, player)) {
                AudienceEntity a = extra(level, Merrydeep.AUDIENCE_RING, at.x, at.y, at.z, yaw(at, player.position()));
                a.setMood(AudienceEntity.Mood.STARING);
                s.extras.add(a);
            }
        }
        if (t > RING && t < SCATTER) for (AudienceEntity a : s.extras) turn(a, yaw(a.position(), player.position()));
        if (t == LIGHTS_UP) Cue.send(player, Cue.Kind.STING, SCARES.indexOf(BLACKOUT));
        if (t == BLACK_AGAIN) Cue.send(player, Cue.Kind.BLACKOUT_AGAIN, BLACK_OVER - BLACK_AGAIN);
        if (t == SCATTER) scatter(s);
        if (t >= BLACK_OVER) finish(player, s);
    }

    private static void sunDrop(ServerLevel level, ServerPlayer player, Session s, int t) {
        if (t == 0) {
            Vec3 at = player.position().add(Vec3.directionFromRotation(0, player.getYRot()).scale(4));
            s.prop = setPiece(level, Merrydeep.FALLING_SUN, at, player.getYRot() + 180f, 0);
        }
        if (t == SetPieceEntity.SUN_FALL) sting(player, SUN);
        if (t == SetPieceEntity.SUN_FALL + 22) hear(player, Merrydeep.ROPE_CREAK, SoundSource.AMBIENT, s.prop.position().add(0, 6, 0), 1f, 1.3f);
        if (t > SetPieceEntity.SUN_LIFE + 4) finish(player, s);
    }

    /** Phase 0: somebody's laughing behind you. 1: there's nobody there. 2: there is. */
    private static void behindYou(ServerLevel level, ServerPlayer player, Session s, int t) {
        float turned = Mth.degreesDifferenceAbs(s.yaw, player.getYRot());
        s.waited++;
        switch (s.phase) {
            case 0 -> {
                if (t == IGNORED / 2) laughBehind(player, 0.8);
                if (turned > 100 || t > IGNORED) {
                    s.yaw = player.getYRot();
                    next(s);
                }
            }
            case 1 -> {
                if (s.waited > 8 && turned > 80 || s.waited > 70) {
                    face(level, player, s, BEHIND);
                    next(s);
                }
            }
            default -> {
                s.prop.setPos(player.position());
                if (s.waited >= FACE_LASTS) finish(player, s);
            }
        }
    }

    /** Every one of those empty seats, all at once. */
    private static void fullHouse(ServerLevel level, ServerPlayer player, Session s, int t) {
        if (t == 0) {
            for (Vec3 at : Wick.seats()) {
                AudienceEntity a = extra(level, Merrydeep.AUDIENCE_RING, at.x, at.y - 2, at.z, 90f);
                a.setMood(AudienceEntity.Mood.STARING);
                s.extras.add(a);
            }
            sting(player, FULL_HOUSE);
        }
        double up = Math.min(Math.clamp(t / 3.0, 0, 1), Math.clamp((SITTING - t) / 4.0, 0, 1));
        for (int i = 0; i < s.extras.size(); i++) {
            AudienceEntity a = s.extras.get(i);
            a.setPos(Wick.seats().get(i).add(0, 2 * (up - 1), 0));
            turn(a, yaw(a.position(), player.position()));
        }
        if (t >= SITTING) finish(player, s);
    }

    /** Phase 0: the whole Audience running for it, past you. 1: except one. */
    private static void earlyExit(ServerLevel level, ServerPlayer player, Session s, int t) {
        AudienceEntity last = s.extras.getLast();
        if (t % 4 == 1) hear(player, SoundEvents.PLAYER_ATTACK_WEAK, SoundSource.HOSTILE, last.position(), 0.8f, 0.5f);
        double way = s.yaw > 0 ? -RUN : RUN;
        for (AudienceEntity a : s.extras) if (a != last) a.setPos(a.position().add(way, 0, 0));
        Vec3 to = player.position().subtract(last.position()).multiply(1, 0, 1);
        double step = Math.min(RUN, to.length() - 1.6);
        turn(last, yaw(last.position(), player.position()));
        if (step > 0) last.setPos(last.position().add(to.normalize().scale(step)));
        if (s.phase == 1) last.setPos(last.getX(), player.getY() + 0.5 * Math.min(1, (s.waited + 1) / 3.0), last.getZ());    // up on its toes, to look you in the eye
        if (s.phase == 0 && (to.length() < 2.6 || t > 90)) {
            last.setMood(AudienceEntity.Mood.STARING);
            sting(player, EXIT);
            next(s);
        } else if (s.phase == 1 && ++s.waited > 14) {
            finish(player, s);
        }
    }

    private static void laughBehind(ServerPlayer player, double distance) {
        hear(player, Merrydeep.LAUGH_WRONG, SoundSource.AMBIENT,
                player.getEyePosition().subtract(Vec3.directionFromRotation(0, player.getYRot()).scale(distance)), 0.9f, 1f);
    }

    /** Puts the town back as it was. */
    private static void finish(ServerPlayer player, Session s) {
        if (s.prop != null) s.prop.discard();
        s.prop = null;
        scatter(s);
        // Not if they've left: the same spots are somebody else's blocks there.
        if (Show.inTown(player)) for (BlockPos p : s.sun) player.connection.send(new ClientboundBlockUpdatePacket(player.level(), p));
        s.sun = List.of();
        if (s.running != null) s.breather = BREATHER;
        s.running = null;
    }

    private static void scatter(Session s) {
        s.extras.forEach(Entity::discard);
        s.extras.clear();
        for (AudienceEntity a : s.audience) a.setMood(AudienceEntity.Mood.CALM);
        s.audience.clear();
    }

    private static void stop(ServerPlayer player, Session s) {
        finish(player, s);
        Cue.send(player, Cue.Kind.CLEAR, 0);
    }

    // ---------------------------------------------------------------- the small ones

    private static void glitch(ServerLevel level, ServerPlayer player, Session s, String name) {
        switch (name) {
            case "laugh" -> laugh(level, player);
            case "creepy" -> creepy(level, player);
            case DROPOUT -> Cue.send(player, Cue.Kind.MUSIC_CUT, 50 + player.getRandom().nextInt(40));
            case REPEAT -> {
                Entity speaker = s.heard == null ? null : level.getEntities(Missions.giver(s.speaker), e -> e.distanceToSqr(player) < SIGHT * SIGHT)
                        .stream().findFirst().orElse(null);
                if (speaker == null) {
                    Cue.send(player, Cue.Kind.COLOR_SLIP, 20);
                    return;
                }
                Missions.say(player, s.speaker, s.heard);
                hear(player, SoundEvents.DOLPHIN_AMBIENT, SoundSource.NEUTRAL, speaker.position(), 0.8f, 0.45f);
            }
            default -> Cue.send(player, Cue.Kind.COLOR_SLIP, 20);
        }
    }

    /** Something quiet, six to eleven blocks away in any direction. */
    private static void creepy(ServerLevel level, ServerPlayer player) {
        RandomSource random = player.getRandom();
        SoundEvent sound = List.of(Merrydeep.ROPE_CREAK, Merrydeep.FELT_DRAG, Merrydeep.STUDIO_HUM, Merrydeep.WHISPER).get(random.nextInt(4));
        Vec3 way = Vec3.directionFromRotation(0, random.nextFloat() * 360f).scale(6 + random.nextInt(6));
        hear(player, sound, SoundSource.AMBIENT, player.getEyePosition().add(way), 0.8f, 0.9f + random.nextFloat() * 0.2f);
    }

    private static int stage(ServerLevel level) {
        return Missions.progress(level).laughs();
    }

    private static void laugh(ServerLevel level, ServerPlayer player) {
        int stage = stage(level);
        boolean wrong = stage == 3 || stage == 2 && player.getRandom().nextBoolean();
        Vec3 from = player.getEyePosition();
        if (stage == 3) from = from.subtract(Vec3.directionFromRotation(0, player.getYRot()).scale(1.5));
        hear(player, wrong ? Merrydeep.LAUGH_WRONG : Merrydeep.LAUGH, SoundSource.AMBIENT, from, stage == 3 ? 0.75f : 0.5f, 1f);
    }

    /** Only this player hears it. */
    static void hear(ServerPlayer player, SoundEvent sound, SoundSource source, Vec3 at, float volume, float pitch) {
        player.connection.send(new ClientboundSoundPacket(BuiltInRegistries.SOUND_EVENT.wrapAsHolder(sound), source,
                at.x, at.y, at.z, volume, pitch, player.getRandom().nextLong()));
    }

    private static int seconds(RandomSource random, int from, int to) {
        return 20 * from + random.nextInt(20 * (to - from));
    }

    // ---------------------------------------------------------------- called from the rest of the mod

    /** Something funny just happened, so the laugh track is due: right away at first, later and later as the round goes on. */
    static void joke(ServerPlayer player) {
        Session s = session(player);
        s.laughIn = stage(player.level()) == 0 ? 10 : 50 + player.getRandom().nextInt(60);
    }

    /** Remembers the last line anyone said, in case they say it again. */
    static void heard(ServerPlayer player, Mission speaker, String line) {
        Session s = session(player);
        s.heard = line;
        s.speaker = speaker;
    }

    /** An errand has something of its own to show: whatever is running makes way for it. */
    static void hush(ServerPlayer player) {
        Session s = session(player);
        if (s.running != null) stop(player, s);
    }

    /** Whether the player is being, or has just been, made to jump. */
    static boolean flinching(ServerPlayer player) {
        Session s = SESSIONS.get(player.getUUID());
        return s != null && s.flinch > 0;
    }

    /** A title card is going up. The client says when it's over. */
    static void interrupt(ServerPlayer player) {
        Session s = session(player);
        s.busy = true;
        stop(player, s);
    }

    /** The player is leaving, one way or another. */
    static void forget(ServerPlayer player) {
        Session s = SESSIONS.remove(player.getUUID());
        if (s != null) stop(player, s);
    }

    /** Play one as soon as the player is back in the game and outside the post office. */
    public static void request(ServerPlayer player, String name) {
        session(player).requested = name;
    }

    /** What has to happen before a requested one can play, for the command's answer. */
    static String where(ServerPlayer player, String name) {
        if (Town.inPostOffice(player)) return ", once you leave the post office.";
        return switch (name) {
            case HOUSE -> ", once you're on the street and facing a front door.";
            case DOUBLE, EXIT -> ", once you can see along the street.";
            case FULL_HOUSE, SANDBAG -> ", once you're behind the set.";
            case BLACKOUT, SUN, CUTOUT -> ", once you're standing somewhere open.";
            default -> ".";
        };
    }

    /** What's playing now, or null. */
    public static String running(ServerPlayer player) {
        return session(player).running;
    }

    /** For tests: this player's clock, to wind forward. */
    public static ScareClock clock(ServerPlayer player) {
        return session(player).clock;
    }
}
