package dev.ukmc.ukpassthrough.server;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.ukmc.ukpassthrough.Knocked;
import dev.ukmc.ukpassthrough.MeleeWindups;
import dev.ukmc.ukpassthrough.MobReach;
import dev.ukmc.ukpassthrough.UKPassthrough;
import dev.ukmc.ukpassthrough.net.ModNet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.phys.Vec3;

/**
 * The server's side of the mod's messages with each player's client (round 34, online multiplayer; {@link ModNet}). What V1 does to
 * Minecraft's world (its hits on mobs, punches, slams, explosions, parries, the Sandbox arm, its own enemies) comes from that player's
 * client and happens here for that player, and what Minecraft does to V1 (damage, healing, pushes, a mob's windup) goes back to that
 * player's client only, which passes it on to its ULTRAKILL. The host's own client goes through this too, over its local connection,
 * so a single-player world works the way a shared one does.
 * <p>
 * Messages from the client (JSON, type "t"): "state" (V1 mode, death, the player's settings the server needs), "feet" (V1's feet,
 * every tick while it drives), and V1's actions, which the client turns from ULTRAKILL's messages into these with its own settings
 * folded in (see each class here). To the client: "server" (this protocol, whether players can hurt each other here and which have
 * PvP on, how many are on), and whatever the server has for that V1. Server thread.
 */
public final class ServerLink {
	/** Mobs near each player that are in the air off their feet, sent when they change (Knocked.inAir, for the client's mob list). */
	private static final Map<UUID, Set<Integer>> AIR_SENT = new HashMap<>();
	private static boolean pvpSent;
	private static int playersSent = -1;
	private static String pvpPlayersSent = "";

	private ServerLink() {
	}

	/** At load (UKPassthrough.onInitialize). */
	public static void register() {
		ServerPlayNetworking.registerGlobalReceiver(ModNet.ToServer.TYPE, (payload, context) -> receive(context.player(), payload.json()));
		ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
			// everyone hears how many are on now (the time effects are one player's only while it's alone)
			playersSent = -1;
		});
		ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> server.execute(() -> left(handler.player)));
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
			V1Players.clear();
			AIR_SENT.clear();
			playersSent = -1;
		});
		ServerTickEvents.END_SERVER_TICK.register(ServerLink::tick);
	}

	/** Whether {@code player}'s client has the mod (it registered for the server's messages). */
	public static boolean modded(final ServerPlayer player) {
		return ServerPlayNetworking.canSend(player, ModNet.ToClient.TYPE);
	}

	/** A message for {@code player}'s client (dropped if it hasn't the mod). Server thread. */
	public static void send(final ServerPlayer player, final JsonObject message) {
		if (player != null && modded(player)) {
			ServerPlayNetworking.send(player, new ModNet.ToClient(message.toString()));
		}
	}

	public static JsonObject type(final String t) {
		JsonObject m = new JsonObject();
		m.addProperty("t", t);
		return m;
	}

	/** Whether players can hurt each other on this server (the pvp game rule, in the overworld's rules as Minecraft keeps them). */
	public static boolean pvp(final MinecraftServer server) {
		return server.overworld().getGameRules().get(GameRules.PVP);
	}

	/** Whether {@code player} is the only one on its server: then V1's impact frames and game speed may change the world's time. */
	public static boolean alone(final ServerPlayer player) {
		List<ServerPlayer> players = player.level().getServer().getPlayerList().getPlayers();
		return players.size() == 1 && players.getFirst() == player;
	}

	private static void receive(final ServerPlayer player, final String json) {
		JsonObject m;
		try {
			m = JsonParser.parseString(json).getAsJsonObject();
		} catch (RuntimeException e) {
			UKPassthrough.LOG.warn("bad message from {}'s client: {}", player.getPlainTextName(), e.toString());
			return;
		}

		try {
			switch (m.get("t").getAsString()) {
				case "state" -> state(player, m);
				case "feet" -> V1Players.of(player).feet = vec(m.getAsJsonArray("p"));
				case "hit" -> ServerHits.onHit(player, m);
				case "launch" -> ServerHits.onLaunch(player, m);
				case "pull" -> ServerHits.onPull(player, m);
				case "parry" -> ServerParries.onParry(player, m);
				case "punch" -> ServerPunches.onPunch(player, m);
				case "hammer" -> ServerPunches.onHammer(player, m);
				case "use" -> ServerPunches.onUse(player, m);
				case "slam" -> ServerBlockBreaks.onSlam(player, m);
				case "shatter" -> ServerBlockBreaks.onShatter(player, m);
				case "boom" -> ServerExplosions.onBoom(player, m);
				case "fire" -> ServerFires.onFire(player, m);
				case "erase" -> ServerArmTools.onErase(player, m);
				case "carry" -> ServerArmTools.onCarry(player, m);
				case "ukenemies" -> ServerUkEnemies.onList(player, m);
				case "ukkilled" -> ServerUkEnemies.onKilled(player, m);
				case "uklooks" -> ServerUkEnemies.onLooks(player, m);
				case "totem" -> ServerRespawn.onTotem(player);
				case "respawn" -> ServerRespawn.onRespawn(player);
				case "died" -> ServerRespawn.onDied(player);
				case "freeze" -> ServerTime.onFreeze(player, m);
				case "rate" -> ServerTime.onRate(player, m);
				case "spend" -> ServerProgression.onSpend(player, m);
				case "progforget" -> ServerProgression.forget(player);
				case "pose" -> Puppets.onPose(player, m);
				case "fx" -> ServerShots.onShots(player, m);
				case "stevehurt" -> ServerHits.onSteveHurt(player, m);
				case "steveparried" -> ServerHits.onSteveParried(player);
				default -> UKPassthrough.LOG.debug("unhandled message {} from {}'s client", m.get("t"), player.getPlainTextName());
			}
		} catch (RuntimeException e) {
			UKPassthrough.LOG.warn("bad message from {}'s client {}: {}", player.getPlainTextName(), json.length() > 200 ? json.substring(0, 200) : json, e.toString());
		}
	}

	/**
	 * {"t":"state","v1":driving,"dead":bool,"windup":ticks,"reach":share,"prog":bool,"pxp":P a point,"pvp":bool}: V1 mode and the player's
	 * settings for the server.
	 */
	private static void state(final ServerPlayer player, final JsonObject m) {
		V1Players.V1 v1 = V1Players.of(player);
		boolean was = v1.driving;
		v1.driving = m.has("v1") && m.get("v1").getAsBoolean();
		v1.dead = m.has("dead") && m.get("dead").getAsBoolean();
		boolean pvp = m.has("pvp") && m.get("pvp").getAsBoolean();
		if (pvp != v1.pvp) {
			v1.pvp = pvp;
			UKPassthrough.LOG.info("{}: PvP {}", player.getPlainTextName(), pvp ? "on" : "off");
		}
		if (m.has("windup")) {
			v1.windupTicks = Math.clamp(m.get("windup").getAsInt(), 0, 40);
		}

		if (m.has("reach")) {
			v1.reachShare = Math.clamp(m.get("reach").getAsDouble(), 0.0, 2.0);
		}

		if (!v1.driving) {
			v1.feet = null;
		}

		boolean progression = m.has("prog") && m.get("prog").getAsBoolean();
		v1.pPerXp = m.has("pxp") ? Math.max(0, m.get("pxp").getAsInt()) : v1.pPerXp;
		if (progression != v1.progression) {
			v1.progression = progression;
			ServerProgression.modeChanged(player, progression);
		}

		if (was != v1.driving) {
			UKPassthrough.LOG.info("{}: {}", player.getPlainTextName(), v1.driving ? "V1 drives" : "plays as Steve");
			Puppets.modeChanged(player);
		}
	}

	private static void left(final ServerPlayer player) {
		ServerProgression.left(player);
		ServerUkEnemies.ownerLeft(player);
		ServerTime.left(player);
		Puppets.left(player);
		V1Players.forget(player.getUUID());
		AIR_SENT.remove(player.getUUID());
		playersSent = -1;
	}

	/** Every server tick: the mobs in the air near each V1, and what everyone should know of the server. */
	private static void tick(final MinecraftServer server) {
		List<ServerPlayer> players = server.getPlayerList().getPlayers();
		boolean pvp = pvp(server);
		// the players with PvP on (round 36), by entity id: a client lists another player for its V1's weapons only if both have it on
		JsonArray pvpOn = new JsonArray();
		for (ServerPlayer p : players) {
			if (V1Players.pvpOn(p)) {
				pvpOn.add(p.getId());
			}
		}

		String pvpPlayers = pvpOn.toString();
		if (pvp != pvpSent || players.size() != playersSent || !pvpPlayers.equals(pvpPlayersSent)) {
			pvpSent = pvp;
			playersSent = players.size();
			pvpPlayersSent = pvpPlayers;
			JsonObject hello = type("server");
			hello.addProperty("v", ModNet.PROTOCOL);
			hello.addProperty("mod", UKPassthrough.VERSION);
			hello.addProperty("pvp", pvp);
			hello.add("pvpon", pvpOn);
			hello.addProperty("players", players.size());
			for (ServerPlayer p : players) {
				send(p, hello);
			}
		}

		for (ServerPlayer p : players) {
			if (!V1Players.driving(p)) {
				AIR_SENT.remove(p.getUUID());
				continue;
			}

			Set<Integer> air = Knocked.airborneNear(p);
			if (!air.equals(AIR_SENT.get(p.getUUID()))) {
				AIR_SENT.put(p.getUUID(), air);
				JsonObject m = type("air");
				JsonArray ids = new JsonArray();
				air.forEach(ids::add);
				m.add("ids", ids);
				send(p, m);
			}
		}

		Puppets.tick(server);
		ServerUkEnemies.tickGhosts(server);
		ServerUkEnemies.tickHandovers(server);
	}

	static Vec3 vec(final JsonArray a) {
		return new Vec3(a.get(0).getAsDouble(), a.get(1).getAsDouble(), a.get(2).getAsDouble());
	}

	static JsonArray array(final Vec3 v) {
		JsonArray a = new JsonArray();
		a.add(Math.round(v.x * 1000.0) / 1000.0);
		a.add(Math.round(v.y * 1000.0) / 1000.0);
		a.add(Math.round(v.z * 1000.0) / 1000.0);
		return a;
	}

	/** For windups and reach (MeleeWindups, MobMixin): that player's settings, or the usual ones. */
	public static int windupTicks(final ServerPlayer player) {
		V1Players.V1 v1 = V1Players.find(player);
		return v1 == null ? MeleeWindups.WINDUP_TICKS : v1.windupTicks;
	}

	public static double reachShare(final ServerPlayer player) {
		V1Players.V1 v1 = V1Players.find(player);
		return v1 == null ? MobReach.V1_SHARE : v1.reachShare;
	}
}
