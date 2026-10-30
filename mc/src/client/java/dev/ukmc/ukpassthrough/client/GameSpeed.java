package dev.ukmc.ukpassthrough.client;

import com.google.gson.JsonObject;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;

/**
 * ULTRAKILL's game speed assist on Minecraft's world (round 25b, the user's request that ULTRAKILL's assist options work in
 * Minecraft). With major assists on, ULTRAKILL slows its own time, and so V1; it says how much ({"t":"speed","s":share},
 * uk/src/Assists.cs), and while V1 plays Minecraft's world ticks that much slower too: the server's tick rate, as /tick rate sets it
 * ({"t":"rate","r":ticks a second, 0 for normal}; the client follows the server's rate). Only while this player is alone on the server
 * (round 34: server.ServerTime); with others on, the world goes at its own speed. Back to 20 a second when V1 mode is off, ULTRAKILL
 * goes, or the assist is off, unless something else (the player's own /tick rate) changed the rate meanwhile. Client thread.
 */
final class GameSpeed {
	private static final float NORMAL = 20.0F;

	/** ULTRAKILL's game speed as it last said (link thread). */
	private static volatile float ultrakill = 1.0F;
	/** The tick rate asked of the current server, or 0 if none. */
	private static float applied;
	private static ClientPacketListener appliedOn;

	private GameSpeed() {
	}

	/** From the link thread. */
	static void onSpeed(final JsonObject m) {
		ultrakill = Math.clamp(m.get("s").getAsFloat(), 0.1F, 2.0F);
	}

	/** Every client tick. */
	static void tick(final Minecraft minecraft) {
		ClientPacketListener connection = minecraft.getConnection();
		if (connection != appliedOn) {
			// a new world: its tick rate is its own
			appliedOn = connection;
			applied = 0.0F;
		}

		if (connection == null) {
			return;
		}

		float speed = Control.driving() ? ultrakill : 1.0F;
		float wanted = speed == 1.0F ? 0.0F : NORMAL * speed;
		if (wanted == applied) {
			return;
		}

		applied = wanted;
		JsonObject m = UkLink.type("rate");
		m.addProperty("r", wanted);
		ServerLink.send(m);
	}
}
