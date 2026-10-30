package dev.ukmc.ukpassthrough.client;

import com.google.gson.JsonObject;
import dev.ukmc.ukpassthrough.UKPassthrough;
import dev.ukmc.ukpassthrough.server.ServerBlockBreaks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * ULTRAKILL's ways of breaking Minecraft's blocks besides explosions (round 23; uk/src/BlockBreaks.cs on the other side), the client's
 * side: V1's ground slam ({"t":"slam","p":[V1's feet],"h":blocks it fell while slamming}) and what shatters ULTRAKILL's own glass
 * ({"t":"shatter","p":[a point just inside the block hit]}: beams, cannonballs, the drill) go to the server with this player's settings
 * (the slam's height and size, whether glass shatters), which breaks and cracks the blocks (server.ServerBlockBreaks, round 34). Either
 * can be switched off in the settings (round 25: "Slams Break Blocks", "Glass Shatters"): then nothing is sent.
 */
final class BlockBreaks {
	/** A slam from this many blocks up breaks soft blocks at once (the user's choice; the balance settings can change it). */
	static final double HIGH_SLAM = 20.0;

	private BlockBreaks() {
	}

	/** Glass (blocks and panes, stained and tinted) and ice, whatever the settings (the blocks' trait for ULTRAKILL). */
	static boolean glass(final BlockState state) {
		return ServerBlockBreaks.glass(state);
	}

	/** From the link thread. */
	static void onSlam(final JsonObject m) {
		if (m.getAsJsonArray("p") == null) {
			return;
		}

		ModSettings.Values v = ModSettings.get();
		if (!v.slamBreaks) {
			UKPassthrough.LOG.debug("V1's slam landed: the settings say slams break nothing");
			return;
		}

		JsonObject out = m.deepCopy();
		out.addProperty("high", v.slamHeight);
		out.addProperty("size", v.slamSize);
		out.addProperty("glass", v.glassShatters);
		ServerLink.send(out);
	}

	/** From the link thread. */
	static void onShatter(final JsonObject m) {
		if (m.getAsJsonArray("p") == null || !ModSettings.get().glassShatters) {
			return;
		}

		ServerLink.send(m);
	}
}
