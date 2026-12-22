package net.benhocker.merrydeep;

import java.util.List;
import java.util.function.Predicate;

import net.benhocker.merrydeep.entity.NanEntity;
import net.benhocker.merrydeep.entity.PuppetEntity;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.AttackBlockCallback;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

/** What the four errands share: who gives them, starting, finishing and dropping them, and paying up. */
public final class Missions {
    private Missions() {}

    public static void register() {
        ServerTickEvents.END_LEVEL_TICK.register(level -> {
            if (!level.dimension().equals(Merrydeep.LEVEL)) return;
            Finale.tick(level);
            if (level.players().isEmpty()) return;
            BigHairDay.tick(level);
            WrongOclock.tick(level);
            SunnyForever.tick(level);
            Crowd.tick(level);
            Wick.tick(level);
        });
        UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
            if (!level.dimension().equals(Merrydeep.LEVEL) || hand != InteractionHand.MAIN_HAND) return InteractionResult.PASS;
            BlockPos pos = hit.getBlockPos();
            BlockState state = level.getBlockState(pos);
            if (player instanceof ServerPlayer p ? Finale.touch(p, pos, state) : pos.getX() > Town.STREET_END && Finale.isSocket(state)) return InteractionResult.SUCCESS;
            boolean wig = Merrydeep.WIGS.contains(state.getBlock()), smudge = state.is(Merrydeep.SMUDGE), letter = state.is(Merrydeep.LOST_LETTER), gap = state.is(Merrydeep.MAIL_GAP);
            if (!wig && !smudge && !letter && !gap && !state.is(Merrydeep.STAGE_DOOR) && !state.is(Merrydeep.FUSE_SOCKET)) return InteractionResult.PASS;
            if (player instanceof ServerPlayer p) {
                if (wig) BigHairDay.pickUp(p, Merrydeep.WIGS.indexOf(state.getBlock()));
                else if (smudge) SunnyForever.polish(p, pos);
                else if (letter) Wick.pickUp(p, pos);
                else if (gap) Wick.post(p);
                else Finale.knock(p);
            }
            return InteractionResult.SUCCESS;
        });
        AttackBlockCallback.EVENT.register((player, level, hand, pos, direction) -> level.dimension().equals(Merrydeep.LEVEL) && player instanceof ServerPlayer p
                && Clam.drumAt(pos) >= 0 && Finale.touch(p, pos, level.getBlockState(pos)) ? InteractionResult.SUCCESS : InteractionResult.PASS);
        // The game ignores clicks on anyone while what you're holding is on a cooldown, and Mr. Thimble's clock has a long one.
        UseEntityCallback.EVENT.register((player, level, hand, entity, hit) ->
                player instanceof ServerPlayer && !player.isSpectator() && (entity instanceof PuppetEntity || entity instanceof NanEntity)
                        && player.getCooldowns().isOnCooldown(player.getItemInHand(hand)) ? entity.interact(player, hand, entity.position()) : InteractionResult.PASS);
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
            WrongOclock.forget();
            SunnyForever.forget();
            Finale.forget();
            Wick.forget();
        });
    }

    static EntityType<?> giver(Mission m) {
        return switch (m) {
            case JUST_DESSERTS -> Merrydeep.NAN;
            case BIG_HAIR_DAY -> Merrydeep.COCO;
            case WRONG_OCLOCK -> Merrydeep.THIMBLE;
            case SUNNY_FOREVER -> Merrydeep.GALE;
        };
    }

    // ---------------------------------------------------------------- talking

    /** Right-clicking anyone but Nan. */
    public static void click(ServerPlayer player, PuppetEntity puppet) {
        if (puppet.getType() == Merrydeep.WICK) Wick.talk(player);
        else if (puppet.getType() == Merrydeep.CUSTOMER) BigHairDay.fit(player, puppet);
        else if (puppet.getType() == Merrydeep.RUNAWAY_CLOCK) WrongOclock.stop(player, puppet);
        else for (Mission m : Mission.values()) if (puppet.getType() == giver(m)) talk(player, puppet, m);
    }

    private static void talk(ServerPlayer player, PuppetEntity giver, Mission m) {
        ServerLevel level = player.level();
        Progress p = progress(level);
        String[] intro, busy, after;
        String other;
        if (Finale.calm(level)) {
            say(player, m, Finale.voice(level, m));
            return;
        }
        switch (m) {
            case BIG_HAIR_DAY -> {
                level.playSound(null, giver.blockPosition(), SoundEvents.PARROT_AMBIENT, SoundSource.NEUTRAL, 0.7f, 1.5f);
                intro = BigHairDay.INTRO;
                busy = BigHairDay.busy(p.step(m));
                after = BigHairDay.AFTER;
                other = "You're run off your feet, sweetie, I can tell. Finish with %s first. And then tell me everything.";
            }
            case WRONG_OCLOCK -> {
                level.playSound(null, giver.blockPosition(), SoundEvents.SILVERFISH_AMBIENT, SoundSource.NEUTRAL, 1f, 1.6f);
                intro = WrongOclock.INTRO;
                busy = WrongOclock.BUSY;
                after = WrongOclock.AFTER;
                other = "NO. You're on %s's time. I can SMELL it. Come back when you're on MINE.";
            }
            default -> {
                level.playSound(null, giver.blockPosition(), SoundEvents.COD_FLOP, SoundSource.NEUTRAL, 1f, 0.6f);
                intro = SunnyForever.INTRO;
                busy = SunnyForever.busy(p.step(m));
                after = SunnyForever.AFTER;
                other = "Outlook: you, helping %s. Clearing later. Come back when it's cleared.";
            }
        }
        if (p.isDone(m)) {
            joke(player, m, after[giver.getRandom().nextInt(after.length)]);
        } else if (blocked(p, m)) {
            say(player, m, other.formatted(p.active().get().giver));
        } else if (p.step(m) >= m.size) {
            finish(player, m, true);
        } else if (!p.isActive(m)) {
            if (p.step(m) == 0) {
                for (String line : intro) say(player, m, line);
                TitleCard.show(player, m.title, m.subtitle);
                Scares.joke(player);
            } else {
                joke(player, m, busy[0]);
            }
            start(level, m);
        } else {
            joke(player, m, busy[giver.getRandom().nextInt(busy.length)]);
        }
    }

    /** Whether a different errand has to be finished first. */
    static boolean blocked(Progress p, Mission m) {
        return p.active().isPresent() && !p.isActive(m);
    }

    private static void joke(ServerPlayer player, Mission m, String line) {
        Scares.joke(player);
        say(player, m, line);
    }

    static void say(ServerPlayer player, Mission m, String line) {
        Scares.heard(player, m, line);
        ChatFormatting color = switch (m) {
            case JUST_DESSERTS -> ChatFormatting.LIGHT_PURPLE;
            case BIG_HAIR_DAY -> ChatFormatting.GOLD;
            case WRONG_OCLOCK -> ChatFormatting.GREEN;
            case SUNNY_FOREVER -> ChatFormatting.YELLOW;
        };
        player.sendSystemMessage(Component.literal(m.giver + ": ").withStyle(color).append(Component.literal(line).withStyle(ChatFormatting.WHITE)));
    }

    /** Something noticed, rather than said. */
    static void narrate(ServerLevel level, String line) {
        for (ServerPlayer player : level.players()) {
            player.sendSystemMessage(Component.literal(line).withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
        }
    }

    // ---------------------------------------------------------------- progress

    static Progress progress(ServerLevel level) {
        return ShowState.get(level.getServer()).progress();
    }

    static void save(ServerLevel level, Progress progress) {
        ShowState.get(level.getServer()).with(progress).save(level.getServer());
    }

    static void step(ServerLevel level, Mission m, int step) {
        save(level, progress(level).withStep(m, step));
    }

    /** Makes it the errand being done, picking it up where it was left. */
    public static void start(ServerLevel level, Mission m) {
        Progress p = progress(level);
        p.active().ifPresent(before -> putAway(level, before));
        if (p.isDone(m)) p = p.reset(m);
        save(level, p.start(m));
        Decay.update(level);
        if (m == Mission.SUNNY_FOREVER) SunnyForever.begin(level);
    }

    /** Pays up, and something in town breaks. */
    public static void finish(ServerPlayer player, Mission m, boolean speech) {
        ServerLevel level = player.level();
        if (progress(level).isDone(m)) return;
        if (speech) {
            for (String line : switch (m) {
                case JUST_DESSERTS -> JustDesserts.FINISHED;
                case BIG_HAIR_DAY -> BigHairDay.FINISHED;
                case WRONG_OCLOCK -> WrongOclock.FINISHED;
                case SUNNY_FOREVER -> SunnyForever.FINISHED;
            }) say(player, m, line);
        }
        putAway(level, m);
        Show.give(player, new ItemStack(Merrydeep.BROADCAST_FUSE));
        Show.give(player, switch (m) {
            case JUST_DESSERTS -> new ItemStack(Merrydeep.NANS_PUDDING, 6);
            case BIG_HAIR_DAY -> new ItemStack(Merrydeep.SET_SCISSORS);
            case WRONG_OCLOCK -> new ItemStack(Merrydeep.STOPPED_CLOCK);
            case SUNNY_FOREVER -> new ItemStack(Merrydeep.SUN_LAMP);
        });
        save(level, progress(level).finish(m));
        Decay.update(level);
    }

    /** As if it had never been started. */
    public static void reset(ServerLevel level, Mission m) {
        putAway(level, m);
        if (m == Mission.JUST_DESSERTS) Town.clearPuddings(level);
        if (m == Mission.SUNNY_FOREVER) SunnyForever.clearSmudges(level);
        save(level, progress(level).reset(m));
        Decay.update(level);
    }

    public static void setFuses(ServerLevel level, int count) {
        for (Mission m : Mission.values()) putAway(level, m);
        Progress before = progress(level), after = before.withFuses(count);
        for (Mission m : Mission.values()) if (before.isDone(m) && !after.isDone(m)) reset(level, m);
        save(level, after);
        Decay.update(level);
    }

    /** Clears away whatever an errand has going on in the world. Its progress is kept. */
    private static void putAway(ServerLevel level, Mission m) {
        switch (m) {
            case JUST_DESSERTS -> level.players().forEach(JustDesserts::takePudding);
            case BIG_HAIR_DAY -> BigHairDay.putAway(level);
            case WRONG_OCLOCK -> WrongOclock.putAway(level);
            case SUNNY_FOREVER -> SunnyForever.putAway(level);
        }
    }

    /** A player is leaving Merrydeep, and leaves the errands' things behind. */
    static void forget(ServerPlayer player) {
        JustDesserts.takePudding(player);
        BigHairDay.takeWigs(player);
        SunnyForever.leave(player);
        Finale.leave(player);
    }

    /** An errand is already doing something frightening, or is about to. */
    static boolean scaring(ServerPlayer player) {
        return Finale.busy(player) || WrongOclock.stopped() || SunnyForever.dark(player.level()) || Town.onRigging(player)
                || Mission.BIG_HAIR_DAY.equals(progress(player.level()).active().orElse(null)) && progress(player.level()).step(Mission.BIG_HAIR_DAY) == 5;
    }

    // ---------------------------------------------------------------- shared by the errands

    static List<PuppetEntity> puppets(ServerLevel level, EntityType<PuppetEntity> type) {
        return level.getEntities(type, e -> e.isAlive()).stream().map(e -> (PuppetEntity) e).toList();
    }

    static PuppetEntity spawn(ServerLevel level, EntityType<PuppetEntity> type, double x, double y, double z, float yaw) {
        PuppetEntity puppet = type.create(level, EntitySpawnReason.EVENT);
        puppet.snapTo(x, y, z, yaw, 0f);
        puppet.pose(x, y, z, yaw);
        puppet.setNoAi(true);
        puppet.setNoGravity(true);
        puppet.setPermanentlyInvulnerable(true);
        puppet.setSilent(true);
        puppet.noPhysics = true;
        level.addFreshEntity(puppet);
        return puppet;
    }

    /** Which way to face to look from one place at another. */
    static float yaw(double dx, double dz) {
        return (float) Math.toDegrees(Math.atan2(dz, dx)) - 90f;
    }

    /** Whether anyone in town could be looking at it. */
    static boolean watched(ServerLevel level, Mob mob) {
        for (ServerPlayer p : level.players()) {
            if (!p.isSpectator() && mob.distanceToSqr(p) < 48 * 48 && Creep.inView(mob.getX() - p.getX(), mob.getZ() - p.getZ(), p.getYRot())
                    && mob.hasLineOfSight(p)) return true;
        }
        return false;
    }

    static ServerPlayer nearest(ServerLevel level, Entity to) {
        return level.players().stream().filter(p -> !p.isSpectator()).min((a, b) -> Double.compare(a.distanceToSqr(to), b.distanceToSqr(to))).orElse(null);
    }

    /** A column of lights over where to go next, and a line about it above the hotbar. */
    static void guide(ServerPlayer player, double x, double y, double z, String text) {
        for (int i = 0; i < 8; i++) {
            player.level().sendParticles(player, ParticleTypes.END_ROD, true, true, x, y + i * 0.7, z, 1, 0.05, 0.1, 0.05, 0);
        }
        hint(player, text);
    }

    static void hint(ServerPlayer player, String text) {
        player.sendOverlayMessage(Component.literal(text).withStyle(ChatFormatting.YELLOW));
    }

    /** Blocks away, the way the hints say it. */
    static long blocks(ServerPlayer player, double x, double z) {
        return Math.round(Math.hypot(player.getX() - x, player.getZ() - z));
    }

    /** Whether they have it anywhere, including on the mouse pointer. */
    static boolean has(ServerPlayer player, Item item) {
        Predicate<ItemStack> is = stack -> stack.is(item);
        return player.getInventory().contains(is) || is.test(player.containerMenu.getCarried());
    }
}
