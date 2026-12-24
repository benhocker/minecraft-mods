package net.benhocker.dontwakeit;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

import net.benhocker.dontwakeit.Hearing.Heard;
import net.benhocker.dontwakeit.Hearing.Says;
import net.benhocker.dontwakeit.Hearing.Want;
import net.benhocker.dontwakeit.HelpState.Member;
import net.benhocker.dontwakeit.entity.HelperEntity;
import net.benhocker.dontwakeit.entity.MinerEntity;
import net.fabricmc.fabric.api.message.v1.ServerMessageEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Prediction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;

/**
 * Helpers hear what's typed in the ordinary chat and answer there, after about as long as it takes to type. What a line means
 * is for {@link Hearing}; this is who it's to and what they do about it. The buttons end up here too. Only what a player really
 * sent counts: lines another mod puts in the chat in somebody's name never come this way.
 */
public final class Talk {
    /** How far away they can be and still have been listening. "Come here" and "help" carry further. */
    static final int HEARS = 32;
    private static final int SURE = 400, KIND = 1200;

    private static final List<String> SHRUG = List.of("huh?", "say that again?", "what do you mean", "lol what", "i have no idea what that means", "sorry, wasn't listening. what?");
    private static final List<String> SMALL = List.of("yeah", "hm", "true", "if you say so", "ha", "same", "i guess", "sure");
    private static final List<String> HELLOS = List.of("hey", "hi", "yo", "hey. all good?", "still here");
    private static final List<String> WELCOME = List.of("np", "anytime", ":)", "no problem", "you'd do the same");
    private static final List<String> FORGIVEN = List.of("it's ok", "don't worry about it", "fine. just be careful", "ok. thanks for saying it");
    private static final List<String> HURT = List.of("wow", "that's not very nice", "ok then", "i'm literally helping you");

    /** Somebody's been called a fake, and hasn't been told they mean it yet. Not saved. */
    private static int accused = -1, asked, smalled, toned;

    private Talk() {}

    static void register() {
        ServerMessageEvents.CHAT_MESSAGE.register((message, player, type) -> hear(player, message.signedContent()));
    }

    static void forget() {
        accused = -1;
        asked = smalled = toned = 0;
    }

    static void hear(ServerPlayer player, String line) {
        MinecraftServer server = player.level().getServer();
        HelpState state = HelpState.get(server);
        if (!HauntState.get(server).enabled || state.off || state.members.isEmpty() || !player.isAlive() || Nightmare.in(player)) return;
        Heard heard = Hearing.hear(line);
        int now = server.getTickCount();
        if (accused >= 0 && now < asked && (heard.says() == Says.YES || heard.says() == Says.NO || heard.says() == Says.ACCUSE)) {
            Member member = state.member(accused);
            accused = -1;
            if (member != null && listening(player, member, HEARS)) {
                if (heard.says() == Says.NO) reply(player, member, 0, "ok. don't do that");
                else Haunt.later(server, 20, () -> {
                    if (listening(player, member, HEARS)) Helpers.accuse(player, HelpState.get(server), member);
                });
                return;
            }
        }
        // Yes or no to something one of them offered to do.
        if (heard.says() == Says.YES || heard.says() == Says.NO) for (Member member : state.members) {
            if (member.offer == null || heard.who() >= 0 && heard.who() != member.who || !listening(player, member, HEARS) || member.body.angry()) continue;
            String line2 = Crafts.answered(player, member, heard.says() == Says.YES);
            if (line2 == null) continue;
            reply(player, member, 0, line2);
            return;
        }
        boolean far = heard.says() == Says.COME;
        List<Member> here = new ArrayList<>(state.members.stream().filter(m -> (heard.who() < 0 || heard.who() == m.who) && (listening(player, m, far ? 10000 : HEARS) || far && asleep(player, m))).toList());
        if (here.isEmpty()) return;
        here.sort(Comparator.comparingDouble(m -> m.body == null ? 1e6 : near(player, m.body)));
        boolean order = switch (heard.says()) {
            case FOLLOW, WAIT, COME, MINE, FIGHT, RETREAT, HOME, GIVE, EAT, STOP -> true;
            default -> false;
        };
        if (order) {
            for (int i = 0; i < here.size(); i++) reply(player, here.get(i), i, obey(player, here.get(i), heard, line));
            return;
        }
        // One of anything's enough, so it's for whoever isn't busy already.
        Member member = heard.says() != Says.CRAFT ? here.getFirst() : here.stream().filter(m -> m.craft == null).findFirst().orElse(here.getFirst());
        if (heard.says() == Says.NOTHING) {
            // Spoken to by name, they always say something. Otherwise now and then, and never twice running.
            if (heard.who() >= 0) reply(player, member, 0, pick(player, SHRUG));
            else if (now > smalled && player.getRandom().nextInt(5) == 0) {
                smalled = now + 900;
                reply(player, member, 0, pick(player, SMALL));
            }
            return;
        }
        reply(player, member, 0, obey(player, member, heard, line));
    }

    /** Near enough, and with their mind on you. */
    static boolean listening(ServerPlayer player, Member member, double range) {
        HelperEntity body = member.body;
        return body != null && !body.isRemoved() && body.level() == player.level() && body.distanceTo(player) < range && !body.leading() && !body.isHollow();
    }

    /** Told to stay somewhere, and out of the world because nobody's there. They'd still see it in the chat. */
    private static boolean asleep(ServerPlayer player, Member member) {
        return member.body == null && member.away <= 0 && member.waiting != null && !Mine.in(player);
    }

    /** Whoever you're looking at counts as closer than whoever you aren't. */
    private static double near(ServerPlayer player, HelperEntity body) {
        return body.distanceTo(player) - 12 * Math.max(0, Spots.ahead(player, body.getEyePosition()));
    }

    private static void reply(ServerPlayer player, Member member, int turn, String line) {
        if (line == null) return;
        Haunt.later(player.level().getServer(), 14 + Math.min(30, line.length() / 2) + turn * 22 + player.getRandom().nextInt(8), () -> {
            if (!player.hasDisconnected()) Helpers.say(player, member, line);
        });
    }

    static String pick(ServerPlayer player, List<String> lines) {
        return lines.get(player.getRandom().nextInt(lines.size()));
    }

    // ---------------------------------------------------------------- doing it

    /** Does what's asked, if it can be done, and gives back what they say to it; null for nothing. */
    static String obey(ServerPlayer player, Member member, Heard heard, String line) {
        HelperEntity body = member.body;
        ServerLevel level = player.level();
        MinecraftServer server = level.getServer();
        if (body != null && body.angry()) return heard.says() == Says.SORRY ? "too late for sorry. give me something or get lost" : null;
        switch (heard.says()) {
            case FOLLOW, COME -> {
                member.waiting = null;
                dropJob(member);
                if (body != null) body.calm();
                return heard.says() == Says.COME ? "on my way" : "coming";
            }
            case WAIT -> {
                dropJob(member);
                member.waiting = GlobalPos.of(level.dimension(), body.blockPosition());
                return "ok. i'll be here";
            }
            case MINE -> {
                Want want = heard.want() == null ? Want.ORE : heard.want();
                if (Mine.in(player)) return "not these walls. i'm not touching these walls";
                if (!Digs.allowed(level)) return "it won't let me break anything here";
                if (!Digs.equipped(member, want) && !Digs.makePick(member, want)) return member.bag.hasAnyMatching(s -> s.isCorrectToolForDrops(net.minecraft.world.level.block.Blocks.STONE.defaultBlockState()))
                        ? "my pick's not good enough for that. got a better one?" : "i don't have a pickaxe. got one?";
                member.waiting = null;
                member.job = new Digs.Job(want, heard.amount());
                body.calm();
                return want == Want.ORE ? "ok, digging" : "ok, i'll get some " + want.name().toLowerCase(Locale.ROOT);
            }
            case CRAFT -> {
                String said = Crafts.ask(player, member, heard.thing());
                // "make me laugh" isn't an order for anything, unless it's to somebody.
                return said != null ? said : heard.who() >= 0 ? "i don't know how to make that" : null;
            }
            case MAKES -> {
                return Crafts.could(player, member);
            }
            case STOP -> {
                boolean busy = member.job != null || member.craft != null || body.getTarget() != null;
                member.job = null;
                member.craft = member.offer = null;
                body.calm();
                return busy ? "ok, stopping" : "ok";
            }
            case FIGHT -> {
                return body.fight() ? "on it" : "fight what? there's nothing here";
            }
            case RETREAT -> {
                dropJob(member);
                member.waiting = null;
                body.fallBack(200);
                return "going going";
            }
            case HOME -> {
                if (Mine.in(player)) return "i would love to. you've got to ring the bell";
                if (!level.dimension().equals(Level.OVERWORLD)) return "it's a long walk from here";
                member.job = null;
                member.craft = null;
                ServerPlayer.RespawnConfig bed = player.getRespawnConfig();
                BlockPos home = bed != null && bed.respawnData().dimension().equals(Level.OVERWORLD) ? bed.respawnData().pos() : server.overworld().getRespawnData().pos();
                // Without a bed it's where the world starts, and the height that's written down for that can be inside a hill.
                server.overworld().getChunk(home);
                if (Spots.safe(server.overworld(), home, 3) == null) home = Spots.surface(server.overworld(), home.getX(), home.getZ());
                member.waiting = GlobalPos.of(Level.OVERWORLD, home);
                return "ok, heading back. see you there";
            }
            case GIVE -> {
                return give(player, member, heard, line);
            }
            case TAKE -> {
                return take(player, member);
            }
            case SHOW -> {
                if (body.distanceTo(player) > 8) return "come closer then";
                Helpers.open(player, member);
                return null;
            }
            case EAT -> {
                return body.eatNow() ? "good idea" : "got nothing to eat. i'll find something";
            }
            case HUNGRY -> {
                return member.food > 15 ? "nah, i'm good" : member.food > 7 ? "a bit. i'll sort something out" : "starving. it's fine, i'll find something";
            }
            case WHERE_HE_IS -> {
                return where(player, member);
            }
            case ASK -> {
                return Helpers.answer(player, member, heard.ask());
            }
            case ACCUSE -> {
                if (heard.who() < 0) return "who, me?";
                accused = member.who;
                asked = server.getTickCount() + SURE;
                return "what? do you actually think i'm not " + member.name() + "?";
            }
            case THANKS -> {
                return tone(player, member, 1, WELCOME);
            }
            case SORRY -> {
                return tone(player, member, member.trust < Trust.WORDS ? 6 : 2, FORGIVEN);
            }
            case INSULT -> {
                return tone(player, member, -2, HURT);
            }
            case HELLO -> {
                return member.trust < Trust.WORDS ? "hey." : pick(player, HELLOS);
            }
            default -> {
                return null;       // a yes or a no to nothing
            }
        }
    }

    /** Not getting it any more, nor making whatever it was for. */
    private static void dropJob(Member member) {
        if (member.job != null) member.craft = null;
        member.job = null;
    }

    /** Being nice counts, a little, and not for saying it over and over. */
    private static String tone(ServerPlayer player, Member member, int by, List<String> lines) {
        int now = player.level().getServer().getTickCount();
        if (now >= toned) {
            toned = now + KIND;
            member.trust = Trust.said(member.trust, by);
            member.warned = Trust.forgive(member.trust, member.warned);
        }
        return pick(player, lines);
    }

    private static boolean gear(ItemStack stack) {
        return stack.has(DataComponents.TOOL) || stack.has(DataComponents.WEAPON) || stack.has(DataComponents.EQUIPPABLE) || stack.is(Items.BOW) || stack.is(Items.ARROW);
    }

    static int gears(Member member) {
        int count = 0;
        for (ItemStack stack : member.bag.getItems()) if (!stack.isEmpty() && gear(stack) && !stack.is(Items.ARROW)) count++;
        return count;
    }

    /** What they've found, or what was named. Their own tools, food and torches only if you said so. */
    private static String give(ServerPlayer player, Member member, Heard heard, String line) {
        if (member.body.distanceTo(player) > 12) return "come here and get it";
        List<Integer> named = new ArrayList<>(), found = new ArrayList<>();
        List<String> words = List.of(line.toLowerCase(Locale.ROOT).split("[^a-z]+"));
        for (int i = 0; i < member.bag.getContainerSize(); i++) {
            ItemStack stack = member.bag.getItem(i);
            if (stack.isEmpty()) continue;
            String name = " " + stack.getHoverName().getString().toLowerCase(Locale.ROOT) + " ";
            if (words.stream().anyMatch(w -> w.length() > 3 && (name.contains(" " + w + " ") || w.endsWith("s") && name.contains(" " + w.substring(0, w.length() - 1) + " ")))) named.add(i);
            if (heard.gear() || !gear(stack) && !stack.has(DataComponents.FOOD) && !stack.is(Items.TORCH)) found.add(i);
        }
        List<Integer> what = named.isEmpty() ? found : named;
        if (what.isEmpty()) return "i've got nothing for you yet";
        int before = gears(member);
        for (int i : what) player.getInventory().placeItemBackInInventory(member.bag.removeItemNoUpdate(i), Prediction.SERVER_ONLY);
        member.bag.setChanged();
        if (gears(member) < before) {
            Helpers.wrong(player, member, 5, "takes");
            return "ok... that was mine though";
        }
        return "here";
    }

    /** What's in your hand, into their bag. Food goes down there and then. */
    static String take(ServerPlayer player, Member member) {
        ItemStack held = player.getItemInHand(InteractionHand.MAIN_HAND);
        if (held.isEmpty()) return "take what? your hand's empty";
        if (member.body.distanceTo(player) > 8) return "come closer then";
        boolean food = held.has(DataComponents.FOOD);
        int gears = gears(member);
        ItemStack given = held.copyAndClear(), rest = member.bag.addItem(given.copy());
        player.setItemInHand(InteractionHand.MAIN_HAND, rest);
        if (rest.getCount() == given.getCount()) return "my bag's full";
        return Helpers.gift(player, member, food, gears(member) > gears);
    }

    /** Where the miner is, as far as they can tell; and the one that isn't who they say sends you the wrong way. */
    private static String where(ServerPlayer player, Member member) {
        MinerEntity miner = Hunt.all(player.level()).stream().filter(m -> m.distanceTo(player) < 48).min(Comparator.comparingDouble(m -> m.distanceTo(player))).orElse(null);
        boolean lie = Helpers.lies(player, member);
        if (miner == null) return lie ? "right behind you. kidding. or not" : "can't see him. doesn't mean much";
        if (lie) return "gone i think. you're fine";
        double[] way = {miner.getX() - player.getX(), miner.getZ() - player.getZ()};
        return Answers.point(way) + " of you, " + (miner.distanceTo(player) < 14 ? "RIGHT THERE" : "about " + Math.round(miner.distanceTo(player) / 5) * 5 + " blocks");
    }
}
