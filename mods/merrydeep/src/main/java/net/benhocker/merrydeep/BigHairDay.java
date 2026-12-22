package net.benhocker.merrydeep;

import net.benhocker.merrydeep.entity.PuppetEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.Vec3;

/**
 * Coco Plume's errand: three wigs have blown off round town, for three customers under the dryers.
 * The customers are only stuffing. While you fetch the last wig, the last customer leaves her chair
 * and follows, moving only when you aren't looking, and she's the one it's for.
 */
final class BigHairDay {
    private static final Mission M = Mission.BIG_HAIR_DAY;
    private static final String[] NAMES = {"Lighthouse", "Spill", "Wedding Cake"};

    static final String[] INTRO = {
            "Sweetie! Sit! No, don't sit, they're all taken. I'm Coco Plume, I do hair, and I have not stopped talking since the premiere.",
            "Three ladies under the dryers, three wigs, and one little gust from the wind machine. Gone! All over town!",
            "Bring me the Lighthouse first. It's by the post office. You can't miss it, it's a lighthouse.",
    };
    private static final String[][] BUSY = {
            {"The Lighthouse, sweetie. On a post by the Kettle house. It still blinks, bless it.", "Don't mind the ladies. They're listening. They're such good listeners."},
            {"That's it! On the lady on the left. Just press. She won't mind."},
            {"Now the Spill. It's up past the Lampshade. It's meant to look like that.", "Between you and me? Her on the left hasn't tipped since episode twelve."},
            {"The Spill! For the lady in the middle. Mind the drips."},
            {"Oh, them? Stuffing. Always have been. You do talk to them all day though, don't you? The Wedding Cake's right down by the wall, sweetie.",
                    "You didn't think there was somebody IN there? Sweetie. The Wedding Cake. By the wall."},
            {"That chair? She's just popped out. She's right behind you, sweetie."},
    };
    static final String[] FINISHED = {
            "There! Three heads, three wigs. Don't they look alive?",
            "Here, take my good scissors. They go through scenery like anything. And this was in her stuffing. It hums!",
            "She does like you. She's never got up for anybody else.",
    };
    static final String[] AFTER = {
            "I was just saying to the ladies! And the ladies were just saying.",
            "She keeps looking at the door, sweetie. I turned her chair round. It turned back.",
            "Who's doing MY hair? Nobody, sweetie. Nobody's ever asked.",
    };

    private BigHairDay() {}

    static String[] busy(int step) {
        return BUSY[Math.min(step, BUSY.length - 1)];
    }

    static void tick(ServerLevel level) {
        Progress p = Missions.progress(level);
        boolean active = p.isActive(M);
        int step = p.step(M), wig = step / 2;
        boolean carrying = active && step % 2 == 1;
        long time = level.getGameTime();

        if (carrying && step == 5) follow(level);
        if (time % 10 != 0) return;

        if (carrying && step < M.size && level.players().stream().noneMatch(player -> Missions.has(player, Merrydeep.WIG_ITEMS.get(wig)))) {
            // Dropped, or carried off out of Merrydeep: it's back on its post.
            Missions.step(level, M, step - 1);
            return;
        }
        for (int i = 0; i < 3; i++) {
            BlockPos at = Backlot.WIGS[i];
            Block want = active && step == i * 2 ? Merrydeep.WIGS.get(i) : Town.WATER;
            if (level.isLoaded(at) && !level.getBlockState(at).is(want)) level.setBlock(at, want.defaultBlockState(), Town.FLAGS);
            for (ServerPlayer player : level.players()) {
                if (!(carrying && i == wig) && Missions.has(player, Merrydeep.WIG_ITEMS.get(i))) take(player, i);
            }
        }
        for (PuppetEntity customer : Missions.puppets(level, Merrydeep.CUSTOMER)) {
            int i = customer.getVariant();
            customer.setMood((step > i * 2 + 1 || p.isDone(M) ? PuppetEntity.WIG : 0) | (step >= 4 || p.isDone(M) ? PuppetEntity.EMPTY : 0));
            Vec3 chair = Backlot.CHAIRS[i];
            boolean out = active && step == 5 && i == 2;
            if (!out && customer.position().distanceToSqr(chair) > 0.1 && !(p.active().isEmpty() && Missions.watched(level, customer))) seat(customer);
        }
        if (!active) return;
        for (ServerPlayer player : level.players()) {
            if (!carrying && wig < 3) {
                BlockPos at = Backlot.WIGS[wig];
                Missions.guide(player, at.getX() + 0.5, at.getY() + 1.2, at.getZ() + 0.5,
                        "The " + NAMES[wig] + " wig, " + Missions.blocks(player, at.getX(), at.getZ()) + " blocks. Right-click it.");
            } else if (step == 5) {
                Missions.hint(player, "One customer left. She isn't in her chair.");
            } else if (carrying) {
                Vec3 chair = Backlot.CHAIRS[wig];
                Missions.guide(player, 36.5, Town.FLOOR + 3, -5.5, "The " + NAMES[wig] + ", for the lady " + (wig == 0 ? "on the left" : "in the middle")
                        + " at Coco's, " + Missions.blocks(player, chair.x, chair.z) + " blocks.");
            }
        }
    }

    static void pickUp(ServerPlayer player, int wig) {
        ServerLevel level = player.level();
        Progress p = Missions.progress(level);
        if (!p.isActive(M) || p.step(M) != wig * 2) return;
        level.setBlock(Backlot.WIGS[wig], Town.WATER.defaultBlockState(), Town.FLAGS);
        Show.give(player, new ItemStack(Merrydeep.WIG_ITEMS.get(wig)));
        Missions.step(level, M, wig * 2 + 1);
        level.playSound(null, Backlot.WIGS[wig], SoundEvents.ARMOR_EQUIP_LEATHER.value(), SoundSource.PLAYERS, 1f, 1.2f);
        if (wig == 2) Missions.narrate(level, "Up the street, a chair creaks.");
    }

    /** Right-clicking a customer: on goes the wig, if it's hers. */
    static void fit(ServerPlayer player, PuppetEntity customer) {
        ServerLevel level = player.level();
        Progress p = Missions.progress(level);
        int wig = p.step(M) / 2;
        if (!p.isActive(M) || p.step(M) % 2 == 0 || !Missions.has(player, Merrydeep.WIG_ITEMS.get(wig))) {
            Missions.hint(player, p.step(M) >= 4 || p.isDone(M) ? "Your fingers go straight in. Stuffing." : "She doesn't say anything. She's very warm.");
            return;
        }
        if (customer.getVariant() != wig) {
            Missions.hint(player, "Not hers. She doesn't mind, but it's not hers.");
            return;
        }
        take(player, wig);
        Missions.step(level, M, wig * 2 + 2);
        level.playSound(null, customer.blockPosition(), SoundEvents.ARMOR_EQUIP_LEATHER.value(), SoundSource.NEUTRAL, 1f, 0.8f);
        Scares.joke(player);
        if (wig == 0) Missions.say(player, M, "Gorgeous! Look at her! She's speechless! The Spill next, sweetie, up past the Lampshade.");
        if (wig == 1) {
            Missions.narrate(level, "Her head sinks in under the wig. There's no skull. There's no anything.");
            Missions.say(player, M, "Lovely. The Wedding Cake's down by the wall. Take your time! We're not going anywhere. Are we, ladies?");
        }
        if (wig == 2) {
            seat(customer);
            Missions.narrate(level, "She holds still for it. Then you blink, and she's back in her chair.");
            Missions.hint(player, "That's all three. Go and tell Coco.");
        }
    }

    /** The last customer, on her way over. Only while nobody can see her. */
    private static void follow(ServerLevel level) {
        for (PuppetEntity customer : Missions.puppets(level, Merrydeep.CUSTOMER)) {
            if (customer.getVariant() != 2) continue;
            ServerPlayer player = Missions.nearest(level, customer);
            if (player == null || Town.inPostOffice(player) || Missions.watched(level, customer)) return;
            boolean seated = customer.position().distanceToSqr(Backlot.CHAIRS[2]) < 0.1;
            double x = seated ? 36.5 : customer.getX(), z = seated ? -6 : customer.getZ();
            double dx = player.getX() - x, dz = player.getZ() - z, distance = Math.hypot(dx, dz);
            // Faster than you walk, so she's always caught up by the time you turn round.
            double go = Creep.step(distance, 0.3, 2, 0) / Math.max(distance, 0.01);
            customer.setNoGravity(true);
            customer.noPhysics = true;
            customer.pose(x + dx * go, Town.FLOOR + 1, z + dz * go, Missions.yaw(dx, dz));
            if (go > 0 && level.getGameTime() % 30 == 0) {
                Scares.hear(player, Merrydeep.FELT_DRAG, SoundSource.NEUTRAL, customer.position(), 0.7f, 1.3f);
            }
        }
    }

    private static void seat(PuppetEntity customer) {
        Vec3 chair = Backlot.CHAIRS[customer.getVariant()];
        customer.noPhysics = false;
        customer.setNoGravity(false);
        customer.pose(chair.x, chair.y, chair.z, 0f);
    }

    static void putAway(ServerLevel level) {
        for (BlockPos p : Backlot.WIGS) level.setBlock(p, Town.WATER.defaultBlockState(), Town.FLAGS);
        level.players().forEach(BigHairDay::takeWigs);
        Missions.puppets(level, Merrydeep.CUSTOMER).forEach(BigHairDay::seat);
        int step = Missions.progress(level).step(M);
        if (step % 2 == 1) Missions.step(level, M, step - 1);
    }

    static void takeWigs(ServerPlayer player) {
        for (int i = 0; i < 3; i++) take(player, i);
    }

    private static void take(ServerPlayer player, int wig) {
        player.getInventory().clearOrCountMatchingItems(stack -> stack.is(Merrydeep.WIG_ITEMS.get(wig)), false, -1, player.inventoryMenu.getCraftSlots());
        if (player.containerMenu.getCarried().is(Merrydeep.WIG_ITEMS.get(wig))) player.containerMenu.setCarried(ItemStack.EMPTY);
    }
}
