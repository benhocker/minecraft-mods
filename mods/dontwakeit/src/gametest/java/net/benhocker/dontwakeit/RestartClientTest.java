package net.benhocker.dontwakeit;

import static net.benhocker.dontwakeit.Kit.check;
import static net.benhocker.dontwakeit.Kit.log;
import static net.benhocker.dontwakeit.Kit.player;
import static net.benhocker.dontwakeit.Kit.state;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.impl.client.gametest.world.TestWorldSaveImpl;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Everything saved has to survive closing the whole game, not just the world: what a world has saved under a name nobody
 * has registered yet is thrown away. So this runs first, opens the world the last run of the game left behind, checks it,
 * and then leaves one for the next run. Run the tests twice for a full check.
 */
public class RestartClientTest implements FabricClientGameTest {
    private static final Path KEPT = Path.of("").toAbsolutePath().getParent().getParent().resolve("restart");
    private static final Path DREAMING = KEPT.resolveSibling("restart-dreaming");
    private static final BlockPos MARK = new BlockPos(3, 77, 3);

    @Override
    public void runTest(ClientGameTestContext context) {
        try {
            if (Files.exists(KEPT.resolve("level.dat"))) {
                String floors = Files.readString(KEPT.resolve("floors.txt"));
                Path list = KEPT.resolve("chests.txt");
                String chests = Files.exists(list) ? Files.readString(list) : null;
                Path save = context.computeOnClient(c -> c.getLevelSource().getBaseDir()).resolve("restarted");
                copy(KEPT, save);
                try (TestSingleplayerContext world = new TestWorldSaveImpl(context, save).open()) {
                    context.waitTicks(20);
                    world.getServer().runOnServer(s -> {
                        HauntState state = state(s);
                        check(state.enabled && state.awake && state.wake >= 345 && state.wake < 380, "the haunting was forgotten: " + state.wake);
                        check(state.signs == 5 && state.marks.contains(MARK), "the signs were forgotten");
                        List<ItemStack> taken = Catch.taken(player(s));
                        check(taken.size() == 1 && taken.getFirst().is(Items.DIAMOND_PICKAXE) && taken.getFirst().getHoverName().getString().equals("Mine"),
                                "what he took was lost: " + taken);
                        check(Mine.in(player(s)) && player(s).hasAttached(Mine.WAY_OUT), "they should still be in the mine, with a way out");
                        check(Mine.state(s).floors.stream().map(f -> f.tunnels().toString()).toList().toString().equals(floors), "the mine should be the way it was left");
                        if (chests == null) log("a mine from before there were chests: now " + Mine.state(s).chests.size());
                        check(chests == null ? Mine.state(s).chests.size() >= 12 : Kit.chests(s).equals(chests), "the chests should be there, with the same things in: " + Kit.chests(s) + " not " + chests);
                        check(Mine.state(s).toolsTaken, "the tools should still be gone from the chest");
                        Mine.leave(player(s), null);
                        check(player(s).level() == s.overworld(), "the lift should still work");
                        LullState lull = LullState.get(s);
                        check(lull.site.equals(new BlockPos(5000, 70, 5000)) && lull.built && lull.met && lull.gone.equals(List.of(3)) && lull.reached.getFirst().drawAt() == 77
                                && lull.doors.equals(List.of(new LullState.Door(lull.site, lull.site.above(), true, 99999))), "what Lull remembers should be the same");
                    });
                    world.getServer().runOnServer(s -> {
                        HelpState help = HelpState.get(s);
                        HelpState.Member dan = help.member(0), wren = help.member(1);
                        check(help.members.size() == 2 && help.fake == 1 && help.lead > 900000, "who's here, and who isn't, was forgotten");
                        check(dan.bag.countItem(Items.EMERALD) == 7 && dan.bag.getItems().stream().anyMatch(i -> i.is(Items.DIAMOND_SWORD) && i.isEnchanted() && i.getHoverName().getString().equals("Dan's")), "his bag: " + dan.bag);
                        check(dan.met == 3 && dan.waiting != null && dan.waiting.pos().equals(MARK) && wren.waiting == null && wren.away > 4000 && wren.away < 5000, "where they were was forgotten");
                        check(dan.trust == 33 && dan.warned == 1 && dan.food > 7 && dan.food <= 7.5 && wren.tools && wren.trust == Trust.START, "and how they felt about it: " + dan.trust + " " + dan.food);
                        // What wren was making, and the table it was being made on: still down, or back in the bag, but one of it.
                        if (wren.craft != null) {
                            check(wren.craft.things.equals(List.of(new Crafts.Thing(Items.IRON_PICKAXE, 2), new Crafts.Thing(Items.TORCH, 16))) && wren.craft.made == 1 && wren.craft.heat == 1000 && wren.craft.trips == 2 && !wren.craft.own, "what they were making was forgotten");
                            check(wren.bag.countItem(Items.CRAFTING_TABLE) + (s.overworld().getBlockState(MARK.above(6)).is(net.minecraft.world.level.block.Blocks.CRAFTING_TABLE) ? 1 : 0) == 1, "one table, wherever it is");
                            log("RestartClientTest: what they were making is still there");
                        }
                        check(Digs.placedByHand(s.overworld(), MARK.above(3)) && !Digs.placedByHand(s.overworld(), MARK.above(4)), "what the player built was forgotten");
                    });
                    Kit.until(context, world.getServer(), 100, "the widow", s -> Lull.living(s.overworld(), 4).size() == 1 && Lull.living(s.overworld(), 4).getFirst().place() == 6
                            && Lull.living(s.overworld(), 4).getFirst().getName().getString().equals("Widow Crane"));
                }
                log("RestartClientTest: what the last run of the game saved is all here");
            } else {
                log("RestartClientTest: nothing from an earlier run to check yet; run the tests again");
            }
            dreaming(context);
            Path left;
            String floors, chests;
            try (TestSingleplayerContext world = context.worldBuilder().create()) {
                context.waitTicks(40);
                left = world.getWorldSave().getSaveDirectory();
                world.getServer().runOnServer(s -> {
                    Haunt.setEnabled(s, true);
                    HauntState state = state(s);
                    state.awake = true;
                    state.wake = 345;
                    state.signs = 5;
                    state.signIn = state.baitIn = 100000;
                    state.marks.add(MARK);
                    state.quietUntil = Haunt.clock(s) + Haunt.DAY;      // so the mine keeps still
                    HelpState help = HelpState.get(s);
                    help.next = 1000000;
                    HelpState.Member dan = new HelpState.Member(0, 3), wren = new HelpState.Member(1, 4);
                    ItemStack sword = new ItemStack(Items.DIAMOND_SWORD);
                    sword.set(DataComponents.CUSTOM_NAME, Component.literal("Dan's"));
                    sword.enchant(s.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.ENCHANTMENT).getOrThrow(net.minecraft.world.item.enchantment.Enchantments.SHARPNESS), 3);
                    dan.bag.setItem(5, sword);
                    dan.bag.setItem(26, new ItemStack(Items.EMERALD, 7));
                    dan.waiting = net.minecraft.core.GlobalPos.of(s.overworld().dimension(), MARK);
                    wren.away = 5000;
                    dan.trust = 33;
                    dan.warned = 1;
                    dan.food = 7.5f;
                    dan.tools = wren.tools = true;
                    Digs.placed(s.overworld(), MARK.above(3));
                    wren.craft = new Crafts.Order(List.of(new Crafts.Thing(Items.IRON_PICKAXE, 2), new Crafts.Thing(Items.TORCH, 16)), false);
                    wren.craft.made = 1;
                    wren.craft.heat = 1000;
                    wren.craft.trips = 2;
                    wren.station = net.minecraft.core.GlobalPos.of(s.overworld().dimension(), MARK.above(6));
                    s.overworld().setBlockAndUpdate(MARK.above(6), net.minecraft.world.level.block.Blocks.CRAFTING_TABLE.defaultBlockState());
                    help.members.addAll(List.of(dan, wren));
                    help.fake = 1;
                    help.lead = 1000000;
                    help.save(s);
                    state.nextCatch = s.overworld().getGameTime() + Pace.SLOW.gap;
                    state.save(s);
                    ItemStack mine = new ItemStack(Items.DIAMOND_PICKAXE);
                    mine.set(DataComponents.CUSTOM_NAME, Component.literal("Mine"));
                    player(s).setAttached(Catch.TAKEN, List.of(mine));
                });
                floors = world.getServer().computeOnServer(s -> {
                    Mine.drag(player(s));
                    LullState lull = LullState.get(s);
                    lull.site = new BlockPos(5000, 70, 5000);
                    lull.built = lull.met = true;
                    lull.gone.add(3);
                    lull.doors.add(new LullState.Door(lull.site, lull.site.above(), true, 99999));
                    lull.reached.add(new LullState.Reached(lull.site, 77));
                    lull.save(s);
                    var person = Things.TOWNSFOLK.create(s.overworld(), net.minecraft.world.entity.EntitySpawnReason.EVENT);
                    person.snapTo(player(s).getX() + 2, player(s).getY(), player(s).getZ(), 0, 0);
                    person.settle(4, 6, 2, "Widow Crane");
                    person.setNoAi(true);
                    s.overworld().addFreshEntity(person);
                    MineState mine = Mine.state(s);
                    mine.toolsTaken = true;
                    for (int tunnel = 0; tunnel < Maze.TUNNELS; tunnel++) Mine.shut(Mine.level(s), mine, Mine.TOP, tunnel);
                    return mine.floors.stream().map(f -> f.tunnels().toString()).toList().toString();
                });
                chests = world.getServer().computeOnServer(Kit::chests);
                context.waitTicks(20);
            }
            if (Files.exists(KEPT)) delete(KEPT);
            copy(left, KEPT);
            Files.writeString(KEPT.resolve("floors.txt"), floors);
            Files.writeString(KEPT.resolve("chests.txt"), chests);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        log("RestartClientTest finished");
    }

    /** The game closed in the middle of a nightmare: awake next time, beside the bed, with everything, and what they'd dropped. */
    private static void dreaming(ClientGameTestContext context) throws IOException {
        if (Files.exists(DREAMING.resolve("level.dat"))) {
            Path save = context.computeOnClient(c -> c.getLevelSource().getBaseDir()).resolve("dreaming");
            copy(DREAMING, save);
            try (TestSingleplayerContext world = new TestWorldSaveImpl(context, save).open()) {
                Kit.until(context, world.getServer(), 200, "waking up", s -> player(s).level() == s.overworld());
                world.getServer().runOnServer(s -> {
                    var bag = player(s).getInventory();
                    check(bag.countItem(Items.DIAMOND_PICKAXE) == 1 && bag.countItem(Items.EMERALD) == 3 && bag.countItem(Items.DIAMOND) == 0, "they should have what they had, and what they dropped: " + bag.getNonEquipmentItems());
                    check(player(s).blockPosition().closerThan(MARK, 5) && !player(s).hasAttached(Nightmare.BED), "and be beside the bed: " + player(s).blockPosition());
                    check(s.overworld().getBlockEntity(MARK.east(3)) instanceof net.minecraft.world.Container chest && chest.countItem(Items.DIAMOND) == 20, "and what's in the real chest should still be there");
                });
            }
            log("RestartClientTest: woke up from the last run's nightmare");
        }
        Path left;
        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            context.waitTicks(40);
            left = world.getWorldSave().getSaveDirectory();
            world.getServer().runOnServer(s -> {
                Kit.house(s.overworld(), MARK.offset(-3, -1, -3));
                s.overworld().setBlockAndUpdate(MARK.east(3), net.minecraft.world.level.block.Blocks.CHEST.defaultBlockState());
                ((net.minecraft.world.Container) s.overworld().getBlockEntity(MARK.east(3))).setItem(0, new ItemStack(Items.DIAMOND, 20));
                Haunt.setEnabled(s, true);
                Kit.goTo(s, MARK.getX() + 0.5, MARK.getY(), MARK.getZ() + 0.5, 0, 0);
                player(s).getInventory().add(new ItemStack(Items.DIAMOND_PICKAXE));
                check(Nightmare.begin(player(s)), "they should be dreaming");
            });
            context.waitTicks(20);
            world.getServer().runOnServer(s -> player(s).drop(new ItemStack(Items.EMERALD, 3), true, net.minecraft.util.Prediction.SERVER_ONLY).setNeverPickUp());
            context.waitTicks(20);
        }
        if (Files.exists(DREAMING)) delete(DREAMING);
        copy(left, DREAMING);
    }

    private static void copy(Path from, Path to) throws IOException {
        try (Stream<Path> files = Files.walk(from)) {
            for (Path file : files.toList()) {
                Path at = to.resolve(from.relativize(file).toString());
                if (Files.isDirectory(file)) Files.createDirectories(at);
                else if (!file.endsWith("session.lock")) Files.copy(file, at);
            }
        }
    }

    private static void delete(Path folder) throws IOException {
        try (Stream<Path> files = Files.walk(folder)) {
            for (Path file : files.sorted(java.util.Comparator.reverseOrder()).toList()) Files.delete(file);
        }
    }
}
