package dev.ukmc.ukpassthrough.server;

import com.google.gson.JsonObject;
import dev.ukmc.ukpassthrough.UKPassthrough;
import java.util.UUID;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.ServerTickRateManager;
import net.minecraft.server.level.ServerPlayer;

/**
 * V1's time on the world's time, on the server (round 34: the server's half of the client's HitStops and GameSpeed). ULTRAKILL's impact
 * frames ({"t":"freeze","on":bool}, round 33) freeze the world as /tick freeze does, and its game speed assist ({"t":"rate","r":ticks a
 * second, 0 for normal}, round 25b) slows it as /tick rate does, but only while that player is the only one on the server: with others
 * on, one player's parry mustn't stop everyone's world (that player's own client still freezes what it shows). A freeze or rate set here
 * is let go when someone else joins, when the player leaves, and a freeze after {@link #LONGEST_FREEZE_NANOS} whatever happens. A freeze
 * or rate someone set with /tick is left alone. Server thread.
 */
public final class ServerTime {
	/** No freeze from here lasts longer than this, whatever the client says (the client's own limit is 1 s). */
	private static final long LONGEST_FREEZE_NANOS = 1_500_000_000L;
	private static final float NORMAL = 20.0F;

	/** Who froze the world (null: nobody here), and since when (System.nanoTime). */
	private static UUID frozenBy;
	private static long frozenAt;
	/** Who changed the tick rate (null: nobody here), and to what. */
	private static UUID rateBy;
	private static float rateSet;

	private ServerTime() {
	}

	public static void register() {
		ServerTickEvents.END_SERVER_TICK.register(ServerTime::tick);
	}

	static void onFreeze(final ServerPlayer player, final JsonObject m) {
		ServerTickRateManager rate = player.level().getServer().tickRateManager();
		if (ServerHits.flag(m, "on")) {
			if (frozenBy == null && !rate.isFrozen() && ServerLink.alone(player)) {
				rate.setFrozen(true);
				frozenBy = player.getUUID();
				frozenAt = System.nanoTime();
			}
		} else if (player.getUUID().equals(frozenBy)) {
			unfreeze(player.level().getServer());
		}
	}

	static void onRate(final ServerPlayer player, final JsonObject m) {
		MinecraftServer server = player.level().getServer();
		ServerTickRateManager rate = server.tickRateManager();
		float wanted = m.get("r").getAsFloat();
		if (wanted <= 0.0F) {
			if (player.getUUID().equals(rateBy)) {
				normalRate(server);
			}

			return;
		}

		if (ServerLink.alone(player) && (rateBy == null || rateBy.equals(player.getUUID()))) {
			rate.setTickRate(wanted);
			rateBy = player.getUUID();
			rateSet = wanted;
			UKPassthrough.LOG.info("game speed: ULTRAKILL's game speed assist {}%: Minecraft's world at {} ticks a second", Math.round(wanted / NORMAL * 100.0F), wanted);
		}
	}

	/** The player left: what it set goes. */
	static void left(final ServerPlayer player) {
		MinecraftServer server = player.level().getServer();
		if (player.getUUID().equals(frozenBy)) {
			unfreeze(server);
		}

		if (player.getUUID().equals(rateBy)) {
			normalRate(server);
		}
	}

	private static void tick(final MinecraftServer server) {
		if (frozenBy != null && (server.getPlayerList().getPlayers().size() != 1 || System.nanoTime() - frozenAt > LONGEST_FREEZE_NANOS)) {
			unfreeze(server);
		}

		if (rateBy != null && server.getPlayerList().getPlayers().size() != 1) {
			normalRate(server);
		}
	}

	private static void unfreeze(final MinecraftServer server) {
		frozenBy = null;
		server.tickRateManager().setFrozen(false);
	}

	/** Back to normal, if the rate is still the one set here. */
	private static void normalRate(final MinecraftServer server) {
		rateBy = null;
		ServerTickRateManager rate = server.tickRateManager();
		if (Math.abs(rate.tickrate() - rateSet) < 0.01F) {
			rate.setTickRate(NORMAL);
			UKPassthrough.LOG.info("game speed: Minecraft's world at full speed again");
		}
	}
}
