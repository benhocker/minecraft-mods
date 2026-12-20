package net.benhocker.mimic.client;

import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.ClientMannequin;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.player.PlayerSkin;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;

/**
 * A client-only mannequin that's never added to the level. The double is drawn as this, wearing
 * the copied player's skin, so it looks exactly like them (wide or slim arms included).
 */
public class DoubleStandIn extends ClientMannequin {
	@Nullable UUID copies;

	public DoubleStandIn(Level level) {
		super(level, Minecraft.getInstance().playerSkinRenderCache());
	}

	@Override
	public PlayerSkin getSkin() {
		if (this.copies == null) {
			return DefaultPlayerSkin.getDefaultSkin();
		}
		Player player = this.level().getPlayerByUUID(this.copies);
		if (player instanceof AbstractClientPlayer clientPlayer) {
			return clientPlayer.getSkin();
		}
		ClientPacketListener connection = Minecraft.getInstance().getConnection();
		PlayerInfo info = connection == null ? null : connection.getPlayerInfo(this.copies);
		return info != null ? info.getSkin() : DefaultPlayerSkin.get(this.copies);
	}

	@Override
	public @Nullable Component belowNameDisplay() {
		return null;
	}

	@Override
	public boolean shouldShowName() {
		return false;
	}
}
