package dev.ukmc.ukpassthrough.client;

import com.google.gson.JsonObject;
import dev.ukmc.ukpassthrough.UKPassthrough;
import net.minecraft.client.Minecraft;

/**
 * V1's deaths and comebacks, the client's side (server.ServerRespawn has the server's, round 34):
 * <ul>
 * <li>{"t":"died"} from ULTRAKILL: V1 died (round 29): the server drops the player's items where it fell, as a death does, and until V1
 * comes back the player picks nothing up ({@link #dead}, which goes to the server with the client's state).</li>
 * <li>{"t":"respawn"} from ULTRAKILL: V1 came back: the server puts the player where Minecraft itself would respawn it, and its answer
 * ({"t":"respawned","p":[x, y, z],"r":[yaw, pitch]}) is where ULTRAKILL puts V1, once the ground there has arrived. Steve never dies
 * himself: V1 takes his damage.</li>
 * <li>{"t":"void"} from the server: the player fell out of the world while V1 drives (round 33), and V1 dies there as Steve would.</li>
 * </ul>
 */
final class Respawn {
	/** V1 lies dead in ULTRAKILL (round 29; from its death until it comes back). Link thread writes, the client thread reads. */
	static volatile boolean dead;
	/** When V1 was last told it fell out of the world (System.nanoTime; the void hurts every tick it's down there). */
	private static long voidSentAt;

	private Respawn() {
	}

	/** From the server: the player is in the void under the world while V1 drives: V1 dies there, at most once a second. */
	static void fellOutOfWorld() {
		long now = System.nanoTime();
		if (now - voidSentAt < 1_000_000_000L || dead) {
			return;
		}

		voidSentAt = now;
		UkLink.get().send(UkLink.type("void"));
		UKPassthrough.LOG.info("the player fell out of the world: V1 dies, as Steve would");
	}

	/** From the link thread. */
	static void onRespawn(final JsonObject m) {
		dead = false;
		// Steve stops following V1's last pose where it died (V1 waits in ULTRAKILL until it's put at the new spot)
		Minecraft.getInstance().execute(V1State::clear);
		ServerLink.send(UkLink.type("respawn"));
	}

	/**
	 * From the link thread: {"t":"died"}, V1 died in ULTRAKILL (round 29, the user's request: "When v1 dies, you should drop all of your
	 * minecraft items like in minecraft"). Experience is kept (the user's choice).
	 */
	static void onDied(final JsonObject m) {
		// until V1 comes back, Steve (standing where it fell) picks none of it up again
		dead = true;
		ServerLink.send(UkLink.type("died"));
	}
}
