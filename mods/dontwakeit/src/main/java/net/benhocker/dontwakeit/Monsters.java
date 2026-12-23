package net.benhocker.dontwakeit;

import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import net.benhocker.dontwakeit.entity.MinerEntity.Mode;
import net.benhocker.dontwakeit.entity.PitEntity;
import net.benhocker.dontwakeit.entity.PitEntity.Kind;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

/** When the killable ones come, and how many: down the mine, in Lull after dark, and now and then outside your house at night. */
public final class Monsters {
    /** Where, with how long between them in ticks at the quicker pace, and how many there may be at once. */
    enum Place {
        MINE(1200, 2400, 4), LULL(1600, 2800, 4), HOME(5000, 9000, 2);

        final int least, most, crowd;

        Place(int least, int most, int crowd) {
            this.least = least;
            this.most = most;
            this.crowd = crowd;
        }
    }

    private static final class Wait {
        Place place;
        int left;
    }

    private static final Map<UUID, Wait> WAITS = new HashMap<>();
    /** The ones that have been explained since the world was opened. */
    private static final Set<Kind> MET = EnumSet.noneOf(Kind.class);

    private Monsters() {}

    static void forget() {
        WAITS.clear();
        MET.clear();
    }

    /** Where this player is, if it's somewhere they come. */
    static Place place(ServerPlayer player) {
        if (Mine.in(player)) return Place.MINE;
        if (!Haunt.inOverworld(player) || !Lull.cult(player.level())) return null;      // after dark
        if (Lull.near(player, 48)) return Place.LULL;
        return Spots.deep(player.level(), player) || Spots.home(player).equals(player.blockPosition()) ? null : Place.HOME;
    }

    static void tick(ServerPlayer player) {
        MinecraftServer server = player.level().getServer();
        if (server.getTickCount() % 20 != 0) return;
        Place place = Config.get().monsters() && Haunt.active(server) && !player.isCreative() ? place(player) : null;
        if (place == null) {
            WAITS.remove(player.getUUID());
            return;
        }
        Wait wait = WAITS.computeIfAbsent(player.getUUID(), id -> new Wait());
        if (wait.place != place) {
            wait.place = place;
            wait.left = between(player.getRandom(), place);
        }
        if ((wait.left -= 20) > 0 || !Haunt.ready(player) || waits(player) || Catch.resting(player) && place == Place.MINE) return;
        int here = near(player).size();
        int most = place == Place.MINE ? place.crowd - 1 + Math.clamp(Mine.floor(player.blockPosition()), 0, 1) : place.crowd;
        wait.left = here < most && send(player, place, most - here) ? between(player.getRandom(), place) : 100;
    }

    private static int between(RandomSource random, Place place) {
        return (int) ((place.least + random.nextInt(place.most - place.least)) * (Pace.action() ? 1 : 3));
    }

    /** One lot of them: a few of the given, something small, or once in a while the foreman, who comes by himself. */
    private static boolean send(ServerPlayer player, Place place, int room) {
        RandomSource random = player.getRandom();
        int floor = place == Place.MINE ? Math.max(0, Mine.floor(player.blockPosition())) : 0;
        boolean alone = near(player).isEmpty();
        float foreman = place == Place.HOME ? 0 : place == Place.LULL ? 0.2f : 0.15f * floor;
        Kind kind = alone && random.nextFloat() < foreman ? Kind.FOREMAN : place == Place.MINE && random.nextFloat() < 0.45f ? Kind.SNUFFER : Kind.GIVEN;
        int many = kind == Kind.FOREMAN ? 1 : Math.min(room, 1 + random.nextInt(2 + (floor > 0 ? 1 : 0)));
        boolean any = false;
        for (int i = 0; i < many; i++) any |= spawn(player, kind) != null;
        if (any) Haunt.happened(kind.name().toLowerCase(java.util.Locale.ROOT));
        return any;
    }

    /** Puts one somewhere near and out of sight, and lets you hear it. Null if there's nowhere. */
    static PitEntity spawn(ServerPlayer player, Kind kind) {
        ServerLevel level = player.level();
        BlockPos at = null;
        for (int i = 0; i < 12 && at == null; i++) {
            at = Mine.in(player) ? Spots.stand(level, player, 9, 20, 180, true) : outside(player);
            if (at != null && Spots.seen(player, Vec3.atCenterOf(at).add(0, 1, 0))) at = null;
        }
        PitEntity monster = at == null ? null : type(kind).create(level, EntitySpawnReason.EVENT);
        if (monster == null) return null;
        monster.snapTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, player.getRandom().nextFloat() * 360, 0);
        monster.dress(player.getRandom().nextInt(4));
        level.addFreshEntity(monster);
        level.playSound(null, at, PitEntity.warning(kind), SoundSource.HOSTILE, 2f, 1f);
        if (MET.add(kind)) Haunt.tell(player, switch (kind) {
            case GIVEN -> "Iron, dragged over stone. The ones Lull gave it are still working. They've been a long time out of the light, and can't bear it.";
            case SNUFFER -> "Something small is clicking its teeth. It eats light. Throw it a torch and it won't look at anything else.";
            case FOREMAN -> "A whistle. The foreman never needed eyes to know who was slacking. Creep, or stand still, and he won't know you're there.";
        });
        return monster;
    }

    /** On the ground under the sky, 14 to 26 blocks off, and not on anybody's roof. */
    private static BlockPos outside(ServerPlayer player) {
        ServerLevel level = player.level();
        double angle = player.getRandom().nextDouble() * Math.TAU, far = 14 + player.getRandom().nextInt(13);
        BlockPos at = Spots.surface(level, (int) (player.getX() + far * Math.cos(angle)), (int) (player.getZ() + far * Math.sin(angle)));
        return at != null && Spots.canStand(level, at) && level.canSeeSky(at) && !Digs.made(level, at.below()) && !Digs.placedByHand(level, at.below()) && Math.abs(at.getY() - player.getY()) < 10 ? at : null;
    }

    static EntityType<PitEntity> type(Kind kind) {
        return switch (kind) {
            case GIVEN -> Things.GIVEN;
            case SNUFFER -> Things.SNUFFER;
            case FOREMAN -> Things.FOREMAN;
        };
    }

    static List<PitEntity> near(ServerPlayer player) {
        return PitEntity.all(player.level()).stream().filter(m -> m.distanceTo(player) < 48).toList();
    }

    static void clear(MinecraftServer server) {
        for (ServerLevel level : server.getAllLevels()) PitEntity.all(level).forEach(m -> m.sink(level));
    }

    /** Whether one may go on being here. Not by day, not during a quiet, not switched off, and not with nobody about. */
    public static boolean welcome(ServerLevel level, PitEntity monster) {
        return Config.get().monsters() && Haunt.active(level.getServer()) && (Mine.in(monster) || Lull.cult(level)) && level.getNearestPlayer(monster, 56) != null;
    }

    /** Whether somebody worse is after this player. There's one hunter at a time, and they aren't it. */
    public static boolean waits(ServerPlayer player) {
        return Others.taken(player) || Others.hunted(player)
                || Hunt.all(player.level()).stream().anyMatch(m -> m.mode() != Mode.WATCH && m.mode() != Mode.STILL);
    }

    /** Half as hard in a peaceful world, where nothing else would touch you at all. */
    public static float harm(ServerLevel level, float harm) {
        return harm * switch (level.getDifficulty()) {
            case PEACEFUL -> 0.5f;
            case EASY -> 0.7f;
            case NORMAL -> 1;
            case HARD -> 1.4f;
        };
    }

    /** Something in your hand that they can't look at. */
    public static boolean light(ItemStack held) {
        return held.is(Items.TORCH) || held.is(Items.LANTERN) || held.is(Things.MINERS_LAMP);
    }
}
