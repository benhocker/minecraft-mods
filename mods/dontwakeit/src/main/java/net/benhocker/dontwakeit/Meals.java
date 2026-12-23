package net.benhocker.dontwakeit;

import java.util.Set;

import net.benhocker.dontwakeit.HelpState.Member;
import net.benhocker.dontwakeit.entity.HelperEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.SwingAnimation;
import net.minecraft.world.item.component.Consumable;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.SweetBerryBushBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * They look after themselves: out of their own bag first, then berries, what's lying about, and wild animals, cooked if there's a
 * fire. Never out of a chest, a farm or a pen, and never an animal that's anybody's. Going hungry only makes them a bit slow.
 */
public final class Meals {
    /** Out of 20: when they'd eat if they had something, and when they go and look. */
    public static final float PECKISH = 14, HUNGRY = 10;
    /** Ticks a point of it lasts. */
    private static final float LASTS = 1200;
    private static final Set<EntityType<?>> GAME = Set.of(EntityTypes.COW, EntityTypes.PIG, EntityTypes.SHEEP, EntityTypes.CHICKEN, EntityTypes.RABBIT);

    /** Something to go and get: a thing on the ground, an animal, or a bush. One of them. */
    public record Find(ItemEntity item, LivingEntity animal, BlockPos bush) {
        public boolean there(Level level) {
            return item != null ? item.isAlive() : animal != null ? animal.isAlive() : ripe(level.getBlockState(bush));
        }

        public Vec3 at() {
            return item != null ? item.position() : animal != null ? animal.position() : Vec3.atBottomCenterOf(bush);
        }
    }

    private Meals() {}

    /** Food with nothing wrong with it and nothing special about it. Raw chicken and golden apples both stay in the bag. */
    static boolean plain(ItemStack stack) {
        Consumable eaten = stack.get(DataComponents.CONSUMABLE);
        return stack.has(DataComponents.FOOD) && !stack.has(DataComponents.USE_REMAINDER) && (eaten == null || eaten.onConsumeEffects().isEmpty());
    }

    /** What they'd have next, or nothing. */
    public static ItemStack best(Member member) {
        ItemStack best = ItemStack.EMPTY;
        for (ItemStack stack : member.bag.getItems()) if (!stack.isEmpty() && plain(stack) && (best.isEmpty() || worth(stack) > worth(best))) best = stack;
        return best;
    }

    private static int worth(ItemStack stack) {
        FoodProperties food = stack.get(DataComponents.FOOD);
        return food == null ? 0 : food.nutrition();
    }

    /** One of whatever's best, gone. */
    public static void eat(HelperEntity body) {
        Member member = body.member();
        ItemStack best = best(member);
        if (best.isEmpty()) return;
        int worth = worth(best);
        best.shrink(1);
        member.bag.setChanged();
        member.food = Math.min(20, member.food + worth);
        member.hinted = false;
        body.heal(worth / 2f);
        body.playSound(SoundEvents.PLAYER_BURP, 0.3f, 1);
    }

    /** Getting hungry, slowly, and cooking what's raw if they're by a fire. */
    public static void tick(HelperEntity body, ServerLevel level) {
        Member member = body.member();
        member.food = Math.max(0, member.food - 1 / LASTS);
        if (!body.angry()) {
            double speed = member.food <= 0 ? 0.29 : 0.33;
            var attribute = body.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED);
            if (attribute.getBaseValue() != speed) attribute.setBaseValue(speed);
        }
        if (body.tickCount % 60 == 0) cook(body, level);
    }

    private static void cook(HelperEntity body, ServerLevel level) {
        Member member = body.member();
        for (ItemStack raw : member.bag.getItems()) {
            if (raw.isEmpty() || !raw.has(DataComponents.FOOD)) continue;
            var input = new SingleRecipeInput(raw);
            var recipe = level.recipeAccess().getRecipeFor(RecipeType.CAMPFIRE_COOKING, input, level);
            if (recipe.isEmpty()) continue;
            if (!fire(body, level)) return;
            ItemStack cooked = recipe.get().value().assemble(input);
            if (!member.bag.canAddItem(cooked)) return;
            raw.shrink(1);
            member.bag.addItem(cooked);
            body.playSound(SoundEvents.FIRE_EXTINGUISH, 0.2f, 1.6f);
            return;
        }
    }

    /** A campfire that's lit will do. An oven needs fuel, and that's out of their bag; what's inside it is never touched. */
    private static boolean fire(HelperEntity body, ServerLevel level) {
        BlockPos at = body.blockPosition();
        boolean oven = false;
        for (BlockPos pos : BlockPos.betweenClosed(at.offset(-6, -2, -6), at.offset(6, 2, 6))) {
            BlockState state = level.getBlockState(pos);
            if (state.is(BlockTags.CAMPFIRES) && state.getValue(CampfireBlock.LIT)) return true;
            oven |= state.is(Blocks.FURNACE) || state.is(Blocks.SMOKER);
        }
        return oven && !Digs.one(body.member(), s -> s.is(ItemTags.COALS)).isEmpty();
    }

    // ---------------------------------------------------------------- finding it

    private static boolean ripe(BlockState state) {
        return state.is(Blocks.SWEET_BERRY_BUSH) && state.getValue(SweetBerryBushBlock.AGE) >= 2;
    }

    public static Find look(HelperEntity body, ServerPlayer player) {
        ServerLevel level = player.level();
        Member member = body.member();
        // Dropped by nobody, and either from what they caught themselves or nowhere near you.
        for (ItemEntity item : level.getEntitiesOfClass(ItemEntity.class, body.getBoundingBox().inflate(12, 5, 12), i -> i.isAlive() && i.getOwner() == null && i.getItem().has(DataComponents.FOOD))) {
            if ((member.kill != null && item.position().closerThan(member.kill, 5) || item.distanceTo(player) > 10 && !Digs.somebodys(level, item.blockPosition(), player, 6)) && member.bag.canAddItem(item.getItem())) return new Find(item, null, null);
        }
        if (!best(member).isEmpty()) return null;
        BlockPos at = body.blockPosition();
        if (Digs.allowed(level)) for (BlockPos pos : BlockPos.betweenClosed(at.offset(-12, -3, -12), at.offset(12, 3, 12))) {
            if (ripe(level.getBlockState(pos)) && !Digs.placedByHand(level, pos) && !Digs.somebodys(level, pos, player, 8)) return new Find(null, null, pos.immutable());
        }
        for (Animal animal : level.getEntitiesOfClass(Animal.class, body.getBoundingBox().inflate(20, 6, 20), a -> wild(level, a, player))) {
            var path = body.getNavigation().createPath(animal, 1);
            if (path != null && path.canReach()) return new Find(null, animal, null);
        }
        return null;
    }

    /** Nobody's: not named, tied up, ridden, being bred or fenced in, not young, and not near where anybody lives. */
    static boolean wild(ServerLevel level, Animal animal, ServerPlayer player) {
        return GAME.contains(animal.getType()) && animal.isAlive() && !animal.isBaby() && !animal.hasCustomName() && !animal.isLeashed() && !animal.isInLove() && !animal.isVehicle() && !animal.isPassenger()
                && !Digs.somebodys(level, animal.blockPosition(), player, 9);
    }

    /** Close enough to have it. True when that's that. */
    public static boolean get(HelperEntity body, Find find) {
        ServerLevel level = (ServerLevel) body.level();
        Member member = body.member();
        if (find.item != null) {
            ItemStack rest = member.bag.addItem(find.item.getItem().copy());
            if (rest.isEmpty()) find.item.discard();
            else find.item.setItem(rest);
            body.playSound(SoundEvents.ITEM_PICKUP, 0.3f, 1.5f);
            return true;
        }
        body.swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT);
        if (find.animal != null) {
            body.doHurtTarget(level, find.animal);
            member.kill = find.animal.position();
            return !find.animal.isAlive();
        }
        level.setBlockAndUpdate(find.bush, level.getBlockState(find.bush).setValue(SweetBerryBushBlock.AGE, 1));
        member.bag.addItem(new ItemStack(Items.SWEET_BERRIES, 2));
        body.playSound(SoundEvents.SWEET_BERRY_BUSH_PICK_BERRIES, 1, 1);
        return true;
    }

    /** Nothing about. Mentioned once, and not again until they've had something. */
    public static void none(ServerPlayer player, Member member) {
        if (member.hinted || member.food > 4) return;
        member.hinted = true;
        Helpers.say(player, member, "getting kind of hungry. i'll find something, don't worry about it");
    }
}
