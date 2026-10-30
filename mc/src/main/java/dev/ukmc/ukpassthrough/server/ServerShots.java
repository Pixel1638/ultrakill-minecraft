package dev.ukmc.ukpassthrough.server;

import com.google.gson.JsonObject;
import net.minecraft.server.level.ServerPlayer;

/**
 * V1's shots and explosions for the other players (round 35c). Each player's ULTRAKILL says what flies and goes off in it while others are
 * on ({"t":"fx","n":[projectiles],"x":[ones that went],"b":[beams],"e":[explosions]}, at most 20 times a second, through that player's
 * client: its V1's and its enemies' alike), and it goes straight on to every other player with the mod near that one, with who sent it
 * ("o" the name, "f" the entity id), whose ULTRAKILL draws harmless copies of them. The damage was all done in the sender's ULTRAKILL,
 * through the mod's other messages. Server thread.
 */
public final class ServerShots {
	/** The others this far off (blocks) see them: as other players' V1s and enemies (Puppets, ServerUkEnemies). */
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
				out.addProperty("o", player.getPlainTextName());
				out.addProperty("f", player.getId());
			}

			ServerLink.send(to, out);
		}
	}
}
