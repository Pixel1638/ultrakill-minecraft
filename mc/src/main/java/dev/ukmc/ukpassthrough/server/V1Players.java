package dev.ukmc.ukpassthrough.server;

import dev.ukmc.ukpassthrough.MeleeWindups;
import dev.ukmc.ukpassthrough.MobReach;
import dev.ukmc.ukpassthrough.UKPassthrough;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/**
 * Each player's V1 as the server knows it (round 34, online multiplayer): whether V1 drives that player, lies dead, where its feet
 * are now, and the few of that player's own settings the server needs (a mob's windup and reach on that V1, Progression Mode). The
 * player's client says so ({@link ServerLink}: "state", "feet"); until it does, the player is Steve. Until round 34 this was one set of
 * statics the client set in the same JVM, for its one player.
 * <p>
 * On a client, {@link #driving} answers for the client's own player from {@link UKPassthrough#v1Driving}, and for everyone else no:
 * the mixins that ask run on both sides.
 */
public final class V1Players {
	/** One player's V1. Set from the client's messages on the server thread; read there too. */
	public static final class V1 {
		/** V1 moves the player (ULTRAKILL is linked and V1 mode is on). */
		public volatile boolean driving;
		/** V1 lies dead in ULTRAKILL (from its death until it comes back): the player picks nothing up. */
		public volatile boolean dead;
		/** Where V1's feet are now, as the client last said (fresher than the player's own position), or null. */
		public volatile Vec3 feet;
		/** That player's balance settings for mobs' hits on its V1 (round 30). */
		public volatile int windupTicks = MeleeWindups.WINDUP_TICKS;
		public volatile double reachShare = MobReach.V1_SHARE;
		/** Progression Mode is on for that player, and how much P a point of experience gives (round 28). */
		public volatile boolean progression;
		public volatile int pPerXp = 200;
		/** The player's PvP setting (round 36): players hurt each other only while both have it on. */
		public volatile boolean pvp;
		/** When V1 was last told it fell out of the world (server ticks; the void hurts every tick it's down there). */
		public volatile int lastVoidTick = Integer.MIN_VALUE / 2;
	}

	private static final Map<UUID, V1> BY_PLAYER = new ConcurrentHashMap<>();

	private V1Players() {
	}

	/** {@code player}'s V1, made the first time it's asked for. Server side. */
	public static V1 of(final ServerPlayer player) {
		return BY_PLAYER.computeIfAbsent(player.getUUID(), id -> new V1());
	}

	/** {@code player}'s V1 if its client has said anything, else null. */
	public static V1 find(final Player player) {
		return BY_PLAYER.get(player.getUUID());
	}

	/**
	 * Whether V1 drives {@code entity}: a player on the server whose client said so, or on a client its own player while V1 drives
	 * there. Anyone else (another player as a client sees it, any mob) no.
	 */
	public static boolean driving(final Entity entity) {
		if (!(entity instanceof Player player)) {
			return false;
		}

		if (player.level().isClientSide()) {
			return UKPassthrough.v1Driving && player.isLocalPlayer();
		}

		V1 v1 = BY_PLAYER.get(player.getUUID());
		return v1 != null && v1.driving;
	}

	/** Whether {@code entity} is a player on the server whose V1 drives it and lies dead. */
	public static boolean dead(final Entity entity) {
		if (!(entity instanceof ServerPlayer player)) {
			return false;
		}

		V1 v1 = BY_PLAYER.get(player.getUUID());
		return v1 != null && v1.driving && v1.dead;
	}

	/**
	 * Whether {@code player} lets other players hurt it (round 36, its PvP setting): a player with the mod as its setting says (off until
	 * its client has said), one without as the server's rules have it.
	 */
	public static boolean pvpOn(final ServerPlayer player) {
		V1 v1 = BY_PLAYER.get(player.getUUID());
		return v1 != null ? v1.pvp : !ServerLink.modded(player);
	}

	/**
	 * Whether {@code a} and {@code b} may hurt each other (round 36, the user's rule: "if both players have it on they can hurt each
	 * other"): both have PvP on. The server's own pvp rule and teams still apply on top (ServerPlayer.canHarmPlayer).
	 */
	public static boolean pvpBetween(final ServerPlayer a, final ServerPlayer b) {
		return a == b || (pvpOn(a) && pvpOn(b));
	}

	/** V1's feet now, for {@code player} on the server, or null. */
	public static Vec3 feet(final Player player) {
		V1 v1 = BY_PLAYER.get(player.getUUID());
		return v1 == null ? null : v1.feet;
	}

	/** The player left: its V1 is forgotten. */
	static void forget(final UUID player) {
		BY_PLAYER.remove(player);
	}

	/** The server stopped (the host's world closed): everyone forgotten. */
	static void clear() {
		BY_PLAYER.clear();
	}
}
