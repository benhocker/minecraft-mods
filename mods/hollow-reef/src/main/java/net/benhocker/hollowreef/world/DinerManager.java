package net.benhocker.hollowreef.world;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import net.benhocker.hollowreef.entity.DinerCustomerEntity;
import net.benhocker.hollowreef.entity.ModEntities;
import net.benhocker.hollowreef.item.HollowShellItem;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;

/** Sends a new customer into the diner every so often while a player is nearby. */
public final class DinerManager {
    private static final int MAX_CUSTOMERS = 3;
    private static final int[] SEAT_X = {3, 6, 10, 13};
    private static final int SEAT_DZ = 9;

    private DinerManager() {}

    public static void register() {
        ServerTickEvents.END_LEVEL_TICK.register(world -> {
            if (!world.dimension().equals(HollowShellItem.REEF)) return;
            if (world.getGameTime() % 300 != 0 || !net.benhocker.hollowreef.HollowSwitch.enabled()) return;
            trySpawn(world);
        });
    }

    private static void trySpawn(ServerLevel world) {
        int cx = StructureBuilder.DINER_X + 8;
        int cz = StructureBuilder.DINER_Z + 5;
        if (!world.hasChunk(cx >> 4, cz >> 4)) return;

        boolean playerNear = false;
        for (ServerPlayer p : world.players()) {
            double dx = p.getX() - cx, dz = p.getZ() - cz;
            if (dx * dx + dz * dz < 40 * 40) {
                playerNear = true;
                break;
            }
        }
        if (!playerNear) return;

        int floor = StructureBuilder.dinerFloorY(world);
        if (floor == Integer.MIN_VALUE) return;

        AABB area = new AABB(cx - 16, floor - 2, cz - 12, cx + 16, floor + 8, cz + 12);
        List<DinerCustomerEntity> current = world.getEntitiesOfClass(DinerCustomerEntity.class, area, e -> true);
        if (current.size() >= MAX_CUSTOMERS) return;

        Set<BlockPos> taken = new HashSet<>();
        for (DinerCustomerEntity c : current) taken.add(c.getSeat());
        List<BlockPos> free = new ArrayList<>();
        for (int sx : SEAT_X) {
            BlockPos seat = new BlockPos(StructureBuilder.DINER_X + sx, floor + 1, StructureBuilder.DINER_Z + SEAT_DZ);
            if (!taken.contains(seat)) free.add(seat);
        }
        if (free.isEmpty()) return;

        BlockPos seat = free.get(world.getRandom().nextInt(free.size()));
        BlockPos door = new BlockPos(StructureBuilder.DINER_X + 8, floor + 1, StructureBuilder.DINER_Z + 9);

        DinerCustomerEntity customer = ModEntities.DINER_CUSTOMER.create(world, EntitySpawnReason.EVENT);
        if (customer == null) return;
        int order = world.getRandom().nextInt(10) < 7
                ? DinerCustomerEntity.ORDER_BURGER : DinerCustomerEntity.ORDER_PATTY;
        customer.snapTo(door.getX() + 0.5, door.getY(), door.getZ() + 0.5, 0f, 0f);
        customer.init(order, world.getRandom().nextInt(3), seat, door);
        world.addFreshEntity(customer);
    }
}
