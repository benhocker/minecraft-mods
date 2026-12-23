package net.benhocker.dontwakeit;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

import net.benhocker.dontwakeit.Answers.Ask;
import net.benhocker.dontwakeit.HelpState.Member;
import net.benhocker.dontwakeit.entity.HelperEntity;
import net.benhocker.dontwakeit.entity.MinerEntity;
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
import net.minecraft.server.dialog.body.PlainMessage;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Prediction;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.inventory.ChestMenu;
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

    private Helpers() {}

    static void register() {
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
            HelpState state = HelpState.get(server);
            if (!state.members.isEmpty()) state.save(server);
        });
    }

    static void forget() {
        chat = 3000;
        said = 0;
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
            for (ItemStack stack : new ItemStack[] {new ItemStack(Items.STONE_SWORD), new ItemStack(Items.BREAD, 4), new ItemStack(Items.TORCH, 6 + player.getRandom().nextInt(8))}) member.bag.addItem(stack);
            state.members.add(member);
            return member;
        }
        return null;
    }

    private static void tick(ServerPlayer player, HelpState state, Member member) {
        HelperEntity body = member.body;
        if (body != null && (body.isRemoved() || body.level() != player.level() && member.waiting == null)) {
            body.discard();
            member.body = body = null;
        }
        if (body != null) {
            member.gone = 0;
            member.health = body.getHealth();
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
            String line = member.replaced ? pick(player, POWER) : member.met == day(player) ? HELLO.get(member.who) : pick(player, BACK);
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
        system(player, "multiplayer.player.left", member);
    }

    /** All of them, for good, and everything they were carrying back to you. */
    private static void dismiss(ServerPlayer player, HelpState state) {
        player.closeContainer();
        for (Member member : state.members) {
            if (member.body != null) member.body.discard();
            if (!member.left) system(player, "multiplayer.player.left", member);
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
        if (server.getTickCount() % 40 != 0 || member.body.leading() || !Haunt.active(server) || !Haunt.ready(player) || player.isCreative() || !Hunt.all(level).isEmpty() || Others.taken(player)) return;
        long time = Haunt.clock(server) % Haunt.DAY;
        if (!Mine.in(player) && !(Haunt.inOverworld(player) && level.getGameTime() >= haunt.nextCatch && (Spots.deep(level, player) || time > 13000 && time < 22000))) return;
        lead(player, member);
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

    private static void accuse(ServerPlayer player, HelpState state, Member member) {
        if (state.fake == member.who) {
            turn(player, member, false);
            HauntState haunt = HauntState.get(player.level().getServer());
            haunt.wake = Math.max(0, haunt.wake - 60);
            haunt.save(player.level().getServer());
            Haunt.tell(player, "It stops smiling. Then it stops doing anything a person does. Something under the ground settles a little.");
            return;
        }
        say(player, member, "wow. ok. i'm going to bed");
        HelperEntity body = member.body;
        leave(player, member, (int) Haunt.DAY);
        body.discard();
    }

    // ---------------------------------------------------------------- what they say

    static void say(ServerPlayer player, Member member, String line) {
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
        if (member == null || body.leading()) return;
        show(player, member, "yeah?", List.of(
                member.waiting == null ? button(member, "Wait here", "wait") : button(member, "Come with me", "follow"),
                button(member, "Show me your bag", "open"), button(member, "I have a question", "ask"), button(member, "You're not " + member.name(), "doubt")), 1);
    }

    private static void questions(ServerPlayer player, Member member, String said) {
        List<ActionButton> buttons = new ArrayList<>();
        for (Ask ask : Ask.values()) buttons.add(button(member, ask.words, word(ask)));
        show(player, member, said, buttons, 2);
    }

    private static String word(Ask ask) {
        return ask.name().toLowerCase(Locale.ROOT);
    }

    private static ActionButton button(Member member, String label, String word) {
        return new ActionButton(new CommonButtonData(Component.literal(label), 160),
                Optional.of(new StaticAction(new ClickEvent.RunCommand("dontwakeit talk " + (member.who + 1) + " " + word))));
    }

    private static void show(ServerPlayer player, Member member, String line, List<ActionButton> buttons, int columns) {
        player.openDialog(Holder.direct(new MultiActionDialog(new CommonDialogData(Component.literal(member.name()), Optional.empty(), true, false, DialogAction.CLOSE,
                List.of(new PlainMessage(Component.literal(line), 260)), List.of()), buttons,
                Optional.of(new ActionButton(new CommonButtonData(Component.literal("Never mind"), 160), Optional.empty())), columns)));
    }

    /** A button in one of those, by way of a command. False if they aren't here to hear it. */
    static boolean told(ServerPlayer player, int who, String word) {
        MinecraftServer server = player.level().getServer();
        HelpState state = HelpState.get(server);
        Member member = state.member(who);
        if (!HauntState.get(server).enabled || member == null || member.body == null || member.body.level() != player.level() || member.body.distanceTo(player) > 10 || member.body.leading()) return false;
        switch (word) {
            case "wait" -> {
                member.waiting = GlobalPos.of(player.level().dimension(), member.body.blockPosition());
                say(player, member, "ok. i'll be here");
            }
            case "follow" -> {
                member.waiting = null;
                say(player, member, "coming");
            }
            case "open" -> player.openMenu(new SimpleMenuProvider((id, inventory, p) -> ChestMenu.threeRows(id, inventory, member.bag), Component.literal(member.name() + "'s bag")));
            case "ask" -> questions(player, member, "go on");
            case "doubt" -> show(player, member, "what do you mean?", List.of(button(member, "I know what you are", "accuse")), 1);
            case "accuse" -> accuse(player, state, member);
            default -> {
                Ask ask = Ask.valueOf(word.toUpperCase(Locale.ROOT));
                Answers.Facts facts = facts(player, member);
                if (state.fake == who && player.getRandom().nextFloat() < LIES) facts = Answers.twist(ask, facts, new java.util.Random(player.getRandom().nextLong()));
                String line = Answers.say(ask, facts);
                say(player, member, line);
                questions(player, member, line);
            }
        }
        state.save(server);
        return true;
    }

    static final List<String> WORDS;

    static {
        List<String> words = new ArrayList<>(List.of("wait", "follow", "open", "ask", "doubt", "accuse"));
        for (Ask ask : Ask.values()) words.add(word(ask));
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
