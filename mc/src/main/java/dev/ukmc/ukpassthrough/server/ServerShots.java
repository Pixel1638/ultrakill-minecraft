package dev.ukmc.ukpassthrough.server;

import com.google.gson.JsonObject;
import net.minecraft.server.level.ServerPlayer;

public final class ServerShots {
	private static final double RANGE = 128.0;

	private ServerShots() {
	}

	static void onShots(final ServerPlayer player, final JsonObject m) {
		JsonObject out = null;
		for (ServerPlayer to : player.level().getServer().getPlayerList().getPlayers()) {
			if (to == player || to.level() != player.level() || to.distanceToSqr(player) > RANGE * RANGE || !ServerLink.modded(to)) {
				continue;
			}

			if (out == null) {
				out = m.deepCopy();
				out.addProperty("o", player.getName().getString());
				out.addProperty("f", player.getId());
			}

			ServerLink.send(to, out);
		}
	}
}
