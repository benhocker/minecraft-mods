package net.benhocker.mimic.haunt;

import net.minecraft.server.level.ServerPlayer;

/** What the mimic armor shows. Filled in with the armor. */
public final class Marks {
	private Marks() {
	}

	public static boolean seesFakeChat(ServerPlayer player) {
		return false;
	}

	public static void fakeSound(ServerPlayer player, double x, double y, double z) {
	}
}
