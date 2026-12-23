package net.benhocker.dontwakeit;

import java.util.function.Function;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import net.benhocker.dontwakeit.entity.MinerEntity;
import net.benhocker.dontwakeit.entity.PitEntity;
import net.benhocker.dontwakeit.item.KeepsakeItem;
import net.minecraft.commands.CommandPermissionLevels;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.IntegerArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** /dontwakeit: the switch, which needs no cheats, and a way to set off each part, which does. */
final class Orders {
    private Orders() {}

    static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        LiteralArgumentBuilder<CommandSourceStack> root = Commands.literal("dontwakeit")
                .then(Commands.literal("enable").executes(c -> flip(c.getSource(), true)))
                .then(Commands.literal("disable").executes(c -> flip(c.getSource(), false)))
                .then(Commands.literal("status").executes(c -> {
                    boolean on = HauntState.get(c.getSource().getServer()).enabled;
                    return say(c.getSource(), "Don't Wake It is " + (on ? "on" : "off") + " in this world. Switch with /dontwakeit enable or /dontwakeit disable.");
                }));
        for (Pace pace : Pace.values()) root.then(Commands.literal("pace").then(Commands.literal(pace.name().toLowerCase(java.util.Locale.ROOT)).executes(c -> run(c.getSource(), player -> {
            Config.setPace(pace, true);
            Scares.forget();
            return pace == Pace.ACTION ? "Something every few minutes, from now on, in every world." : "Slow and quiet, from now on, in every world.";
        }))));
        root.then(Commands.literal("helpers").then(Commands.literal("on").executes(c -> helpers(c.getSource(), true))).then(Commands.literal("off").executes(c -> helpers(c.getSource(), false))));
        // What the buttons do when you talk to one of them.
        var who = Commands.argument("who", IntegerArgument.integer(1, Helpers.NAMES.size()));
        for (String word : Helpers.WORDS) who.then(Commands.literal(word).executes(c -> {
            ServerPlayer player = c.getSource().getPlayer();
            if (player != null && Helpers.told(player, IntegerArgument.getInteger(c, "who") - 1, word)) return 1;
            c.getSource().sendFailure(Component.literal("They can't hear you."));
            return 0;
        }));
        root.then(Commands.literal("talk").then(who));
        root.then(test("helper", Helpers::hurry));
        root.then(test("fake", Helpers::fake));
        root.then(test("info", Orders::info));
        root.then(test("rouse", player -> {
            Haunt.rouse(player);
            return "It's awake.";
        }));
        root.then(cheat("wake").then(Commands.argument("level", IntegerArgument.integer(0, HauntState.MOST)).executes(c -> run(c.getSource(), player -> {
            HauntState state = state(player);
            state.wake = IntegerArgument.getInteger(c, "level");
            state.save(server(player));
            return info(player);
        }))));
        root.then(cheat("calm").then(Commands.argument("days", IntegerArgument.integer(0, 10)).executes(c -> run(c.getSource(), player -> {
            HauntState state = state(player);
            state.quietUntil = 0;       // nought days ends a quiet that's on
            Haunt.calm(server(player), IntegerArgument.getInteger(c, "days"), 0);
            return info(player);
        }))));
        root.then(test("bait", player -> {
            Bait.remove(server(player), state(player));
            return Bait.place(player, state(player)) ? "Something has been left at " + state(player).bait.toShortString() + "."
                    : "Nowhere good near here: stand in a cave, or near a wooden door, and look away from it.";
        }));
        LiteralArgumentBuilder<CommandSourceStack> sign = cheat("sign");
        for (String kind : Signs.KINDS) sign.then(Commands.literal(kind).executes(c -> run(c.getSource(), player -> {
            boolean left = Signs.leave(player, state(player), kind);
            state(player).save(server(player));
            return left ? "Done: " + kind + "." : "Nowhere good for that just now.";
        })));
        root.then(sign);
        root.then(test("hunt", player -> {
            Hunt.begin(player);
            return "He's coming.";
        }));
        LiteralArgumentBuilder<CommandSourceStack> monster = cheat("monster");
        for (PitEntity.Kind kind : PitEntity.Kind.values()) monster.then(Commands.literal(kind.name().toLowerCase(java.util.Locale.ROOT)).executes(c -> run(c.getSource(), player ->
                !Config.get().monsters() ? "Switched off: monsters is false in config/dontwakeit.json." : place(player) ? Monsters.spawn(player, kind) == null ? "Nowhere for it to stand." : "Listen." : "They only come down the mine, or in the dark.")));
        root.then(monster);
        root.then(test("watch", player -> Hunt.spawn(player, MinerEntity.Mode.WATCH, 14, 24, 40, false) == null ? "Nowhere for him to stand." : "He's watching."));
        root.then(test("still", player -> Hunt.spawn(player, MinerEntity.Mode.STILL, 4, 6, 10, false) == null ? "Nowhere for him to stand." : "He won't move. /dontwakeit clear sends him away."));
        root.then(test("clear", player -> {
            Hunt.clear(server(player));
            Monsters.clear(server(player));
            return "He's gone, and so is anything else.";
        }));
        root.then(test("mine", player -> {
            if (Mine.in(player)) Mine.leave(player, null);
            else Mine.enter(player);
            return Mine.in(player) ? "Down you go. /dontwakeit mine again brings you back." : "Back up.";
        }));
        root.then(test("nightmare", player -> {
            if (Nightmare.in(player)) {
                Nightmare.leave(player, null);
                return "Awake.";
            }
            return Nightmare.begin(player) ? "Asleep. /dontwakeit nightmare again wakes you." : "Not here: it needs the overworld, and some room to walk about.";
        }));
        LiteralArgumentBuilder<CommandSourceStack> scare = cheat("scare");
        for (String name : Scares.ALL) scare.then(Commands.literal(name).executes(c -> run(c.getSource(), player -> Scares.play(player, name) ? "Now: " + name + "." : "This is no place for that one.")));
        root.then(scare);
        root.then(test("village", player -> Lull.visit(player) ? "This is Lull." : "There's nowhere for it: everywhere near is water, mountains or already explored. Try again."));
        root.then(test("chalk", player -> {
            player.getInventory().add(new ItemStack(Things.BLACK_CHALK));
            return "Sneak and use it on a door, after dark.";
        }));
        root.then(test("spread", player -> Doors.reach(player, LullState.get(server(player)), true) ? "It has found this village." : "Not here: it needs three grown villagers with beds, and a door you can't see."));
        root.then(test("midnight", player -> Doors.hurry(server(player)) + " doors are due. Look away."));
        root.then(test("tools", player -> {
            player.getInventory().add(new ItemStack(Things.MINERS_PICK));
            player.getInventory().add(new ItemStack(Things.MINERS_LAMP));
            return "His pick and his lamp.";
        }));
        root.then(test("catch", player -> {
            Catch.take(player);
            return "He has you.";
        }));
        root.then(test("keepsakes", player -> {
            for (int i = 0; i < KeepsakeItem.LETTERS.size(); i++) player.getInventory().add(KeepsakeItem.letter(i));
            for (Item item : new Item[] {Things.LUNCH_TIN, Things.OLD_LAMP_ITEM, Things.BRASS_TALLY, Things.PHOTOGRAPH, Things.TIN_WHISTLE}) player.getInventory().add(new ItemStack(item));
            return "One of each.";
        }));
        dispatcher.register(root);
    }

    // ---------------------------------------------------------------- helpers

    static LiteralArgumentBuilder<CommandSourceStack> cheat(String name) {
        return Commands.literal(name).requires(Commands.hasPermission(CommandPermissionLevels.LEVEL_GAMEMASTERS));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> test(String name, Function<ServerPlayer, String> what) {
        return cheat(name).executes(c -> run(c.getSource(), what));
    }

    /** Does something for the player who typed it, if it's switched on here, and says how it went. */
    private static int run(CommandSourceStack source, Function<ServerPlayer, String> what) {
        ServerPlayer player = source.getPlayer();
        if (player == null || !HauntState.get(source.getServer()).enabled) {
            source.sendFailure(Component.literal(player == null ? "Only a player can do that." : "Don't Wake It is off in this world. Type /dontwakeit enable first."));
            return 0;
        }
        return say(source, what.apply(player));
    }

    private static int say(CommandSourceStack source, String line) {
        source.sendSuccess(() -> Component.literal(line), false);
        return 1;
    }

    /** Needs no cheats: it's only whether you want the company. */
    private static int helpers(CommandSourceStack source, boolean on) {
        return run(source, player -> {
            HelpState state = HelpState.get(server(player));
            state.off = !on;
            state.save(server(player));
            return on ? "Somebody may turn up." : "You'll be on your own. Anything they were carrying comes back to you.";
        });
    }

    private static boolean place(ServerPlayer player) {
        return Mine.in(player) || Haunt.inOverworld(player) && Lull.cult(player.level());
    }

    private static HauntState state(ServerPlayer player) {
        return HauntState.get(server(player));
    }

    private static MinecraftServer server(ServerPlayer player) {
        return player.level().getServer();
    }

    private static String info(ServerPlayer player) {
        HauntState s = state(player);
        long quiet = s.quietUntil - Haunt.clock(server(player));
        return (s.awake ? "Awake" : "Not woken yet") + ", wakefulness " + s.wake + " of " + HauntState.MOST + " (level " + s.level() + "), "
                + (quiet > 0 ? String.format(java.util.Locale.ROOT, "quiet for %.1f more days", quiet / (double) Haunt.DAY) : "no quiet") + ", signs so far " + s.signs
                + ", things he has of yours " + Catch.taken(player).size() + ", pace " + Pace.get().name().toLowerCase(java.util.Locale.ROOT) + ". Since you opened the world: " + Haunt.COUNTS + ".";
    }

    /** Works without cheats in your own single-player world, or for ops. */
    private static int flip(CommandSourceStack source, boolean on) {
        ServerPlayer player = source.getPlayer();
        if (!Commands.hasPermission(CommandPermissionLevels.LEVEL_GAMEMASTERS).test(source)
                && !(player != null && source.getServer().isSingleplayerOwner(player.nameAndId()))) {
            source.sendFailure(Component.literal("Only the world's owner or an op can switch Don't Wake It on or off."));
            return 0;
        }
        Haunt.setEnabled(source.getServer(), on);
        source.sendSuccess(() -> Component.literal(on ? "Don't Wake It is on in this world. Take nothing you didn't put there."
                : "Don't Wake It is off in this world. Anything he took is on its way back to you."), true);
        return 1;
    }
}
