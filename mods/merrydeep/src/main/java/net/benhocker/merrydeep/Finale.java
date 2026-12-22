package net.benhocker.merrydeep;

import static net.benhocker.merrydeep.Town.FLOOR;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import net.benhocker.merrydeep.entity.AudienceEntity;
import net.benhocker.merrydeep.entity.SetPieceEntity;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.BossEvent;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * The Big Applause, in three cues: LAUGH (keep moving), CLAP (drum on the beat) and QUIET (sneak).
 * Breaking the cue brings the Audience out of their seats, and here they can hurt you.
 *
 * <p>Only which cue it's on is saved. Dying, leaving and quitting all do the same thing: with nobody on
 * the set the cue is struck, and it starts again from its "stand by" when somebody comes back.
 */
public final class Finale {
    /** What ShowState.finale() counts. 1 to 3 are the cues. */
    public static final int NOT_YET = 0, LAUGH = 1, CLAP = 2, QUIET = 3, OFF_THE_AIR = 4;
    private static final String[] CUES = {"", "LAUGH", "CLAP", "QUIET"};
    private static final String[] COLORS = {"", "yellow", "aqua", "red"};
    private static final String[] RULES = {"",
            "LAUGH: keep moving, and keep out of the spotlights. Hold right-click on each lit socket to jam a fuse in it.",
            "CLAP: hit whichever floor drum lights up, to hold the shell open. In between, jam the last two sockets.",
            "QUIET: sneak. Not a sound. Cross the seats to the pearl at the back and cut its cable with Coco's scissors."};
    private static final String[] CAUGHT = {"", "You stopped. They didn't.", "The shell came down. They clapped for you.", "They heard that."};

    /** Fair warning before each cue, in ticks. The first has a title card to wait for as well. */
    public static final int STAND_BY = 100, CURTAIN_UP = 160;
    private static final int PUSHES = 5, PUSH_GAP = 6, SNIPS = 3, SNIP_GAP = 20, SNIP_NOISE = 20;
    private static final float DAMAGE = 5;
    /** The Audience can't come for the same person again until this long after the last time. */
    private static final int MERCY = 60;
    private static final int RESCUE = 90;
    private static final int LUNGE = 8, LUNGE_OVER = 18;
    private static final double LIGHT_SPEED = 0.1, LIGHT_SIZE = 1.9;

    /** How everyone talks once nobody's writing it for them. */
    private static final String[][] VOICES = {
            {"Oh. Is that my voice? It's lower than I thought. I'm Nan. I don't even like pudding.",
                    "I might make soup, love. I've always wanted to make a soup.", "You can sit down, if you like. You don't have to carry anything."},
            {"You can all stop smiling now. ...Ow. Ow. That's been on since the pilot.",
                    "I'm shaving my head. Tell everyone. Actually, don't. I'd like to have one secret.", "They got up and went home, my ladies. On their own legs. I waved."},
            {"It's Saturday. Listen to me. It's SATURDAY.",
                    "I let them all run at their own speed. It's noon in here somewhere. It's always noon somewhere.", "I'm not angry. I was written angry. I'm mostly tired, and quite short."},
            {"And the weather for today: I don't know. I don't know! Isn't that wonderful?",
                    "It might rain. Down here! I'd like to see that.", "I went and looked behind the sun. It's just the back of the sun."}};
    private static final int LINE_EVERY = 60, FIRST_LINE = 90, CREDITS = FIRST_LINE + 5 * LINE_EVERY, OVER = CREDITS + 320, IN_THE_DARK = 20, DARK_FOR = 46;
    private static final String CAST = "Nan Dollop: puddings\nCoco Plume: hair\nMr. Thimble: time\nGale Flatly: weather\nThe Audience: themselves\nThe mail carrier: you\n \nMerrydeep is off the air.";

    private static final class Lunge {
        final AudienceEntity who;
        final ServerPlayer at;
        final Vec3 home;
        int time;

        Lunge(AudienceEntity who, ServerPlayer at) {
            this.who = who;
            this.at = at;
            this.home = who.position();
        }
    }

    /** One go at one cue. */
    private static final class Run {
        final int phase;
        int time, standBy, doorOpen;
        /** Of this cue's own two sockets: how far in each fuse is. Five is jammed. */
        final int[] pushes = new int[2];
        long lastPush;
        float shell = Rules.SHELL;
        int teeth, drum = -1, snips;
        boolean lit;
        /** Where the beat is, and when the last drum went out. The first lights a second after the sign changes. */
        int beat = Rules.BEAT - 20, dark;
        final List<SetPieceEntity> lights = new ArrayList<>();
        final Map<UUID, Integer> meters = new HashMap<>(), mercy = new HashMap<>();
        final Map<UUID, Vec3> last = new HashMap<>();
        final List<Lunge> lunges = new ArrayList<>();
        final ServerBossEvent power, meter;

        Run(int phase) {
            this.phase = phase;
            this.power = new ServerBossEvent(UUID.randomUUID(), Component.literal("The Big Applause"), BossEvent.BossBarColor.PINK, BossEvent.BossBarOverlay.NOTCHED_6);
            this.meter = new ServerBossEvent(UUID.randomUUID(), Component.literal("Stand by"), BossEvent.BossBarColor.WHITE, BossEvent.BossBarOverlay.PROGRESS);
        }
    }

    private static Run run;
    private static final List<AudienceEntity> SEATED = new ArrayList<>();
    /** Ticks since the cable was cut, or -1. */
    private static int ending = -1;

    private Finale() {}

    static int phase(ServerLevel level) {
        return ShowState.get(level.getServer()).finale();
    }

    private static void phase(ServerLevel level, int phase) {
        ShowState.get(level.getServer()).withFinale(phase).save(level.getServer());
    }

    /** The town after the last episode. */
    static boolean calm(ServerLevel level) {
        return ShowState.get(level.getServer()).calm();
    }

    /** On the set during the show, or watching how it ends. Nothing else frightening gets to happen then. */
    static boolean busy(ServerPlayer player) {
        int phase = phase(player.level());
        return ending >= 0 || phase >= LAUGH && phase <= QUIET && Clam.inside(player);
    }

    static String voice(ServerLevel level, Mission m) {
        String[] lines = VOICES[m.ordinal()];
        return lines[level.getRandom().nextInt(lines.length)];
    }

    // ---------------------------------------------------------------- the door

    /** Right-clicking the stage door, or a socket beside it. */
    static void knock(ServerPlayer player) {
        ServerLevel level = player.level();
        if (Missions.progress(level).fuses() < Mission.values().length) {
            player.sendOverlayMessage(Component.literal("Locked. Four sockets, four fuses, and somebody clapping, a long way in.").withStyle(ChatFormatting.RED));
        } else if (phase(level) == NOT_YET) {
            begin(level, LAUGH);
        }
    }

    /** Opens the stage door on a clam that's ready to start from a given cue. Also how it's replayed. */
    static void begin(ServerLevel level, int phase) {
        strike(level);
        ending = -1;
        if (Missions.progress(level).fuses() < Mission.values().length) Missions.setFuses(level, Mission.values().length);
        if (calm(level)) Town.stir(level);
        Town t = new Town(level, false);
        t.fill(Town.STREET_END + 1, FLOOR + 1, 0, Town.STREET_END + 12, FLOOR + 12, 0, Town.WATER);      // the prop that would be in the way
        t.fill(Town.STREET_END, FLOOR + 1, -1, Town.STREET_END, FLOOR + 5, 1, Town.WATER);
        t.fill(Town.STREET_END, FLOOR, -1, Clam.X - 25, FLOOR, 1, Merrydeep.PLYWOOD);
        Clam.build(level);
        Clam.sign(level, "ON AIR", "red");
        phase(level, phase);
        ShowState state = ShowState.get(level.getServer());
        state.withMail(state.mail() & ~ShowState.SAVED).save(level.getServer());
        level.playSound(null, Town.STREET_END, FLOOR + 2, 0, SoundEvents.IRON_DOOR_OPEN, SoundSource.BLOCKS, 2f, 0.5f);
        Missions.narrate(level, "The four fuses hum together, a little sharp. The stage door opens. Behind it, something very large is holding its breath.");
    }

    // ---------------------------------------------------------------- the show

    static void tick(ServerLevel level) {
        if (ending >= 0) {
            end(level);
            return;
        }
        int phase = phase(level);
        List<ServerPlayer> cast = level.players().stream().filter(p -> !p.isSpectator() && p.isAlive() && Clam.inside(p)).toList();
        if (phase < LAUGH || phase > QUIET || cast.isEmpty()) {
            if (run != null) strike(level);
            return;
        }
        if (run == null || run.phase != phase) open(level, phase, cast);
        Run r = run;
        r.time++;
        bars(r, cast);
        lunge(level, cast);
        if (r.doorOpen > 0 && --r.doorOpen == 0) Clam.exit(level, false);
        if (r.standBy > 0) {
            if (--r.standBy == 0) cue(level, cast);
            else if (r.standBy % 20 == 0) {
                for (ServerPlayer p : cast) {
                    Missions.hint(p, "Stand by for " + CUES[phase] + "... " + r.standBy / 20);
                    Scares.hear(p, SoundEvents.NOTE_BLOCK_HAT.value(), SoundSource.AMBIENT, p.getEyePosition(), 0.7f, 1f);
                }
            }
            return;
        }
        for (ServerPlayer p : cast) r.mercy.computeIfPresent(p.getUUID(), (id, left) -> left > 1 ? left - 1 : null);
        switch (phase) {
            case LAUGH -> laugh(level, cast);
            case CLAP -> clap(level, cast);
            default -> quiet(level, cast);
        }
        // Only from here on: being caught can empty the stage, and finishing a cue can end the run.
        if (run == r) for (ServerPlayer p : cast) r.last.put(p.getUUID(), p.position());
    }

    private static void open(ServerLevel level, int phase, List<ServerPlayer> cast) {
        strikeSet();
        run = new Run(phase);
        run.standBy = phase == LAUGH ? CURTAIN_UP : STAND_BY;
        Clam.jammed(level, 2 * (phase - 1));
        Clam.teeth(level, 0);
        Clam.drum(level, -1, false);
        Clam.exit(level, false);
        Clam.sign(level, "STAND BY", "white");
        if (SEATED.isEmpty() || SEATED.stream().anyMatch(a -> a.isRemoved())) seat(level);
        for (AudienceEntity a : SEATED) a.setMood(phase == QUIET ? AudienceEntity.Mood.FROZEN : AudienceEntity.Mood.CALM);
        for (ServerPlayer p : cast) {
            Scares.hush(p);
            if (phase == LAUGH) TitleCard.show(p, "THE BIG APPLAUSE", "in which you are the show");
            fuses(p, 2 * (QUIET - phase));
            if (phase == QUIET) scissors(p);
            p.sendSystemMessage(Component.literal(RULES[phase]).withStyle(ChatFormatting.AQUA));
        }
    }

    /** The sign changes, and now it counts. */
    private static void cue(ServerLevel level, List<ServerPlayer> cast) {
        Run r = run;
        Clam.sign(level, CUES[r.phase], COLORS[r.phase]);
        for (ServerPlayer p : cast) Scares.hear(p, r.phase == LAUGH ? Merrydeep.LAUGH : SoundEvents.NOTE_BLOCK_BELL.value(), SoundSource.AMBIENT, p.getEyePosition(), 1f, 1f);
        if (r.phase == LAUGH) {
            for (int side = -1; side <= 1; side += 2) {
                SetPieceEntity light = Merrydeep.SPOTLIGHT.create(level, EntitySpawnReason.EVENT);
                light.snapTo(Clam.STAGE.x + 7, FLOOR + 1, Clam.STAGE.z + side * 7, 0f, 0f);
                level.addFreshEntity(light);
                r.lights.add(light);
            }
        }
    }

    private static void bars(Run r, List<ServerPlayer> cast) {
        for (ServerBossEvent bar : List.of(r.power, r.meter)) {
            for (ServerPlayer p : List.copyOf(bar.getPlayers())) if (!cast.contains(p)) bar.removePlayer(p);
            for (ServerPlayer p : cast) bar.addPlayer(p);
        }
        // Six notches: four fuses, then two for the cable.
        r.power.setProgress(Math.max(0, 1 - (2 * (r.phase - 1) + jams(r) + 2f * r.snips / SNIPS) / 6));
        float worst = r.meters.values().stream().max(Comparator.naturalOrder()).orElse(0) / (float) Rules.LIMIT;
        r.meter.setName(Component.literal(r.standBy > 0 ? "Stand by for " + CUES[r.phase] : switch (r.phase) {
            case LAUGH -> "Their patience";
            case CLAP -> "The shell";
            default -> "Your noise";
        }));
        r.meter.setProgress(r.standBy > 0 ? 0 : r.phase == CLAP ? r.shell / Rules.SHELL : r.phase == LAUGH ? 1 - worst : worst);
        boolean bad = r.phase == CLAP ? r.shell < 35 : worst > 0.5f;
        r.meter.setColor(bad ? BossEvent.BossBarColor.RED : r.lit ? BossEvent.BossBarColor.YELLOW : BossEvent.BossBarColor.WHITE);
    }

    private static int jams(Run r) {
        return (r.pushes[0] >= PUSHES ? 1 : 0) + (r.pushes[1] >= PUSHES ? 1 : 0);
    }

    /** How far they've gone along the ground since last tick. */
    private static double moved(Run r, ServerPlayer p) {
        Vec3 last = r.last.getOrDefault(p.getUUID(), p.position());
        return p.position().subtract(last).horizontalDistance();
    }

    private static void laugh(ServerLevel level, List<ServerPlayer> cast) {
        Run r = run;
        for (int i = 0; i < r.lights.size(); i++) {
            SetPieceEntity light = r.lights.get(i);
            ServerPlayer prey = cast.get(i % cast.size());
            // The second one goes for where you're heading.
            Vec3 to = i == 0 ? prey.position() : prey.position().add(prey.position().subtract(r.last.getOrDefault(prey.getUUID(), prey.position())).multiply(12, 0, 12));
            Vec3 way = to.subtract(light.position()).multiply(1, 0, 1);
            if (way.length() > LIGHT_SPEED) way = way.normalize().scale(LIGHT_SPEED);
            light.setPos(light.getX() + way.x, FLOOR + 1, light.getZ() + way.z);
        }
        for (ServerPlayer p : cast) {
            boolean lit = r.lights.stream().anyMatch(l -> l.position().subtract(p.position()).horizontalDistance() < LIGHT_SIZE);
            int meter = Rules.still(r.meters.getOrDefault(p.getUUID(), 0), moved(r, p), lit);
            r.meters.put(p.getUUID(), meter);
            if (meter >= Rules.LIMIT && caught(p)) {
                // Back to the wings, or they'd still be sitting on you.
                for (int i = 0; i < r.lights.size(); i++) r.lights.get(i).setPos(Clam.STAGE.x + (p.getX() > Clam.X ? -8 : 8), FLOOR + 1, Clam.STAGE.z + (i == 0 ? -7 : 7));
            } else if (r.time % 5 == 0) {
                if (meter > Rules.LIMIT / 3) Missions.hint(p, lit ? "Get out of the light!" : "Keep moving!");
                else sockets(level, p);
            }
        }
        if (r.time % 130 == 0) for (ServerPlayer p : cast) Scares.hear(p, Merrydeep.LAUGH_WRONG, SoundSource.AMBIENT, Clam.STAGE.add(8, 3, 0), 0.6f, 1f);
    }

    private static void clap(ServerLevel level, List<ServerPlayer> cast) {
        Run r = run;
        int beat = r.beat++ % Rules.BEAT;
        if (beat == 0) {
            r.drum = Rules.drum(r.drum, level.getRandom().nextInt(12));
            r.lit = true;
            Clam.drum(level, r.drum, false);
            Vec3 at = Vec3.atLowerCornerOf(Clam.DRUMS[r.drum]).add(1, 1, 1);
            for (ServerPlayer p : cast) Scares.hear(p, SoundEvents.NOTE_BLOCK_BASEDRUM.value(), SoundSource.AMBIENT, at, 1.5f, 1f);
        } else if (beat == Rules.LIT - Rules.FADE && r.lit) {
            Clam.drum(level, r.drum, true);
            Vec3 at = Vec3.atLowerCornerOf(Clam.DRUMS[r.drum]).add(1, 1, 1);
            for (ServerPlayer p : cast) Scares.hear(p, SoundEvents.NOTE_BLOCK_HAT.value(), SoundSource.AMBIENT, at, 1.2f, 0.8f);
        } else if (beat == Rules.LIT && r.lit) {
            r.lit = false;
            r.dark = r.time;
            Clam.drum(level, -1, false);
        }
        r.shell -= Rules.CLOSING;
        if (r.shell <= 0) {
            r.shell = Rules.SHELL * 0.6f;
            for (ServerPlayer p : cast) caught(p);
        }
        int teeth = Rules.teeth(r.shell);
        if (teeth != r.teeth) {
            Clam.teeth(level, teeth);
            r.teeth = teeth;
            level.playSound(null, Clam.X - 20, FLOOR + 6, 0, SoundEvents.WOODEN_DOOR_CLOSE, SoundSource.BLOCKS, 2f, 0.5f);
        }
        if (r.time % 20 == 0) for (ServerPlayer p : cast) Cue.send(p, Cue.Kind.MUSIC_CUT, 30);     // or there'd be two beats
        if (r.time % 5 == 0) {
            Vec3 at = r.lit ? Vec3.atLowerCornerOf(Clam.DRUMS[r.drum]).add(1, 1, 1) : null;
            for (int i = 0; at != null && i < 6; i++) level.sendParticles(ParticleTypes.END_ROD, at.x, at.y + 0.3 + i * 0.4, at.z, 1, 0.1, 0.1, 0.1, 0);
            for (ServerPlayer p : cast) {
                sockets(level, p);
                if (r.time - r.lastPush <= 20 && beat > 20) continue;        // let them see how the fuse is going, unless a drum's just lit
                if (at != null) Missions.hint(p, Rules.way(Missions.yaw(at.x - p.getX(), at.z - p.getZ()) - p.getYRot()));
                else if (r.shell < 35) Missions.hint(p, "The shell is closing! Hit the lit drum.");
            }
        }
    }

    private static void quiet(ServerLevel level, List<ServerPlayer> cast) {
        Run r = run;
        int worst = 0;
        for (ServerPlayer p : cast) {
            int meter = Rules.noise(r.meters.getOrDefault(p.getUUID(), 0), moved(r, p), p.isShiftKeyDown(), p.isSprinting());
            r.meters.put(p.getUUID(), meter);
            worst = Math.max(worst, meter);
            if (meter >= Rules.LIMIT) caught(p);
            if (r.time % 20 == 1) {
                Cue.send(p, Cue.Kind.HUSH, 40);
                scissors(p);
            }
            if (r.time % 5 != 0) continue;
            if (meter > Rules.LIMIT / 3) Missions.hint(p, "Shhh! Sneak, or stand still.");
            else Missions.guide(p, Clam.CABLE.getX() + 0.5, FLOOR + 6, 0.5, p.isHolding(Merrydeep.SET_SCISSORS) ? "Right-click the cable under the pearl to cut it." : "Hold Coco's scissors, and sneak to the pearl.");
        }
        AudienceEntity.Mood mood = worst > Rules.LIMIT / 3 ? AudienceEntity.Mood.STARING : AudienceEntity.Mood.FROZEN;
        for (AudienceEntity a : SEATED) {
            if (a.getMood() != mood) a.setMood(mood);
            if (mood == AudienceEntity.Mood.STARING) face(a, cast.getFirst().position());
        }
    }

    /** Points out the sockets still to do. */
    private static void sockets(ServerLevel level, ServerPlayer p) {
        Run r = run;
        for (int i = 0; i < 2; i++) {
            if (r.pushes[i] >= PUSHES) continue;
            BlockPos s = Clam.SOCKETS[2 * (r.phase - 1) + i];
            for (int k = 0; k < 6; k++) level.sendParticles(p, ParticleTypes.END_ROD, true, true, s.getX() + 0.5, s.getY() + 2 + k * 0.6, s.getZ() + 0.5, 1, 0.05, 0.1, 0.05, 0);
        }
        int left = 2 - jams(r);
        if (r.time - r.lastPush > 20) Missions.hint(p, CUES[r.phase] + (r.phase == LAUGH ? ": keep moving. " : ": hit the lit drum. ") + left + (left == 1 ? " socket" : " sockets") + " to jam. Hold right-click.");
    }

    // ---------------------------------------------------------------- what the player does

    /** Right-clicking or hitting something in the clam. False if it isn't part of the show. */
    static boolean touch(ServerPlayer player, BlockPos pos, BlockState state) {
        int drum = Clam.drumAt(pos);
        boolean socket = isSocket(state), cable = state.is(Merrydeep.POWER_CABLE);
        if (pos.getX() <= Town.STREET_END || drum < 0 && !socket && !cable) return false;
        ServerLevel level = player.level();
        if (run == null || run.standBy > 0 || ending >= 0 || !Clam.inside(player)) return true;
        if (drum >= 0 && run.phase == CLAP) drum(level, player, drum);
        if (socket) for (int i = 0; i < 2 && run != null && run.phase != QUIET; i++) if (pos.equals(Clam.SOCKETS[2 * (run.phase - 1) + i])) push(level, player, i);
        if (cable && run != null && run.phase == QUIET) snip(level, player);
        return true;
    }

    /** Jammed ones too, or still holding right-click when it goes in would use whatever's in your hand. */
    static boolean isSocket(BlockState state) {
        return state.is(Merrydeep.FUSE_SOCKET) || state.is(Merrydeep.FUSE_SOCKET_JAMMED);
    }

    private static void drum(ServerLevel level, ServerPlayer player, int drum) {
        Run r = run;
        if (r.time - r.lastPush < 5) return;        // one hit can arrive twice
        r.lastPush = r.time;
        if (r.lit && drum == r.drum) {
            r.lit = false;
            r.dark = r.time;
            r.shell = Math.min(Rules.SHELL, r.shell + Rules.CLAP);
            Clam.drum(level, -1, false);
            level.playSound(null, player.blockPosition(), SoundEvents.NOTE_BLOCK_BELL.value(), SoundSource.BLOCKS, 1f, 1.2f);
            Missions.hint(player, "On the beat!");
        } else if (!r.lit && drum == r.drum && r.time - r.dark <= Rules.GRACE) {
            Missions.hint(player, "Just missed it. Wait for the next one.");
        } else {
            r.shell -= Rules.OFF_BEAT;
            level.playSound(null, player.blockPosition(), SoundEvents.NOTE_BLOCK_DIDGERIDOO.value(), SoundSource.BLOCKS, 1f, 0.6f);
            Missions.hint(player, "Off the beat. Wait for one to light up.");
        }
    }

    /** It doesn't fit. That's the idea. */
    private static void push(ServerLevel level, ServerPlayer player, int i) {
        Run r = run;
        if (r.pushes[i] >= PUSHES || r.time - r.lastPush < PUSH_GAP) return;
        r.lastPush = r.time;
        int push = ++r.pushes[i];
        BlockPos at = Clam.SOCKETS[2 * (r.phase - 1) + i];
        level.playSound(null, at, SoundEvents.ANVIL_LAND, SoundSource.BLOCKS, 0.35f, 0.9f + 0.15f * push);
        level.sendParticles(ParticleTypes.ELECTRIC_SPARK, at.getX() + 0.5, at.getY() + 0.5, at.getZ() + 0.5, 4 * push, 0.5, 0.4, 0.5, 0.1);
        Missions.hint(player, push < PUSHES ? "It doesn't fit. " + "|".repeat(push) + ".".repeat(PUSHES - push) + " Push harder." : "Jammed!");
        if (push < PUSHES) return;
        Clam.socket(level, 2 * (r.phase - 1) + i, true);
        level.playSound(null, at, Merrydeep.CLOCK_STOP, SoundSource.BLOCKS, 1f, 1.3f);
        player.getInventory().clearOrCountMatchingItems(s -> s.is(Merrydeep.BROADCAST_FUSE), false, 1, player.inventoryMenu.getCraftSlots());
        if (jams(r) == 2) phase(level, r.phase + 1);
    }

    private static void snip(ServerLevel level, ServerPlayer player) {
        Run r = run;
        if (!player.isHolding(Merrydeep.SET_SCISSORS)) {
            Missions.hint(player, "Not with your hands. Hold Coco's scissors.");
            return;
        }
        if (r.time - r.lastPush < SNIP_GAP) return;
        r.lastPush = r.time;
        r.snips++;
        r.meters.merge(player.getUUID(), SNIP_NOISE, Integer::sum);
        level.sendParticles(ParticleTypes.ELECTRIC_SPARK, Clam.CABLE.getX() + 0.2, FLOOR + 2.5, 0.5, 14, 0.3, 0.5, 0.3, 0.1);
        Missions.hint(player, "Snip. " + (SNIPS - r.snips) + " more. Not too quickly.");
        if (r.snips >= SNIPS) cut(level, player);
    }

    /** Exactly as many fuses as there are sockets left. The show doesn't get to keep any. */
    private static void fuses(ServerPlayer player, int count) {
        int spare = player.getInventory().countItem(Merrydeep.BROADCAST_FUSE) - count;
        if (spare > 0) player.getInventory().clearOrCountMatchingItems(s -> s.is(Merrydeep.BROADCAST_FUSE), false, spare, player.inventoryMenu.getCraftSlots());
        for (; spare < 0; spare++) Show.give(player, new ItemStack(Merrydeep.BROADCAST_FUSE));
    }

    private static void scissors(ServerPlayer player) {
        if (Missions.has(player, Merrydeep.SET_SCISSORS)) return;
        Show.give(player, new ItemStack(Merrydeep.SET_SCISSORS));
        player.sendSystemMessage(Component.literal("A spare pair of Coco's scissors is on the seat beside you. She thinks of everything.").withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
    }

    // ---------------------------------------------------------------- the Audience

    private static void seat(ServerLevel level) {
        SEATED.forEach(a -> a.discard());
        SEATED.clear();
        for (Vec3 at : Clam.places()) {
            AudienceEntity a = Scares.extra(level, Merrydeep.AUDIENCE_SEATED, at.x, at.y, at.z, 0f);
            a.setVariant(SEATED.size() % AudienceEntity.VARIANTS);
            face(a, Clam.STAGE);
            SEATED.add(a);
        }
    }

    private static void face(AudienceEntity a, Vec3 at) {
        Scares.turn(a, Missions.yaw(at.x - a.getX(), at.z - a.getZ()));
    }

    /** Three of them get up. Returns false if it's too soon after the last time. */
    private static boolean caught(ServerPlayer player) {
        Run r = run;
        r.meters.put(player.getUUID(), 0);
        if (r.mercy.containsKey(player.getUUID())) return false;
        r.mercy.put(player.getUUID(), MERCY);
        SEATED.stream().filter(a -> r.lunges.stream().noneMatch(l -> l.who == a)).sorted(Comparator.comparingDouble(a -> a.distanceToSqr(player))).limit(3)
                .forEach(a -> r.lunges.add(new Lunge(a, player)));
        Scares.hear(player, Merrydeep.LAUGH_WRONG, SoundSource.HOSTILE, player.getEyePosition(), Config.get().scareVolume(), 1.3f);
        player.sendOverlayMessage(Component.literal(CAUGHT[r.phase]).withStyle(ChatFormatting.RED));
        return true;
    }

    private static void lunge(ServerLevel level, List<ServerPlayer> cast) {
        Run r = run;
        ServerPlayer hit = null;
        for (Lunge l : r.lunges) {
            l.time++;
            l.who.setMood(AudienceEntity.Mood.STARING);
            Vec3 way = l.at.position().subtract(l.home);
            double near = Math.max(0, 1 - 0.9 / Math.max(0.9, way.length()));
            double there = l.time <= LUNGE ? l.time / (double) LUNGE : 1 - (l.time - LUNGE) / (double) (LUNGE_OVER - LUNGE);
            l.who.setPos(l.home.add(way.scale(near * there)).add(0, 1.5 * Math.sin(Math.PI * Math.clamp(there, 0, 1)), 0));
            face(l.who, l.at.position());
            if (l.time == LUNGE) hit = l.at;
            if (l.time < LUNGE_OVER && cast.contains(l.at)) continue;
            l.who.setPos(l.home);
            l.who.setMood(r.phase == QUIET ? AudienceEntity.Mood.FROZEN : AudienceEntity.Mood.CALM);
            face(l.who, Clam.STAGE);
            l.time = LUNGE_OVER;
        }
        r.lunges.removeIf(l -> l.time >= LUNGE_OVER);
        // Magic, so armor doesn't make it a different fight for different people. Four of these from full health.
        if (hit != null && cast.contains(hit)) hit.hurtServer(level, level.damageSources().magic(), DAMAGE);
    }

    /** What would have finished them, if Wick weren't at the emergency door. Once in every showing, and the cue carries on. */
    static boolean rescue(ServerPlayer player) {
        ServerLevel level = player.level();
        ShowState state = ShowState.get(level.getServer());
        if (run == null || !state.wick() || state.saved() || !Clam.inside(player)) return false;
        state.withMail(state.mail() | ShowState.SAVED).save(level.getServer());
        Run r = run;
        Clam.exit(level, true);
        r.doorOpen = RESCUE;
        Wick.hold(level, Clam.WINGS.add(-0.5, 0, -2), 0f, RESCUE);
        player.setHealth(player.getMaxHealth() / 2);
        player.clearFire();
        player.teleportTo(level, Clam.WINGS.x, Clam.WINGS.y, Clam.WINGS.z, Set.of(), -90f, 0f, true);
        r.last.remove(player.getUUID());
        r.meters.put(player.getUUID(), 0);
        r.mercy.put(player.getUUID(), 2 * MERCY);
        r.shell = Math.max(r.shell, Rules.SHELL * 0.6f);
        for (SetPieceEntity light : r.lights) light.setPos(Clam.STAGE.x + 7, FLOOR + 1, light.getZ());
        level.playSound(null, player.blockPosition(), SoundEvents.IRON_DOOR_OPEN, SoundSource.BLOCKS, 1.5f, 0.8f);
        Wick.say(player, "Got you! In here, quick. ...That's the hinge gone. I can't do that again. Go on. You nearly had it.");
        return true;
    }

    // ---------------------------------------------------------------- clearing up

    private static void strikeSet() {
        if (run == null) return;
        run.power.removeAllPlayers();
        run.meter.removeAllPlayers();
        run.lights.forEach(l -> l.discard());
        for (Lunge l : run.lunges) {
            l.who.setPos(l.home);
            face(l.who, Clam.STAGE);
        }
        run = null;
    }

    /** Nobody's on the set. */
    private static void strike(ServerLevel level) {
        strikeSet();
        SEATED.forEach(a -> a.discard());
        SEATED.clear();
        for (ServerPlayer p : level.players()) Cue.send(p, Cue.Kind.CLEAR, 0);
    }

    static void forget() {
        run = null;
        SEATED.clear();
        ending = -1;
    }

    /** They're leaving Merrydeep. */
    static void leave(ServerPlayer player) {
        if (run == null) return;
        run.power.removePlayer(player);
        run.meter.removePlayer(player);
    }

    /** The town has been put back to before the fourth fuse. */
    static void cancel(ServerLevel level) {
        if (phase(level) == NOT_YET) return;
        strike(level);
        ending = -1;
        phase(level, NOT_YET);
    }

    // ---------------------------------------------------------------- the last episode

    /** The power goes. Everything that has to be remembered happens now; the rest is for show. */
    private static void cut(ServerLevel level, ServerPlayer player) {
        strike(level);
        phase(level, OFF_THE_AIR);
        ending = 0;
        Clam.unplug(level);
        Clam.sign(level, "OFF AIR", "dark_gray");
        Town.settle(level);
        Show.give(player, new ItemStack(Merrydeep.PEARL_LAMP));
        for (ServerPlayer p : level.players()) {
            Cue.send(p, Cue.Kind.BLACKOUT, DARK_FOR);
            Cue.send(p, Cue.Kind.MUSIC_CUT, FIRST_LINE);
            Scares.hear(p, Merrydeep.CLOCK_STOP, SoundSource.AMBIENT, p.getEyePosition(), 1f, 0.5f);
        }
    }

    /** For the command: straight to how it ends. */
    static void finish(ServerPlayer player) {
        ServerLevel level = player.level();
        if (phase(level) == NOT_YET || calm(level)) begin(level, LAUGH);
        cut(level, player);
    }

    private static void end(ServerLevel level) {
        int t = ending++;
        if (t == IN_THE_DARK) {
            for (ServerPlayer p : List.copyOf(level.players())) p.teleportTo(level, 30.5, FLOOR + 1, 0.5, Set.of(), 0f, 0f, true);
        }
        if (t == FIRST_LINE - 30) Missions.narrate(level, "The lights come up, and it's only light. All down the street, the smiles come off.");
        for (Mission m : Mission.values()) {
            if (t == FIRST_LINE + m.ordinal() * LINE_EVERY) for (ServerPlayer p : level.players()) Missions.say(p, m, VOICES[m.ordinal()][0]);
        }
        if (t == FIRST_LINE + 4 * LINE_EVERY) Missions.narrate(level, "Nobody laughs. It's the good kind of quiet. In your bag, the pearl is humming something you know.");
        if (t == CREDITS) for (ServerPlayer p : level.players()) TitleCard.show(p, "MERRYDEEP", ShowState.get(level.getServer()).wick() ? CAST.replace("\n \n", "\nWick: lights\n") : CAST);
        if (t >= OVER || level.players().isEmpty()) ending = -1;
    }

    // ---------------------------------------------------------------- for tests

    /** What's happening, for the game test: cue, stand-by left, fuses in, snips, shell, the worst meter, drum lit. */
    public static int[] look() {
        Run r = run;
        return r == null ? null : new int[] {r.phase, r.standBy, r.pushes[0], r.pushes[1], r.snips, (int) r.shell,
                r.meters.values().stream().max(Comparator.naturalOrder()).orElse(0), r.lit ? r.drum : -1};
    }

    public static int ending() {
        return ending;
    }
}
