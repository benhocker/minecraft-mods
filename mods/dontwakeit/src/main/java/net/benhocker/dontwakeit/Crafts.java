package net.benhocker.dontwakeit;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Predicate;
import java.util.stream.Collectors;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.benhocker.dontwakeit.Hearing.Want;
import net.benhocker.dontwakeit.HelpState.Member;
import net.benhocker.dontwakeit.Making.Goal;
import net.benhocker.dontwakeit.Making.Plan;
import net.benhocker.dontwakeit.Making.Step;
import net.benhocker.dontwakeit.Making.Way;
import net.benhocker.dontwakeit.entity.HelperEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.Prediction;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.crafting.ShapelessRecipe;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.item.crafting.SmeltingRecipe;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

/**
 * Helpers making things: by the game's own recipes, out of their own bag and nothing else. What to do next is worked out afresh from
 * what's in the bag each time, and each thing made goes in and comes out in one tick, so stopping anywhere, for any reason, leaves
 * everything either not made yet or made. The one thing ever out of the bag is their own table or furnace, and where that is is saved.
 */
public final class Crafts {
    /** Ticks at a table, and how near one has to be. */
    static final int WORK = 30;
    private static final int NEAR = 6, ASKED = 900, TRIPS = 6;
    private static final int COAL = 1600, WOOD = 300;

    /** Something still to make. */
    record Thing(Item item, int count) {
        private static final Codec<Thing> CODEC = RecordCodecBuilder.create(i -> i.group(BuiltInRegistries.ITEM.byNameCodec().fieldOf("item").forGetter(Thing::item), Codec.INT.fieldOf("count").forGetter(Thing::count)).apply(i, Thing::new));
    }

    /** What somebody's making. The first of the things is the one they're on. */
    public static final class Order {
        static final Codec<Order> CODEC = RecordCodecBuilder.create(i -> i.group(
                Thing.CODEC.listOf().fieldOf("things").forGetter(o -> List.copyOf(o.things)),
                Codec.INT.optionalFieldOf("made", 0).forGetter(o -> o.made),
                Codec.INT.optionalFieldOf("trips", 0).forGetter(o -> o.trips),
                Codec.INT.optionalFieldOf("heat", 0).forGetter(o -> o.heat),
                Codec.BOOL.optionalFieldOf("own", false).forGetter(o -> o.own),
                Codec.BOOL.optionalFieldOf("dear", false).forGetter(o -> o.dear)).apply(i, Order::new));

        final List<Thing> things;
        /** How many of the first are in the bag waiting to be handed over; times they've gone for more, or 0 if they mayn't; ticks the fuel that's burning has left. */
        int made, trips, heat;
        /** For themselves; and whether they've been told they may use what's precious. */
        public final boolean own;
        boolean dear;

        private Order(List<Thing> things, int made, int trips, int heat, boolean own, boolean dear) {
            this.things = new ArrayList<>(things);
            this.made = made;
            this.trips = trips;
            this.heat = heat;
            this.own = own;
            this.dear = dear;
        }

        Order(List<Thing> things, boolean own) {
            this(things, 0, 0, 0, own, false);
        }

        private boolean done() {
            return made >= things.getFirst().count;
        }
    }

    /** What to do next: something to make, or if that's null, something to hand over. */
    public record Task(Step<Item> step) {}

    /** How an order stands: what to do, or what's short. Dear is what it would take of what they'd rather ask about first. */
    private record Look(Plan<Item> plan, Map<Set<Item>, Integer> missing, Set<Item> dear) {}

    static final List<String> USUAL = List.of("iron_pickaxe", "stone_pickaxe", "iron_sword", "stone_sword", "iron_axe", "torch", "shield", "bow", "arrow", "iron_chestplate", "crafting_table", "furnace", "chest", "ladder", "white_bed", "oak_boat", "bucket", "bread");

    private static Collection<RecipeHolder<?>> read;
    private static Making<Item> making;

    private Crafts() {}

    static void forget() {
        read = null;
        making = null;
    }

    // ---------------------------------------------------------------- the game's recipes

    private static Making<Item> making(ServerLevel level) {
        Collection<RecipeHolder<?>> all = level.recipeAccess().getRecipes();
        if (all == read) return making;
        List<Way<Item>> ways = new ArrayList<>();
        for (RecipeHolder<?> holder : all.stream().sorted(Comparator.comparing(h -> h.id().identifier().getPath(), Making.plainFirst())).toList()) {
            Way<Item> way = way(holder.value());
            if (way != null) ways.add(way);
        }
        read = all;
        return making = new Making<>(ways);
    }

    /** Only the ones with a fixed answer: dyeing, mending and copying need more than counting. */
    private static Way<Item> way(Object recipe) {
        if (recipe instanceof SmeltingRecipe smelting) {
            Set<Item> from = items(smelting.input());
            ItemStack out = from.isEmpty() ? ItemStack.EMPTY : smelting.assemble(new SingleRecipeInput(new ItemStack(from.iterator().next())));
            return out.isEmpty() ? null : new Way<>(out.getItem(), out.getCount(), List.of(from), false, smelting.cookingTime(), smelting);
        }
        List<Optional<Ingredient>> grid = recipe instanceof CraftingRecipe crafting ? grid(crafting) : List.of();
        List<Set<Item>> needs = grid.stream().flatMap(Optional::stream).map(Crafts::items).toList();
        if (needs.isEmpty() || needs.stream().anyMatch(Set::isEmpty)) return null;
        CraftingRecipe crafting = (CraftingRecipe) recipe;
        ItemStack out = crafting.assemble(input(crafting, needs.stream().map(need -> new ItemStack(need.iterator().next())).toList()));
        return out.isEmpty() ? null : new Way<>(out.getItem(), out.getCount(), needs, crafting instanceof ShapedRecipe shaped ? shaped.getWidth() > 2 || shaped.getHeight() > 2 : needs.size() > 4, 0, crafting);
    }

    private static Set<Item> items(Ingredient ingredient) {
        return ingredient.items().map(holder -> holder.value()).collect(Collectors.toCollection(LinkedHashSet::new));
    }

    private static List<Optional<Ingredient>> grid(CraftingRecipe recipe) {
        if (recipe instanceof ShapedRecipe shaped) return shaped.getIngredients();
        return recipe instanceof ShapelessRecipe ? recipe.placementInfo().ingredients().stream().map(Optional::of).toList() : List.of();
    }

    /** Laid out the way the recipe has it. */
    private static CraftingInput input(CraftingRecipe recipe, List<ItemStack> uses) {
        List<ItemStack> places = new ArrayList<>();
        int next = 0;
        for (Optional<Ingredient> place : grid(recipe)) places.add(place.isEmpty() ? ItemStack.EMPTY : uses.get(next++));
        return recipe instanceof ShapedRecipe shaped ? CraftingInput.of(shaped.getWidth(), shaped.getHeight(), places) : CraftingInput.of(places.size(), 1, places);
    }

    // ---------------------------------------------------------------- what's in the bag

    static String id(Item item) {
        return BuiltInRegistries.ITEM.getKey(item).getPath();
    }

    /** What they'd ask about before using up: gems, rare things and anybody's gear. */
    private static boolean dear(Item item) {
        ItemStack stack = new ItemStack(item);
        String id = id(item);
        return id.contains("diamond") || id.contains("netherite") || id.contains("emerald") || id.equals("ancient_debris") || stack.getRarity() != Rarity.COMMON
                || stack.has(DataComponents.MAX_DAMAGE);
    }

    /** Anything with a name, an enchantment, a scratch or something in it is never used for anything. */
    private static Map<Item, Integer> stock(Member member, Order order, boolean dear) {
        Map<Item, Integer> stock = new HashMap<>();
        for (ItemStack stack : member.bag.getItems()) if (!stack.isEmpty() && stack.getComponentsPatch().isEmpty() && (dear || !dear(stack.getItem()))) stock.merge(stack.getItem(), stack.getCount(), Integer::sum);
        // Not what's made and waiting to be handed over, and not what it's being made on.
        if (order.made > 0) stock.computeIfPresent(order.things.getFirst().item, (item, count) -> count > order.made ? count - order.made : null);
        return stock;
    }

    private static Look look(HelperEntity body, Order order) {
        Look plain = look(body, order, false);
        if (plain.plan != null) return plain;
        Look dear = look(body, order, true);
        // Diamonds for a diamond pickaxe were asked for.
        dear.dear.removeIf(item -> order.things.stream().anyMatch(thing -> Wares.GEMS.stream().anyMatch(gem -> id(thing.item).startsWith(gem) && id(item).startsWith(gem))));
        return dear.plan != null || dear.missing.values().stream().mapToInt(n -> n).sum() < plain.missing.values().stream().mapToInt(n -> n).sum() && dear.dear.isEmpty() ? dear : plain;
    }

    private static Look look(HelperEntity body, Order order, boolean dear) {
        Making<Item> making = making((ServerLevel) body.level());
        Map<Item, Integer> stock = stock(body.member(), order, dear);
        List<Goal<Item>> goals = new ArrayList<>();
        for (Thing thing : order.things) goals.add(new Goal<>(thing.item, thing.count - (goals.isEmpty() ? order.made : 0)));
        List<Item> stations = new ArrayList<>();
        // A table or a furnace of their own comes first, if it takes one and there isn't one; and a furnace takes a table.
        Plan<Item> plan;
        while (true) {
            List<Goal<Item>> all = new ArrayList<>(stations.stream().map(item -> new Goal<>(item, 1)).toList());
            all.addAll(goals);
            plan = making.plan(stock, all);
            if (plan == null) {
                // If a table's going to be needed as well, better to say so now.
                if (!stations.contains(Items.CRAFTING_TABLE) && order.things.stream().anyMatch(thing -> making.takesTable(thing.item)) && !has(body, Items.CRAFTING_TABLE)) {
                    stations.addFirst(Items.CRAFTING_TABLE);
                    continue;
                }
                Map<Set<Item>, Integer> missing = making.missing(stock, all);
                // Enough for each by itself and not for both: whatever they're made of, there isn't enough of it.
                if (missing.isEmpty()) missing.put(Set.of(Items.OAK_PLANKS, Items.BIRCH_PLANKS), 4);
                return new Look(null, missing, new LinkedHashSet<>());
            }
            Item lacks = null;
            for (Step<Item> step : plan.steps()) {
                Item needs = step.way().cook() > 0 ? Items.FURNACE : step.way().table() ? Items.CRAFTING_TABLE : null;
                if (needs != null && !stations.contains(needs) && !has(body, needs)) lacks = needs;
            }
            if (lacks == null) break;
            // The table first: the furnace is made on it.
            stations.add(lacks == Items.FURNACE ? stations.size() : 0, lacks);
        }
        int first = stations.size();
        List<Step<Item>> steps = plan.steps().stream().map(s -> new Step<>(s.way(), s.uses(), s.goal() - first)).toList();
        Set<Item> used = new LinkedHashSet<>();
        for (Step<Item> step : steps) for (Item use : step.uses()) if (dear(use)) used.add(use);
        int burn = steps.stream().mapToInt(step -> step.way().cook()).sum() - order.heat;
        for (var left : plan.left().entrySet()) burn -= left.getValue() * burns(left.getKey());
        if (burn > 0) return new Look(null, new HashMap<>(Map.of(Set.of(Items.COAL), Math.ceilDiv(burn, COAL))), new LinkedHashSet<>());
        return new Look(new Plan<>(steps, plan.left()), Map.of(), used);
    }

    private static int burns(Item item) {
        ItemStack stack = new ItemStack(item);
        return stack.is(ItemTags.COALS) ? COAL : stack.is(ItemTags.LOGS_THAT_BURN) || stack.is(ItemTags.PLANKS) && !id(item).startsWith("crimson") && !id(item).startsWith("warped") ? WOOD : 0;
    }

    // ---------------------------------------------------------------- being asked

    /** Somebody's been asked to make something. What they say to it; null if it isn't anything they know. */
    static String ask(ServerPlayer player, Member member, String words) {
        ServerLevel level = player.level();
        Making<Item> making = making(level);
        Set<String> ids = new TreeSet<>();
        for (Item item : BuiltInRegistries.ITEM) if (making.knows(item) && BuiltInRegistries.ITEM.getKey(item).getNamespace().equals("minecraft")) ids.add(id(item));
        List<Wares.Ware> wares = Wares.find(words, ids);
        if (wares.isEmpty()) return null;
        boolean smelt = words.startsWith("smelt "), own = words.contains("yourself") || words.contains("your own");
        List<Thing> things = new ArrayList<>();
        for (Wares.Ware ware : wares) {
            List<Thing> best = null;
            int least = Integer.MAX_VALUE;
            // Whichever they've got the stuff for; or else are nearest to.
            for (List<String> option : ware.options().subList(0, Math.min(20, ware.options().size()))) {
                List<Thing> these = option.stream().map(id -> new Thing(item(id), ware.amount() > 0 ? ware.amount() : making.batch(item(id)))).toList();
                Look look = look(member.body, new Order(these, own));
                int lacks = look.plan != null && look.dear.isEmpty() ? 0 : 1 + look.missing.values().stream().mapToInt(n -> n).sum() + (look.dear.isEmpty() ? 0 : 100);
                if (lacks >= least) continue;
                least = lacks;
                best = these;
                if (lacks == 0) break;
            }
            if (smelt && ware.amount() == 0 && least == 0) best = List.of(new Thing(best.getFirst().item, most(member.body, best.getFirst().item)));
            things.addAll(best);
        }
        return start(player, member, new Order(things, own));
    }

    /** As many as there's stuff for, up to a stack. */
    private static int most(HelperEntity body, Item item) {
        int most = 1;
        for (int step = 32; step > 0; step /= 2) if (most + step <= 64 && look(body, new Order(List.of(new Thing(item, most + step)), false)).plan != null) most += step;
        return most;
    }

    private static Item item(String id) {
        return BuiltInRegistries.ITEM.getValue(Identifier.withDefaultNamespace(id));
    }

    private static String start(ServerPlayer player, Member member, Order order) {
        Look look = look(member.body, order);
        int now = player.level().getServer().getTickCount();
        member.offer = null;
        if (look.plan == null) {
            String needs = "i need " + list(look.missing) + (order.things.size() > 1 ? " for all that" : " for that");
            Fetch fetch = fetch(player, member, look.missing);
            if (fetch == null) return needs + ". got any?";
            member.offer = order;
            member.offered = now + ASKED;
            return needs + ". want me to go and get " + (look.missing.size() == 1 ? look.missing.values().iterator().next() == 1 ? "it?" : "some?" : fetch.all ? "it all?" : "the " + fetch.want.name().toLowerCase(Locale.ROOT) + "? the rest's up to you");
        }
        if (!look.dear.isEmpty() && !order.dear) {
            member.offer = order;
            member.offered = now + ASKED;
            Map<Set<Item>, Integer> uses = new LinkedHashMap<>();
            for (Step<Item> step : look.plan.steps()) for (Item use : step.uses()) if (look.dear.contains(use)) uses.merge(Set.of(use), 1, Integer::sum);
            return "that'd use up " + list(uses) + ". you sure?";
        }
        take(member, order);
        boolean slow = look.plan.steps().stream().anyMatch(step -> step.way().cook() > 0);
        return "ok, " + things(order) + (slow ? ". got to smelt first so give me a minute" : " coming up");
    }

    private static void take(Member member, Order order) {
        member.craft = order;
        member.job = null;
        member.offer = null;
        member.body.calm();
    }

    /** You said yes, or no, to what they offered. Null if they hadn't. */
    static String answered(ServerPlayer player, Member member, boolean yes) {
        Order order = member.offer;
        member.offer = null;
        if (order == null || player.level().getServer().getTickCount() > member.offered) return null;
        if (!yes) return "ok, i won't";
        Look look = look(member.body, order);
        if (look.plan != null) {
            order.dear = true;
            take(member, order);
            return "ok, " + things(order) + " coming up";
        }
        take(member, order);
        order.trips = 1;
        return go(player, member, order, look) ? "ok, going for " + member.job.want.name().toLowerCase(Locale.ROOT) : "actually no, i can't get that here";
    }

    private record Fetch(Want want, int amount, boolean all) {}

    /** The first of what's missing that they could dig up themselves. */
    private static Fetch fetch(ServerPlayer player, Member member, Map<Set<Item>, Integer> missing) {
        if (Mine.in(player) || !Digs.allowed(player.level())) return null;
        Fetch first = null;
        boolean all = true;
        for (var lack : missing.entrySet()) {
            Fetch fetch = fetch(lack.getKey().iterator().next(), lack.getValue());
            if (fetch != null && !Digs.equipped(member, fetch.want)) fetch = null;
            all &= fetch != null;
            if (first == null) first = fetch;
        }
        return first == null ? null : new Fetch(first.want, first.amount, all);
    }

    private static Fetch fetch(Item item, int count) {
        ItemStack stack = new ItemStack(item);
        if (stack.is(ItemTags.LOGS)) return new Fetch(Want.WOOD, count, true);
        if (stack.is(ItemTags.PLANKS)) return new Fetch(Want.WOOD, Math.ceilDiv(count, 4), true);
        if (item == Items.STICK) return new Fetch(Want.WOOD, Math.ceilDiv(count, 8), true);
        if (item == Items.COBBLESTONE || item == Items.STONE) return new Fetch(Want.STONE, count, true);
        String id = id(item);
        for (Want want : List.of(Want.IRON, Want.COPPER, Want.GOLD, Want.COAL, Want.REDSTONE, Want.LAPIS, Want.DIAMOND, Want.EMERALD)) {
            String name = want.name().toLowerCase(Locale.ROOT);
            if (id.equals(name) || id.equals(name + "_ingot") || id.equals("raw_" + name) || id.equals(name + "_lazuli")) return new Fetch(want, count, true);
        }
        return null;
    }

    private static boolean go(ServerPlayer player, Member member, Order order, Look look) {
        Fetch fetch = order.trips == 0 || order.trips > TRIPS ? null : fetch(player, member, look.missing);
        if (fetch == null) {
            member.craft = null;
            return false;
        }
        order.trips++;
        member.waiting = null;
        member.job = new Digs.Job(fetch.want, fetch.amount);
        return true;
    }

    /** The usual things they've got the stuff for, for the menu and for when you ask. */
    static List<Item> could(Member member) {
        return USUAL.stream().map(Crafts::item).filter(item -> {
            Look look = look(member.body, new Order(List.of(new Thing(item, 1)), false));
            return look.plan != null && look.dear.isEmpty();
        }).toList();
    }

    static String could(ServerPlayer player, Member member) {
        List<Item> all = could(member);
        return all.isEmpty() ? "nothing with what's in my bag. give me some wood or something" : "with what i've got? " + String.join(", ", all.subList(0, Math.min(6, all.size())).stream().map(item -> name(item, 1)).toList()) + (all.size() > 6 ? ", stuff like that" : "");
    }

    // ---------------------------------------------------------------- how they'd say it

    private static final Set<String> MASS = Set.of("iron", "gold", "copper", "coal", "cobblestone", "stone", "redstone", "string", "leather", "wheat", "bread", "wool", "glass", "paper", "sand", "gunpowder", "sugar", "flint", "lapis lazuli", "tnt", "bamboo");

    static String name(Item item, int count) {
        String name = new ItemStack(item).getHoverName().getString().toLowerCase(Locale.ROOT).replaceAll("^(iron|gold|copper) ingot$", "$1");
        if (count == 1 || MASS.contains(name) || name.endsWith("s")) return name;
        return name + (name.endsWith("ch") || name.endsWith("sh") ? "es" : "s");
    }

    /** "3 iron and 2 sticks". Where any kind would do, it's only the last word: planks, not oak planks. */
    private static String list(Map<Set<Item>, Integer> all) {
        List<String> parts = new ArrayList<>();
        all.forEach((any, count) -> {
            Item first = any.iterator().next();
            Set<String> last = any.stream().map(item -> id(item).replaceAll(".*_", "")).collect(Collectors.toSet());
            boolean logs = new ItemStack(first).is(ItemTags.LOGS);
            String one = name(first, 1);
            parts.add(any.size() == 1 && count == 1 && one.endsWith("s") && !one.endsWith("ss") ? one : count + " " + (any.size() > 1 && (last.size() == 1 || logs) ? logs ? count == 1 ? "log" : "logs" : last.iterator().next() + (count == 1 || last.iterator().next().endsWith("s") || MASS.contains(last.iterator().next()) ? "" : "s") : name(first, count)));
        });
        return parts.size() == 1 ? parts.getFirst() : String.join(", ", parts.subList(0, parts.size() - 1)) + " and " + parts.getLast();
    }

    private static String things(Order order) {
        Map<Set<Item>, Integer> all = new LinkedHashMap<>();
        for (Thing thing : order.things) all.merge(Set.of(thing.item), thing.count, Integer::sum);
        return list(all).replaceAll("\\b1 ", all.size() == 1 ? "one " : "a ").replaceAll("\\ba (?=[aeiou])", "an ");
    }

    // ---------------------------------------------------------------- doing it

    /** Whether it's a time to be making things, and if so what's next. Says what's short, or goes for it, if that's how it is. */
    public static Task next(HelperEntity body, ServerPlayer player) {
        Member member = body.member();
        if (member.craft == null) own(member, player);
        Order order = member.craft;
        if (order == null || member.job != null && !order.own || Others.chasing(player)) return null;
        if (order.done()) return new Task(null);
        Look look = look(body, order);
        if (look.plan != null && (look.dear.isEmpty() || order.dear)) return new Task(look.plan.steps().getFirst());
        // It isn't as it was when they said they would: something's been taken out, or it's come to more than it looked.
        Map<Set<Item>, Integer> missing = look.plan != null ? Map.of() : look.missing;
        if (!missing.isEmpty() && go(player, member, order, look)) Helpers.say(player, member, "need " + list(missing) + ". getting it");
        else {
            member.craft = null;
            if (!order.own) Helpers.say(player, member, missing.isEmpty() ? "i'd have to use up something good for that, so no" : "can't finish that. i need " + list(missing));
        }
        return null;
    }

    /** Where to do it: the nearest there is, or their own, put down. Null if it can be done anywhere; and them where they stand if there's nowhere for it. */
    public static BlockPos place(HelperEntity body, ServerPlayer player, Task task) {
        Member member = body.member();
        Item needs = task.step.way().cook() > 0 ? Items.FURNACE : task.step.way().table() ? Items.CRAFTING_TABLE : null;
        if (needs == null) return null;
        BlockPos near = near(body, needs);
        if (near != null) return near;
        ServerLevel level = player.level();
        tidy(level.getServer(), member, true);
        BlockPos at = body.blockPosition();
        if (Digs.allowed(level)) for (BlockPos pos : BlockPos.withinManhattan(at, 2)) {
            if (!level.getBlockState(pos).isAir() || !level.getBlockState(pos.below()).isFaceSturdy(level, pos.below(), Direction.UP) || pos.equals(at) || !level.getEntitiesOfClass(Entity.class, new AABB(pos)).isEmpty()) continue;
            if (Digs.one(member, stack -> stack.is(needs) && stack.getComponentsPatch().isEmpty()).isEmpty()) break;
            BlockState state = Block.byItem(needs).defaultBlockState();
            // Where it is goes down before it does.
            member.station = GlobalPos.of(level.dimension(), pos.immutable());
            level.setBlockAndUpdate(pos, state);
            state.getSounds(level).placeSound().ifPresent(sound -> body.playSound(sound.value(), 0.8f, 0.8f));
            return pos.immutable();
        }
        member.craft = null;
        Helpers.say(player, member, "there's nowhere to put a " + name(needs, 1) + " here");
        return at;
    }

    private static BlockPos near(HelperEntity body, Item needs) {
        BlockPos at = body.blockPosition(), best = null;
        for (BlockPos pos : BlockPos.betweenClosed(at.offset(-NEAR, -2, -NEAR), at.offset(NEAR, 2, NEAR))) {
            if (!body.level().getBlockState(pos).is(Block.byItem(needs)) || best != null && best.distSqr(at) <= pos.distSqr(at)) continue;
            var path = pos.closerThan(at, 3) ? null : body.getNavigation().createPath(pos, 1);
            if (pos.closerThan(at, 3) || path != null && path.canReach()) best = pos.immutable();
        }
        return best;
    }

    private static boolean has(HelperEntity body, Item needs) {
        Member member = body.member();
        // Theirs, put down, counts wherever it is: it goes back in the bag before it's put down again.
        if (member.station != null && body.level().dimension().equals(member.station.dimension()) && body.level().getBlockState(member.station.pos()).is(Block.byItem(needs))) return true;
        return member.bag.hasAnyMatching(stack -> stack.is(needs) && stack.getComponentsPatch().isEmpty()) || near(body, needs) != null;
    }

    /** Picks up what they put down. If it isn't there any more, somebody has it, and it isn't theirs. Now, or when nobody would have to load anything for it. */
    static void tidy(MinecraftServer server, Member member, boolean now) {
        if (member.station == null) return;
        ServerLevel level = server.getLevel(member.station.dimension());
        BlockPos pos = member.station.pos();
        if (level != null && !now && !level.isLoaded(pos)) return;
        member.station = null;
        if (level == null) return;
        BlockState state = level.getBlockState(pos);
        if (!state.is(Blocks.CRAFTING_TABLE) && !state.is(Blocks.FURNACE)) return;
        level.destroyBlock(pos, false);       // anything somebody's put in it falls out
        ItemStack rest = member.bag.addItem(new ItemStack(state.getBlock()));
        if (!rest.isEmpty()) Block.popResource(level, pos, rest);
    }

    /** How long a step takes. */
    public static int ticks(Task task) {
        return Math.max(WORK, task.step.way().cook());
    }

    /** It's made: everything out of the bag and everything into it, all at once or not at all. As often as the plan has the same again, unless it's in a furnace. */
    public static void make(HelperEntity body, ServerPlayer player, Task task) {
        Member member = body.member();
        Order order = member.craft;
        Look look = order == null ? null : look(body, order);
        // The bag may have been open meanwhile.
        if (look == null || look.plan == null || !look.plan.steps().contains(task.step)) return;
        int times = task.step.way().cook() > 0 ? 1 : (int) look.plan.steps().stream().filter(task.step::equals).count();
        for (int i = 0; i < times; i++) if (!once(body, player, order, task.step, look.plan)) break;
        member.bag.setChanged();
        body.playSound(task.step.way().cook() > 0 ? SoundEvents.FIRE_EXTINGUISH : SoundEvents.ITEM_PICKUP, 0.3f, 1.2f);
    }

    private static boolean once(HelperEntity body, ServerPlayer player, Order order, Step<Item> step, Plan<Item> plan) {
        Member member = body.member();
        ServerLevel level = player.level();
        List<ItemStack> uses = step.uses().stream().map(ItemStack::new).toList(), out = new ArrayList<>();
        Map<Item, Integer> takes = new HashMap<>();
        step.uses().forEach(item -> takes.merge(item, 1, Integer::sum));
        int heat = order.heat;
        if (step.way().recipe() instanceof SmeltingRecipe smelting) {
            var input = new SingleRecipeInput(uses.getFirst());
            if (!smelting.matches(input, level)) return false;
            out.add(smelting.assemble(input));
            // Coal before wood, and never wood it still needs.
            while (heat < step.way().cook()) {
                Item fuel = plan.left().entrySet().stream().filter(left -> burns(left.getKey()) > 0 && left.getValue() > takes.getOrDefault(left.getKey(), 0)).map(Map.Entry::getKey).max(Comparator.comparingInt(Crafts::burns).thenComparing(Crafts::id)).orElse(null);
                if (fuel == null) return false;
                takes.merge(fuel, 1, Integer::sum);
                heat += burns(fuel);
            }
            heat -= step.way().cook();
        } else {
            CraftingRecipe recipe = (CraftingRecipe) step.way().recipe();
            CraftingInput input = input(recipe, uses);
            if (!recipe.matches(input, level)) return false;
            out.add(recipe.assemble(input));
            recipe.getRemainingItems(input).stream().filter(stack -> !stack.isEmpty()).forEach(out::add);
        }
        for (var take : takes.entrySet()) if (count(member, take.getKey()) < take.getValue()) return false;
        takes.forEach((item, count) -> remove(member, item, count));
        order.heat = heat;
        if (step.goal() == 0) order.made += step.way().count();
        for (ItemStack stack : out) {
            boolean goal = step.goal() == 0 && stack == out.getFirst();
            ItemStack rest = member.bag.addItem(stack);
            if (rest.isEmpty()) continue;
            // No room, so it's yours now rather than later.
            if (goal && !order.own) {
                order.made -= rest.getCount();
                order.things.set(0, new Thing(order.things.getFirst().item, Math.max(order.made, order.things.getFirst().count - rest.getCount())));
                Helpers.say(player, member, "my bag's full, so here");
            }
            player.getInventory().placeItemBackInInventory(rest, Prediction.SERVER_ONLY);
        }
        return true;
    }

    private static int count(Member member, Item item) {
        return member.bag.getItems().stream().filter(stack -> stack.is(item) && stack.getComponentsPatch().isEmpty()).mapToInt(ItemStack::getCount).sum();
    }

    private static ItemStack remove(Member member, Item item, int count) {
        int left = count;
        for (int i = 0; i < member.bag.getContainerSize() && left > 0; i++) {
            ItemStack stack = member.bag.getItem(i);
            if (stack.is(item) && stack.getComponentsPatch().isEmpty()) left -= member.bag.removeItem(i, left).getCount();
        }
        return new ItemStack(item, count - left);
    }

    /** Close enough to hand it over. */
    public static void hand(HelperEntity body, ServerPlayer player) {
        Member member = body.member();
        Order order = member.craft;
        if (order == null || !order.done()) return;
        Item item = order.things.removeFirst().item;
        int made = order.made;
        order.made = 0;
        if (order.things.isEmpty()) member.craft = null;
        if (order.own) {
            Helpers.say(player, member, "made myself a new " + name(item, 1));
            return;
        }
        if (made == 0) return;       // it's all been handed over already
        int count = 0;
        // More than a stack goes over a stack at a time.
        for (int most = new ItemStack(item).getMaxStackSize(); made > 0; made -= most) {
            ItemStack stack = remove(member, item, Math.min(most, made));
            count += stack.getCount();
            if (!stack.isEmpty()) player.getInventory().placeItemBackInInventory(stack, Prediction.SERVER_ONLY);
        }
        body.playSound(SoundEvents.ITEM_PICKUP, 0.3f, 1);
        // The one that isn't who they say hands over the right thing and calls it something else.
        String name = Helpers.lies(player, member) ? Talk.pick(player, List.of("shovel", "bowl", "lead", "candle", "bell").stream().filter(wrong -> !id(item).contains(wrong)).toList()) + (count > 1 ? "s" : "") : name(item, count);
        Helpers.say(player, member, count == 0 ? "huh. somebody's had it already" : count == 1 ? "here. one " + name : "here. " + count + " " + name);
    }

    // ---------------------------------------------------------------- their own tools

    /** Digging has nearly done for one of theirs, or quite. */
    static void worn(Member member, Item tool) {
        member.worn = id(tool).replaceAll(".*_", "");
    }

    /** Starts on another of what's worn out, if there's plain stuff for it. */
    private static void own(Member member, ServerPlayer player) {
        if (member.worn == null || member.body.tickCount < member.tryAt) return;
        member.tryAt = member.body.tickCount + 100;
        if (another(member, member.worn, stack -> true)) member.worn = null;
    }

    /** True if they've a good one, or are making one. */
    static boolean another(Member member, String kind, Predicate<ItemStack> good) {
        for (ItemStack stack : member.bag.getItems()) if (id(stack.getItem()).endsWith("_" + kind) && good.test(stack) && stack.getMaxDamage() - stack.getDamageValue() > Digs.THIN) return true;
        for (String material : List.of("stone", "iron", "wooden")) {
            Item item = item(material + "_" + kind);
            if (item == Items.AIR || !good.test(new ItemStack(item))) continue;
            Order order = new Order(List.of(new Thing(item, 1)), true);
            Look look = look(member.body, order);
            if (look.plan == null || !look.dear.isEmpty()) continue;
            member.craft = order;
            return true;
        }
        return false;
    }
}
