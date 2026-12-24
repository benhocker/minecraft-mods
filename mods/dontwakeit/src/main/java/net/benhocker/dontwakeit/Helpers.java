package net.benhocker.dontwakeit;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

import net.benhocker.dontwakeit.Answers.Ask;
import net.benhocker.dontwakeit.Hearing.Says;
import net.benhocker.dontwakeit.HelpState.Member;
import net.benhocker.dontwakeit.entity.HelperEntity;
import net.benhocker.dontwakeit.entity.MinerEntity;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.dialog.ActionButton;
import net.minecraft.server.dialog.CommonButtonData;
import net.minecraft.server.dialog.CommonDialogData;
import net.minecraft.server.dialog.DialogAction;
import net.minecraft.server.dialog.MultiActionDialog;
import net.minecraft.server.dialog.action.StaticAction;
import net.minecraft.server.dialog.body.DialogBody;
import net.minecraft.server.dialog.body.PlainMessage;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Prediction;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * Up to three other players who aren't: they follow, fight, carry things and answer questions, all in lines written here. At
 * most one of them at a time is something else. It's as helpful as the rest, only its answers are sometimes a little wrong,
 * and if nobody notices, in the end it takes you to him.
 */
public final class Helpers {
    static final List<String> NAMES = List.of("biscuit_dan", "Wrenlet", "oldmanfog");
    /** Ticks: how long after dying they're back, how long somebody has to have been gone for it to be somebody else, and how long the real one takes. */
    static final int RESPAWN = 6000, REPLACED = 6000, POWER_CUT = 12000;
    private static final float FAKE = 0.35f, LIES = 0.45f;
    /** How near he has to be before they see him, and ticks before they say so again. */
    private static final int SEES = 28, SAID = 600;

    private static final List<String> HELLO = List.of("hey. is this your world? it's really quiet", "hi!! can i hang around with you", "evening. didn't think anybody else was on");
    private static final List<String> BACK = List.of("back. what did i miss", "hey again", "ok i'm here");
    private static final List<String> POWER = List.of("hi sorry, power's been out since the day before yesterday. what did i miss?", "finally back on. wait, why are you looking at me like that");
    private static final List<String> RUN = List.of("RUN", "BEHIND YOU. RUN", "he's here he's here GO", "don't look just run");
    private static final List<String> FINE = List.of("i don't see anything", "it's fine. stay there", "what? there's nobody there", "you can stop, he's gone");
    private static final List<String> COME = List.of("found something. come look", "this way, i think i found a chest", "hey come here a sec, you need to see this");
    private static final List<String> DAY = List.of("did you hear that or was that my end", "nice place you've got", "i keep finding coal on my hands", "who's marrow?", "we should get more torches");
    private static final List<String> NIGHT = List.of("can we go inside", "there was somebody standing by the trees. gone now", "i'm not sleeping first", "is that you knocking?");
    private static final List<String> MINE = List.of("was that tunnel there before", "stay close ok", "it's breathing. the floor is breathing", "count the lamps. they go out behind us", "i hate the bells");

    private static int chat = 3000, said;
    /** A fake that's picking a fight, or -1. Not saved. */
    private static int quarrel = -1;

    /** How a fight with one of them ends. */
    public enum End { GIFT, AWAY, BEATEN }

    private Helpers() {}

    static void register() {
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
            HelpState state = HelpState.get(server);
            if (!state.members.isEmpty()) state.save(server);
        });
        ServerLivingEntityEvents.AFTER_DEATH.register((dead, source) -> {
            if (!(source.getEntity() instanceof ServerPlayer player) || !(dead instanceof Mob mob) || !(mob.getTarget() instanceof HelperEntity saved) || saved.member() == null) return;
            if (saved.getHealth() < 14 && player.getRandom().nextBoolean()) say(player, saved.member(), "thanks. thought it had me");
            kind(saved.member(), 5);
        });
    }

    static void forget() {
        chat = 3000;
        said = 0;
        quarrel = -1;
        Talk.forget();
        Crafts.forget();
    }

    static void tick(ServerPlayer player, HauntState haunt) {
        MinecraftServer server = player.level().getServer();
        HelpState state = HelpState.get(server);
        if (!haunt.enabled || state.off) {
            if (!state.members.isEmpty() && player.isAlive()) dismiss(player, state);
            return;
        }
        if (!player.isAlive() || player.isSpectator()) return;
        state.next = Math.min(state.next, state.members.isEmpty() ? Pace.get().firstHelper : Pace.get().helper);
        state.lead = Math.min(state.lead, Pace.get().lead);
        if (haunt.awake && state.members.size() < NAMES.size() && Haunt.inOverworld(player) && Haunt.ready(player) && --state.next <= 0) join(player, state);
        if (state.members.isEmpty()) return;
        // You have your nightmares by yourself.
        if (!Nightmare.in(player)) {
            for (Member member : state.members) tick(player, state, member);
            if (server.getTickCount() % 10 == 0) warn(player, state);
            if (--chat <= 0) chatter(player, state);
            leads(player, haunt, state);
        }
        state.save(server);
    }

    // ---------------------------------------------------------------- coming and going

    /** Somebody new. Never a fake the first time: you have to know what right looks like. */
    static Member join(ServerPlayer player, HelpState state) {
        Haunt.happened("helper");
        state.next = Haunt.between(player, 48000, 72000);
        for (int who = 0; who < NAMES.size(); who++) {
            if (state.member(who) != null) continue;
            Member member = new Member(who, day(player));
            member.gone = state.members.isEmpty() ? 0 : REPLACED;
            member.tools = true;
            for (ItemStack stack : new ItemStack[] {new ItemStack(Items.STONE_SWORD), new ItemStack(Items.STONE_PICKAXE), new ItemStack(Items.STONE_AXE), new ItemStack(Items.BREAD, 4), new ItemStack(Items.TORCH, 6 + player.getRandom().nextInt(8))}) member.bag.addItem(stack);
            state.members.add(member);
            return member;
        }
        return null;
    }

    private static void tick(ServerPlayer player, HelpState state, Member member) {
        HelperEntity body = member.body;
        if (body == null || body.idle()) Crafts.tidy(player.level().getServer(), member, false);
        if (!member.tools) {
            member.tools = true;
            for (Item tool : new Item[] {Items.STONE_PICKAXE, Items.STONE_AXE}) member.bag.addItem(new ItemStack(tool));
        }
        if (body != null && Mine.in(body) && !Mine.in(player) && !Nightmare.in(player) && member.far > 20) {
            member.far = 0;
            member.waiting = null;
            wrong(player, member, 12, "left");
        }
        if (body != null && body.level() == player.level()) member.far = body.distanceTo(player);
        if (body != null && (body.isRemoved() || body.level() != player.level() && member.waiting == null)) {
            body.discard();
            member.body = body = null;
        }
        if (body != null) {
            member.gone = 0;
            member.health = body.getHealth();
            // It mends by itself, as long as nothing new happens.
            if (member.trust < Trust.START && player.level().getServer().getTickCount() % 2400 == 0) kind(member, 1);
            return;
        }
        member.gone++;
        if (member.away > 0 && --member.away > 0) return;
        if (player.level().getServer().getTickCount() % 20 == 0) appear(player, state, member);
    }

    /** Puts them in the world: where they were told to stay, or behind you somewhere. */
    private static void appear(ServerPlayer player, HelpState state, Member member) {
        ServerLevel level = player.level();
        BlockPos at;
        if (member.waiting != null) {
            BlockPos stay = member.waiting.pos();
            if (!member.waiting.dimension().equals(level.dimension()) || !stay.closerThan(player.blockPosition(), 64) || !level.isPositionEntityTicking(stay)) return;
            at = Spots.safe(level, stay, 6);
            if (at == null) at = Spots.surface(level, stay.getX(), stay.getZ());      // filled in since
        } else {
            at = behind(player, 10, 22);
        }
        HelperEntity body = at == null ? null : Things.HELPER.create(level, EntitySpawnReason.EVENT);
        if (body == null) return;
        if (state.fake < 0 && member.gone >= REPLACED && !member.replaced && player.getRandom().nextFloat() < FAKE) pretend(player, state, member);
        body.is(member, player);
        body.setHealth(member.health);
        body.snapTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, player.getYRot(), 0);
        level.addFreshEntity(body);
        member.body = body;
        if (member.left) {
            system(player, "multiplayer.player.joined", member);
            String line = member.replaced ? pick(player, POWER) : member.met == day(player) && member.trust == Trust.START ? HELLO.get(member.who) : pick(player, BACK);
            Haunt.later(level.getServer(), 60, () -> say(player, member, line));
        }
        member.left = member.replaced = false;
        member.gone = 0;
    }

    static BlockPos behind(ServerPlayer player, double min, double max) {
        BlockPos at = Spots.stand(player.level(), player, min, max, 110, true);
        if (at == null) at = Spots.stand(player.level(), player, 3, max, 180, true);
        return at;
    }

    /** From now on that isn't them. */
    static void pretend(ServerPlayer player, HelpState state, Member member) {
        state.fake = member.who;
        state.lead = Haunt.between(player, 18000, 30000);
    }

    /** Off the game, for a while. What they were carrying stays with them. */
    private static void leave(ServerPlayer player, Member member, int ticks) {
        member.away = ticks;
        member.left = true;
        member.health = 20;
        member.body = null;
        member.job = null;
        member.craft = null;
        system(player, "multiplayer.player.left", member);
    }

    /** All of them, for good, and everything they were carrying back to you. */
    private static void dismiss(ServerPlayer player, HelpState state) {
        player.closeContainer();
        for (Member member : state.members) {
            if (member.body != null) member.body.discard();
            if (!member.left) system(player, "multiplayer.player.left", member);
            Crafts.tidy(player.level().getServer(), member, true);
            for (ItemStack stack : member.bag.removeAllItems()) if (!stack.isEmpty()) player.getInventory().placeItemBackInInventory(stack, Prediction.SERVER_ONLY);
        }
        state.members.clear();
        state.fake = -1;
        state.next = HelpState.FIRST;
        state.save(player.level().getServer());
    }

    /** They were killed. They keep their things and they'll be back. */
    public static void died(HelperEntity body, Member member) {
        MinecraftServer server = ((ServerLevel) body.level()).getServer();
        HelpState state = HelpState.get(server);
        server.getPlayerList().broadcastSystemMessage(body.getCombatTracker().getDeathMessage(), false);
        if (state.fake == member.who) {
            expose(state, member);
            member.left = true;
        }
        member.body = null;
        member.health = 20;
        member.away = RESPAWN;
        member.gone = 0;
        member.waiting = null;
        member.job = null;
        member.craft = null;
        state.save(server);
    }

    /** He has the player, and the ones who were with them have lost sight of them. They come down after a minute. */
    static void lost(ServerPlayer player) {
        for (Member member : HelpState.get(player.level().getServer()).members) {
            if (member.waiting != null || member.body == null) continue;
            member.body.discard();
            member.body = null;
            member.away = Haunt.between(player, 1000, 1800);
            say(player, member, "where did you go??");
        }
    }

    // ---------------------------------------------------------------- the one that isn't

    public static boolean isFake(ServerLevel level, Member member) {
        return HelpState.get(level.getServer()).fake == member.who;
    }

    private static void expose(HelpState state, Member member) {
        state.fake = -1;
        member.replaced = true;
    }

    /** When it's been here long enough, and it's dark, it has something to show you. */
    private static void leads(ServerPlayer player, HauntState haunt, HelpState state) {
        Member member = state.member(state.fake);
        if (member == null || member.body == null || member.waiting != null || state.lead > 0 && --state.lead > 0) return;
        ServerLevel level = player.level();
        MinecraftServer server = level.getServer();
        if (server.getTickCount() % 40 != 0 || member.body.leading() || !Haunt.active(server) || !Haunt.ready(player) || player.isCreative() || !Hunt.all(level).isEmpty() || Others.taken(player) || quarrel >= 0) return;
        long time = Haunt.clock(server) % Haunt.DAY;
        if (!Mine.in(player) && !(Haunt.inOverworld(player) && level.getGameTime() >= haunt.nextCatch && (Spots.deep(level, player) || time > 13000 && time < 22000))) return;
        // Now and then it would rather you did something you'll be sorry for.
        if (Config.get().turning() && !Mine.in(player) && mayFight(player) && player.getRandom().nextInt(4) == 0) pick(player, member);
        else lead(player, member);
    }

    /** It picks a fight. You get the same two warnings as from anybody, and time to read them. */
    static void pick(ServerPlayer player, Member member) {
        MinecraftServer server = player.level().getServer();
        quarrel = member.who;
        HelpState.get(server).lead = 6000;
        say(player, member, "why do you keep looking at me like that");
        Haunt.later(server, 140, () -> {
            if (!picking(player, member)) return;
            say(player, member, "i know what you did to the others. stay back. i mean it");
            member.body.draw();
        });
        Haunt.later(server, 280, () -> {
            boolean still = picking(player, member);
            quarrel = -1;
            if (still && mayFight(player)) start(player, member, "you should have stayed asleep");
        });
    }

    private static boolean picking(ServerPlayer player, Member member) {
        return quarrel == member.who && Talk.listening(player, member, 32) && isFake(player.level(), member);
    }

    // ---------------------------------------------------------------- how they feel about you

    /** Not while anything else is after you, and not where there's nowhere to go. */
    public static boolean mayFight(ServerPlayer player) {
        return Config.get().turning() && player.isAlive() && !player.isCreative() && !Mine.in(player) && !Nightmare.in(player) && Hunt.all(player.level()).stream().noneMatch(m -> m.mode() == MinerEntity.Mode.HUNT);
    }

    static boolean fighting(ServerPlayer player) {
        return HelpState.get(player.level().getServer()).members.stream().anyMatch(m -> m.body != null && m.body.angry());
    }

    static void kind(Member member, int much) {
        member.trust = Trust.add(member.trust, much);
        member.warned = Trust.forgive(member.trust, member.warned);
    }

    public static void hit(ServerPlayer player, Member member, boolean meant) {
        int now = player.level().getServer().getTickCount();
        boolean again = now - member.hitAt < 1200;
        if (!meant || !again) {
            // Once is an accident.
            if (meant) member.hitAt = now;
            if (now > sorry) say(player, member, meant ? "ow. it's me" : "watch it!");
            sorry = now + 60;
            return;
        }
        member.hitAt = now;
        wrong(player, member, 8, "hit");
    }

    private static int sorry;

    private static final Map<String, List<String>> WORDS1 = Map.of(
            "hit", List.of("stop hitting me. seriously", "ok that one was on purpose. don't"),
            "takes", List.of("you keep taking my stuff. i need that", "is there anything of mine you don't want?"),
            "left", List.of("you left me down there. in the dark. with him"),
            "accused", List.of("i came here to help you and that's what you think of me"),
            "chalk", List.of("i saw what you drew on that door. there are people in there"));

    /** Something's been done to them. What they do about it depends on what else has. */
    static void wrong(ServerPlayer player, Member member, int much, String what) {
        MinecraftServer server = player.level().getServer();
        int now = server.getTickCount();
        member.trust = Trust.add(member.trust, -much);
        switch (Trust.next(member.trust, member.warned, member.warned == 0 ? 1000 : now - member.warnedAt)) {
            case NOTHING -> {
                if (what.equals("left") || what.equals("chalk")) say(player, member, Talk.pick(player, WORDS1.get(what)));
                else if (what.equals("hit") && now > sorry) say(player, member, "OW");
                sorry = now + 40;
            }
            case WORDS -> {
                member.warned = 1;
                member.warnedAt = now;
                say(player, member, Talk.pick(player, WORDS1.get(what)));
            }
            case STEEL -> {
                member.warned = 2;
                member.warnedAt = now;
                if (member.body != null) member.body.draw();
                say(player, member, "back off. last time i'm saying it");
            }
            case FIGHT -> {
                if (member.body == null || !mayFight(player) || fighting(player)) {
                    if (member.body == null || Config.get().turning()) return;
                    HelperEntity body = member.body;
                    member.trust = Trust.WORDS;
                    member.warned = 0;
                    say(player, member, "i'm done. find somebody else for a while");
                    leave(player, member, (int) Haunt.DAY / 2);
                    body.discard();
                } else start(player, member, "that's it");
            }
        }
        HelpState.get(server).save(server);
    }

    /** One of them goes for you. The rest think what they think. */
    private static void start(ServerPlayer player, Member member, String line) {
        say(player, member, line);
        Haunt.happened("quarrel");
        player.closeContainer();
        member.waiting = null;
        member.body.anger();
        for (Member other : HelpState.get(player.level().getServer()).members) {
            if (other == member || !Talk.listening(player, other, 32)) continue;
            if (other.trust >= Trust.START - 5) {
                say(player, other, member.name() + " what are you doing?? leave them alone");
                other.waiting = null;
                other.body.sideWith(member.body);
            } else if (other.trust < Trust.STEEL) say(player, other, "you had that coming");
            else say(player, other, "guys. guys stop");
        }
    }

    /** It's over, one way or another. */
    public static void settled(ServerPlayer player, HelperEntity body, End how) {
        Member member = body.member();
        MinecraftServer server = player.level().getServer();
        HelpState state = HelpState.get(server);
        body.settle();
        for (Member other : state.members) if (other.body != null && other.body.getTarget() == body) other.body.setTarget(null);
        if (state.fake == member.who) {
            turn(player, member, false);
            return;
        }
        member.trust = how == End.GIFT ? Trust.WORDS + 8 : Trust.WORDS - 4;
        member.warned = how == End.GIFT ? 0 : 1;
        member.warnedAt = server.getTickCount();
        say(player, member, switch (how) {
            case GIFT -> "...fine. ok. we're good. don't do it again";
            case AWAY -> "yeah. keep walking";
            case BEATEN -> "ok OK. you win. i'm going";
        });
        if (how == End.BEATEN) {
            leave(player, member, (int) Haunt.DAY);
            body.discard();
        }
        state.save(server);
    }

    /** You drew on somebody's door, and you weren't by yourself. */
    static void saw(ServerPlayer player) {
        for (Member member : HelpState.get(player.level().getServer()).members) if (Talk.listening(player, member, 24)) wrong(player, member, 10, "chalk");
    }

    /** Something you gave them, already in their bag. What they say to it. */
    static String gift(ServerPlayer player, Member member, boolean food, boolean gear) {
        if (food) {
            boolean hungry = member.food < 18;
            kind(member, hungry ? 5 : 1);
            if (hungry && member.body != null && member.body.eatNow()) return "oh nice, thanks";
            return "thanks, i'll save it";
        }
        if (gear) kind(member, 4);
        return gear ? "for me? thanks" : "ok, i'll hold on to it";
    }

    /** Their bag, on your screen. Taking their tools and armor out of it is noticed when you shut it. */
    static void open(ServerPlayer player, Member member) {
        int gears = Talk.gears(member);
        player.openMenu(new SimpleMenuProvider((id, inventory, p) -> new ChestMenu(MenuType.GENERIC_9x3, id, inventory, member.bag, 3) {
            @Override
            public void removed(Player closer) {
                super.removed(closer);
                int more = Talk.gears(member) - gears;
                if (more > 0) kind(member, 4);
                if (more < 0) wrong(player, member, Math.min(3, -more) * 5, "takes");
            }
        }, Component.literal(member.name() + "'s bag")));
    }

    /** Whether it's the one that isn't, and this is one of the times it says something wrong. */
    static boolean lies(ServerPlayer player, Member member) {
        return isFake(player.level(), member) && player.getRandom().nextFloat() < LIES;
    }

    static String answer(ServerPlayer player, Member member, Ask ask) {
        Answers.Facts facts = facts(player, member);
        if (lies(player, member)) facts = Answers.twist(ask, facts, new java.util.Random(player.getRandom().nextLong()));
        return Answers.say(ask, facts);
    }

    static boolean lead(ServerPlayer player, Member member) {
        for (int i = 0; i < 10; i++) {
            BlockPos to = Spots.stand(player.level(), player, 14, 26, 180, false);
            if (to == null || !member.body.lead(to)) continue;
            say(player, member, pick(player, COME));
            return true;
        }
        return false;
    }

    public static void gaveUp(ServerPlayer player, Member member) {
        HelpState.get(player.level().getServer()).lead = 6000;
        say(player, member, "nvm. thought i saw something");
    }

    /** It stops pretending. Everything that matters is settled now, and the rest is for show. */
    public static void turn(ServerPlayer player, Member member, boolean hunts) {
        HelperEntity body = member.body;
        MinecraftServer server = player.level().getServer();
        HelpState state = HelpState.get(server);
        player.closeContainer();
        expose(state, member);
        body.hollow();
        leaveQuietly(member);
        state.save(server);
        Haunt.hear(player, Things.BREATH, body.position(), 1.4f, 0.7f);
        Haunt.later(server, HelperEntity.STARES, () -> {
            system(player, "multiplayer.player.left", member);
            if (!hunts || body.level() != player.level() || !Haunt.active(server) || !player.isAlive()) return;
            Cue.send(player, Cue.Kind.STING, Things.STINGS.indexOf(Things.STING_BEHIND));
            // Never closer than you can get away from.
            if (body.distanceTo(player) >= 6 || Hunt.spawn(player, MinerEntity.Mode.HUNT, 8, 18, 180, false) == null) Hunt.spawnAt(player, MinerEntity.Mode.HUNT, body.position());
        });
    }

    private static void leaveQuietly(Member member) {
        member.away = POWER_CUT;
        member.left = true;
        member.health = 20;
        member.waiting = null;
        member.body = null;
    }

    static void accuse(ServerPlayer player, HelpState state, Member member) {
        if (state.fake == member.who) {
            turn(player, member, false);
            HauntState haunt = HauntState.get(player.level().getServer());
            haunt.wake = Math.max(0, haunt.wake - 60);
            haunt.save(player.level().getServer());
            Haunt.tell(player, "It stops smiling. Then it stops doing anything a person does. Something under the ground settles a little.");
            return;
        }
        say(player, member, "wow. ok. i'm going to bed");
        member.trust = Trust.add(member.trust, -15);
        HelperEntity body = member.body;
        leave(player, member, (int) Haunt.DAY);
        body.discard();
    }

    // ---------------------------------------------------------------- what they say

    public static void say(ServerPlayer player, Member member, String line) {
        player.sendSystemMessage(Component.literal("<" + member.name() + "> " + line));
    }

    private static void system(ServerPlayer player, String key, Member member) {
        player.sendSystemMessage(Component.translatable(key, member.name()).withStyle(ChatFormatting.YELLOW));
    }

    private static String pick(ServerPlayer player, List<String> lines) {
        return lines.get(player.getRandom().nextInt(lines.size()));
    }

    /** Anybody who's with the player, or null. */
    private static Member company(ServerPlayer player, HelpState state) {
        List<Member> here = state.members.stream().filter(m -> m.body != null && m.body.level() == player.level() && m.body.distanceTo(player) < 24 && !m.body.leading()).toList();
        return here.isEmpty() ? null : here.get(player.getRandom().nextInt(here.size()));
    }

    private static void chatter(ServerPlayer player, HelpState state) {
        chat = Haunt.between(player, 6000, 12000);
        Member member = company(player, state);
        long time = Haunt.clock(player.level().getServer()) % Haunt.DAY;
        if (member != null) say(player, member, pick(player, Mine.in(player) ? MINE : time > 13000 && time < 23000 ? NIGHT : DAY));
    }

    /** They see him before you do, or say they don't. */
    private static void warn(ServerPlayer player, HelpState state) {
        int now = player.level().getServer().getTickCount();
        if (now < said) return;
        if (Hunt.all(player.level()).stream().noneMatch(m -> m.mode() == MinerEntity.Mode.HUNT && m.distanceTo(player) < SEES)) return;
        Member member = company(player, state);
        if (member == null) return;
        said = now + SAID;
        say(player, member, pick(player, state.fake == member.who ? FINE : RUN));
    }

    static Answers.Facts facts(ServerPlayer player, Member member) {
        MinecraftServer server = player.level().getServer();
        double[] way = null;
        if (Mine.in(player)) {
            BlockPos lift = Mine.middle(Mine.TOP, Mine.state(server).lift);       // the same place on every floor
            way = new double[] {lift.getX() + 0.5 - player.getX(), lift.getZ() + 0.5 - player.getZ()};
        } else if (Haunt.inOverworld(player)) {
            ServerPlayer.RespawnConfig bed = player.getRespawnConfig();
            BlockPos home = bed != null && bed.respawnData().dimension().equals(Level.OVERWORLD) ? bed.respawnData().pos() : server.overworld().getRespawnData().pos();
            way = new double[] {home.getX() + 0.5 - player.getX(), home.getZ() + 0.5 - player.getZ()};
        }
        List<Answers.Pile> bag = new ArrayList<>();
        for (ItemStack stack : member.bag.getItems()) {
            if (stack.isEmpty()) continue;
            Item item = stack.getItem();
            Answers.Pile pile = new Answers.Pile(member.bag.countItem(item), new ItemStack(item).getHoverName().getString());
            if (!bag.contains(pile)) bag.add(pile);
        }
        return new Answers.Facts(Mine.in(player), way, bag, day(player), 0, HauntState.get(server).level(),
                Catch.taken(player).stream().map(s -> s.getHoverName().getString()).toList(), member.met);
    }

    /** The number F3 shows. */
    private static long day(ServerPlayer player) {
        return Haunt.clock(player.level().getServer()) / Haunt.DAY;
    }

    // ---------------------------------------------------------------- talking to them

    public static void talk(ServerPlayer player, HelperEntity body) {
        Member member = body.member();
        if (member == null || body.leading() || body.angry()) return;
        int food = Math.round(member.food / 2);
        show(player, member, member.trust < Trust.WORDS ? "what." : "yeah?", Component.literal("Hunger  ").append(Component.literal("|".repeat(food)).withStyle(ChatFormatting.GOLD))
                .append(Component.literal("|".repeat(10 - food)).withStyle(ChatFormatting.DARK_GRAY)).append("  " + food + " of 10"), List.of(
                member.waiting == null ? button(member, "Wait here", "wait") : button(member, "Come with me", "follow"),
                member.job == null ? button(member, "Mine with me", "mine") : button(member, "Stop mining", "stop"),
                button(member, "Make something", "make"), button(member, "Show me your bag", "open"), button(member, "Take what I'm holding", "take"), button(member, "Go home", "home"),
                button(member, "I have a question", "ask"), button(member, "You're not " + member.name(), "doubt")), 2);
    }

    private static void questions(ServerPlayer player, Member member, String said) {
        List<ActionButton> buttons = new ArrayList<>();
        for (Ask ask : Ask.values()) buttons.add(button(member, ask.words, word(ask)));
        show(player, member, said, buttons, 2);
    }

    /** What they've got the stuff for. Anything else, you only have to say. */
    private static void makes(ServerPlayer player, Member member) {
        List<ActionButton> buttons = new ArrayList<>();
        for (Item item : Crafts.could(member)) buttons.add(button(member, new ItemStack(item).getHoverName().getString(), Crafts.id(item)));
        if (buttons.isEmpty()) buttons.add(button(member, "Take what I'm holding", "take"));
        show(player, member, (buttons.size() == 1 ? "not much to make anything out of. " : "") + "tell me in the chat if it's something else, like \"make 16 torches\"", buttons, 2);
    }

    private static String word(Ask ask) {
        return ask.name().toLowerCase(Locale.ROOT);
    }

    private static ActionButton button(Member member, String label, String word) {
        return new ActionButton(new CommonButtonData(Component.literal(label), 160),
                Optional.of(new StaticAction(new ClickEvent.RunCommand("dontwakeit talk " + (member.who + 1) + " " + word))));
    }

    private static void show(ServerPlayer player, Member member, String line, List<ActionButton> buttons, int columns) {
        show(player, member, line, null, buttons, columns);
    }

    private static void show(ServerPlayer player, Member member, String line, Component more, List<ActionButton> buttons, int columns) {
        List<DialogBody> body = new ArrayList<>(List.of(new PlainMessage(Component.literal(line), 260)));
        if (more != null) body.add(new PlainMessage(more, 260));
        player.openDialog(Holder.direct(new MultiActionDialog(new CommonDialogData(Component.literal(member.name()), Optional.empty(), true, false, DialogAction.CLOSE,
                body, List.of()), buttons,
                Optional.of(new ActionButton(new CommonButtonData(Component.literal("Never mind"), 160), Optional.empty())), columns)));
    }

    /** A button in one of those, by way of a command. False if they aren't here to hear it. */
    static boolean told(ServerPlayer player, int who, String word) {
        MinecraftServer server = player.level().getServer();
        HelpState state = HelpState.get(server);
        Member member = state.member(who);
        if (!HauntState.get(server).enabled || member == null || member.body == null || member.body.level() != player.level() || member.body.distanceTo(player) > 10 || member.body.leading() || member.body.angry()) return false;
        switch (word) {
            case "wait" -> does(player, member, Says.WAIT);
            case "follow" -> does(player, member, Says.FOLLOW);
            case "mine" -> does(player, member, Says.MINE);
            case "stop" -> does(player, member, Says.STOP);
            case "take" -> does(player, member, Says.TAKE);
            case "home" -> does(player, member, Says.HOME);
            case "open" -> open(player, member);
            case "make" -> makes(player, member);
            case "ask" -> questions(player, member, "go on");
            case "doubt" -> show(player, member, "what do you mean?", List.of(button(member, "I know what you are", "accuse")), 1);
            case "accuse" -> accuse(player, state, member);
            default -> {
                if (Crafts.USUAL.contains(word)) {
                    say(player, member, Crafts.ask(player, member, word.replace('_', ' ')));
                    break;
                }
                Ask ask = Ask.valueOf(word.toUpperCase(Locale.ROOT));
                String line = answer(player, member, ask);
                say(player, member, line);
                questions(player, member, line);
            }
        }
        state.save(server);
        return true;
    }

    /** The same as if you'd typed it. */
    private static void does(ServerPlayer player, Member member, Says what) {
        String line = Talk.obey(player, member, new Hearing.Heard(member.who, false, what, null, null, 0, false, null), "");
        if (line != null) say(player, member, line);
    }

    static final List<String> WORDS;

    static {
        List<String> words = new ArrayList<>(List.of("wait", "follow", "mine", "stop", "take", "home", "open", "ask", "doubt", "accuse"));
        for (Ask ask : Ask.values()) words.add(word(ask));
        words.add("make");
        words.addAll(Crafts.USUAL);
        WORDS = List.copyOf(words);
    }

    /** For the commands: the next one, or everybody who's away, now. */
    static String hurry(ServerPlayer player) {
        HelpState state = HelpState.get(player.level().getServer());
        if (state.off) return "Helpers are off. /dontwakeit helpers on lets them come.";
        for (Member member : state.members) member.away = 0;
        Member member = join(player, state);
        return member == null ? "Everybody's here." : member.name() + " is on the way.";
    }

    /** For the commands: makes one of them a fake, or if one is, has it lead you off. */
    static String fake(ServerPlayer player) {
        HelpState state = HelpState.get(player.level().getServer());
        Member member = state.member(state.fake);
        if (member != null) return member.body != null && lead(player, member) ? "It has something to show you." : "It can't find anywhere to take you from here.";
        for (Member one : state.members) if (one.body != null) {
            pretend(player, state, one);
            return "One of them isn't who they say. Do this again to have it lead you off.";
        }
        return "There's nobody here. /dontwakeit helper brings one.";
    }
}
