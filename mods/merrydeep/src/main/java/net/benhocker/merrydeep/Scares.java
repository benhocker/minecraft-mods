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
import net.benhocker.merrydeep.entity.NanEntity;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/**
 * Everything that goes wrong on purpose: the two jump scares, the glitches between them, the laugh
 * track and the quiet noises. Each player has their own, timed by {@link ScareClock}.
 *
 * <p>None of it hurts, moves or blocks anyone. It only runs while a player is actually playing: not
 * in the post office, a menu, a title card or spectator mode. If that changes halfway, it stops.
 */
public final class Scares {
    public static final String LAUGHS = "hold_for_laughs", DELIVERY = "special_delivery";
    public static final List<String> SCARES = List.of(LAUGHS, DELIVERY);
    private static final String SLIP = "color_slip", DROPOUT = "music_dropout", REPEAT = "nan_repeat";
    /** Everything /merrydeep scare can play. */
    public static final List<String> NAMES = Stream.concat(SCARES.stream(), Stream.of(SLIP, DROPOUT, REPEAT, "laugh", "creepy")).toList();

    // "Hold for laughs", in ticks from the music stopping
    public static final int TURN = 34, FACE = 52, FACE_GONE = 70;
    private static final double SIGHT = 24, MAILBOX_RANGE = 4.8;
    /** How long after a scare a jump or a dash is forgiven. */
    private static final int FLINCH = 40;
    /** Nothing at all happens for this long after a scare. */
    private static final int BREATHER = 8 * 20;

    /** The last scare a player had, kept so a new session doesn't open with the same one. */
    private static final AttachmentType<String> LAST = AttachmentRegistry.create(Merrydeep.id("last_scare"),
            b -> b.persistent(Codec.STRING).copyOnDeath());

    private static final Map<UUID, Session> SESSIONS = new HashMap<>();

    private static final class Session {
        final ScareClock clock;
        /** Until the client says otherwise. */
        boolean busy = true;
        String running, requested;
        int time, flinch, breather;
        final List<AudienceEntity> audience = new ArrayList<>();
        Entity prop;
        int glitchIn, creepyIn, strayLaughIn;
        /** Ticks until the laugh for the last joke, or -1. */
        int laughIn = -1;
        String heard;

        Session(ServerPlayer player) {
            RandomSource random = player.getRandom();
            this.clock = new ScareClock(SCARES, Config.get().scareLevel(), random::nextInt, player.getAttached(LAST));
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
        return !s.busy && player.isAlive() && !player.isSpectator() && !Town.inPostOffice(player);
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
        if (s.clock.due() && start(level, player, s, s.clock.next(), s.clock.overdue())) return;
        if (s.breather > 0) {
            s.breather--;
            return;
        }
        // Now and then a warning. Glitches come at other times too, so it can't be trusted.
        if (s.clock.left() == 60 && random.nextBoolean()) glitch(level, player, s, random.nextBoolean() ? SLIP : DROPOUT);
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

    /** Starts a scare if this is a good moment for it, or any moment at all when forced. */
    private static boolean start(ServerLevel level, ServerPlayer player, Session s, String scare, boolean force) {
        if (scare.equals(LAUGHS)) {
            List<AudienceEntity> seen = level.getEntitiesOfClass(AudienceEntity.class, player.getBoundingBox().inflate(SIGHT),
                    a -> a.getType() == Merrydeep.AUDIENCE && a.hasLineOfSight(player));
            if (!force && seen.stream().noneMatch(a -> ahead(player, a.position()) > 0.5)) return false;
            s.audience.addAll(seen);
            for (AudienceEntity a : seen) a.setMood(AudienceEntity.Mood.FROZEN);
            Cue.send(player, Cue.Kind.MUSIC_CUT, FACE_GONE + 50);
        } else {
            FeltArmEntity arm = Merrydeep.FELT_ARM.create(level, EntitySpawnReason.EVENT);
            if (arm == null || !placeArm(level, player, arm, force)) return false;
            level.addFreshEntity(arm);
            s.prop = arm;
            Cue.send(player, Cue.Kind.MUSIC_CUT, 80);
            Cue.send(player, Cue.Kind.MAILBOX_STING, 0);
            Cue.send(player, Cue.Kind.COLOR_SLIP, 20);
        }
        s.running = scare;
        s.time = 0;
        s.flinch = FACE_GONE + FLINCH;
        s.laughIn = -1;
        s.clock.restart(Config.get().scareLevel(), scare);
        player.setAttached(LAST, scare);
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
        if (!force) return false;
        Vec3 look = Vec3.directionFromRotation(0, player.getYRot());
        BlockPos pos = BlockPos.containing(player.position().add(look.scale(2.6)));
        if (!level.getBlockState(pos).is(Blocks.WATER) || !level.getBlockState(pos.above()).is(Blocks.WATER)
                || level.getBlockState(pos.below()).is(Blocks.WATER)) return false;
        Vec3 at = Vec3.atBottomCenterOf(pos);
        arm.snapTo(at.x, at.y, at.z, player.getYRot() + 180f, 0f);
        return true;
    }

    /** How squarely the player is facing somewhere: 1 straight at it, 0 side on, -1 behind. */
    private static double ahead(ServerPlayer player, Vec3 at) {
        Vec3 way = at.subtract(player.position()).multiply(1, 0, 1).normalize();
        return way.dot(Vec3.directionFromRotation(0, player.getYRot()));
    }

    private static void run(ServerLevel level, ServerPlayer player, Session s) {
        int t = ++s.time;
        if (s.running.equals(DELIVERY)) {
            if (t > FeltArmEntity.LIFE) finish(s);
            return;
        }
        if (t >= TURN) {
            for (AudienceEntity a : s.audience) {
                a.setMood(AudienceEntity.Mood.STARING);
                float yaw = (float) Math.toDegrees(Math.atan2(player.getZ() - a.getZ(), player.getX() - a.getX())) - 90f;
                a.setYRot(yaw);
                a.setYBodyRot(yaw);
                a.setYHeadRot(yaw);
            }
        }
        if (t == FACE) {
            AudienceEntity face = Merrydeep.AUDIENCE_FACE.create(level, EntitySpawnReason.EVENT);
            face.setNoAi(true);
            face.setNoGravity(true);
            face.setPermanentlyInvulnerable(true);
            face.setSilent(true);
            face.noPhysics = true;
            face.setVariant(player.getRandom().nextInt(AudienceEntity.VARIANTS));
            // Close by is enough: the client draws it right in front of whoever is looking.
            face.snapTo(player.getX(), player.getY(), player.getZ(), 0f, 0f);
            level.addFreshEntity(face);
            s.prop = face;
            s.flinch = FACE_GONE - FACE + FLINCH;
            Cue.send(player, Cue.Kind.FACE_STING, 0);
            Cue.send(player, Cue.Kind.COLOR_SLIP, FACE_GONE - FACE);
        }
        if (t > FACE && s.prop != null) s.prop.setPos(player.position());
        if (t >= FACE_GONE) finish(s);
    }

    /** Puts the town back as it was. */
    private static void finish(Session s) {
        if (s.prop != null) s.prop.discard();
        s.prop = null;
        for (AudienceEntity a : s.audience) a.setMood(AudienceEntity.Mood.CALM);
        s.audience.clear();
        if (s.running != null) s.breather = BREATHER;
        s.running = null;
    }

    private static void stop(ServerPlayer player, Session s) {
        finish(s);
        Cue.send(player, Cue.Kind.CLEAR, 0);
    }

    // ---------------------------------------------------------------- the small ones

    private static void glitch(ServerLevel level, ServerPlayer player, Session s, String name) {
        switch (name) {
            case "laugh" -> laugh(level, player);
            case "creepy" -> creepy(level, player);
            case DROPOUT -> Cue.send(player, Cue.Kind.MUSIC_CUT, 50 + player.getRandom().nextInt(40));
            case REPEAT -> {
                NanEntity nan = s.heard == null ? null : level.getEntitiesOfClass(NanEntity.class, player.getBoundingBox().inflate(SIGHT)).stream().findFirst().orElse(null);
                if (nan == null) {
                    Cue.send(player, Cue.Kind.COLOR_SLIP, 20);
                    return;
                }
                JustDesserts.say(player, s.heard);
                hear(player, SoundEvents.DOLPHIN_AMBIENT, SoundSource.NEUTRAL, nan.position(), 0.8f, 0.45f);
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

    /** 0: on cue. 1: late. 2: also when nothing was funny. 3: from right behind you. */
    private static int stage(ServerLevel level) {
        ShowState state = ShowState.get(level.getServer());
        return state.fuse() || state.delivered() >= 5 ? 3 : state.delivered() / 2;
    }

    private static void laugh(ServerLevel level, ServerPlayer player) {
        int stage = stage(level);
        boolean wrong = stage == 3 || stage == 2 && player.getRandom().nextBoolean();
        Vec3 from = player.getEyePosition();
        if (stage == 3) from = from.subtract(Vec3.directionFromRotation(0, player.getYRot()).scale(1.5));
        hear(player, wrong ? Merrydeep.LAUGH_WRONG : Merrydeep.LAUGH, SoundSource.AMBIENT, from, stage == 3 ? 0.75f : 0.5f, 1f);
    }

    /** Only this player hears it. */
    private static void hear(ServerPlayer player, SoundEvent sound, SoundSource source, Vec3 at, float volume, float pitch) {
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

    /** Remembers Nan's last line, in case she says it again. */
    static void heard(ServerPlayer player, String line) {
        session(player).heard = line;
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

    /** What's playing now, or null. */
    public static String running(ServerPlayer player) {
        return session(player).running;
    }

    /** For tests: this player's clock, to wind forward. */
    public static ScareClock clock(ServerPlayer player) {
        return session(player).clock;
    }
}
