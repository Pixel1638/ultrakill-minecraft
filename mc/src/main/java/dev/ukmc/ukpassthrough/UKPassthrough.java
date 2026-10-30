package dev.ukmc.ukpassthrough;

import dev.ukmc.ukpassthrough.net.ModNet;
import dev.ukmc.ukpassthrough.server.ServerBlockBreaks;
import dev.ukmc.ukpassthrough.server.ServerHits;
import dev.ukmc.ukpassthrough.server.ServerLink;
import dev.ukmc.ukpassthrough.server.ServerProgression;
import dev.ukmc.ukpassthrough.server.ServerPunches;
import dev.ukmc.ukpassthrough.server.ServerTime;
import dev.ukmc.ukpassthrough.server.ServerUkEnemies;
import dev.ukmc.ukpassthrough.server.V1Players;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class UKPassthrough implements ModInitializer {
	public static final String ID = "ukpassthrough";
	public static final String VERSION = "0.2.0";
	public static final Logger LOG = LoggerFactory.getLogger(ID);
	/**
	 * True while V1 moves this client's player (the client sets it every tick; client side only since round 34: on the server each
	 * player's V1 is in {@link V1Players}, from that player's client).
	 */
	public static volatile boolean v1Driving;
	/** True while the poison effect hurts the player (PoisonMobEffectMixin): poison doesn't kill, Steve or V1. Server thread. */
	public static boolean poisonTick;
	/**
	 * The player while V1's punch uses or breaks a block (server thread). Minecraft leaves whoever does something out of its
	 * sounds and particles (that player's own client plays them), but V1's punches don't come through the client: the
	 * player gets them too (ServerLevelMixin).
	 */
	public static Entity punchingPlayer;
	/**
	 * Projectiles V1 boosted (round 20: the Feedbacker on V1's own arrow, ULTRAKILL's projectile boost), by id, and the server tick
	 * until which a hit from one counts as boosted; what they hurt goes to the client of the player who boosted it (LivingEntityMixin).
	 * Server thread.
	 */
	public static final java.util.Map<Integer, Integer> boosted = new java.util.HashMap<>();
	/**
	 * The player while its own attack runs on the server and V1 drives (a swing, the sweep beside it, the mace's smash, a
	 * spear's stab: PlayerMixin), else null; the mobs it hurts meanwhile go to that player's ULTRAKILL (LivingEntityMixin).
	 * ULTRAKILL's own hits on mobs (ServerHits) are the player's attacks too, but don't run through it. Server thread.
	 */
	public static Player striking;
	/** True while an experience orb gives the player its points (ExperienceOrbMixin). Server thread. */
	public static boolean orbTouch;

	@Override
	public void onInitialize() {
		LOG.info("ULTRAKILL passthrough {} loaded", VERSION);
		ServerTickEvents.END_SERVER_TICK.register(MeleeWindups::tick);
		ServerTickEvents.END_SERVER_TICK.register(Knocked::tick);
		ServerTickEvents.END_SERVER_TICK.register(ServerHits::tick);
		UkEnemy.register();
		PlacedBlocks.register();
		// round 34: what V1 does to the world comes from each player's own client, on any server with the mod
		ModNet.register();
		ServerLink.register();
		ServerUkEnemies.register();
		ServerPunches.register();
		ServerBlockBreaks.register();
		ServerTime.register();
		ServerProgression.register();
	}
}
