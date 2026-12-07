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
import net.minecraft.world.level.GameRules;
import net.minecraft.world.phys.Vec3;

public final class ServerLink {
	private static final Map<UUID, Set<Integer>> AIR_SENT = new HashMap<>();
	private static boolean pvpSent;
	private static int playersSent = -1;
	private static String pvpPlayersSent = "";

	private ServerLink() {
	}

	public static void register() {
		ServerPlayNetworking.registerGlobalReceiver(ModNet.TO_SERVER_ID, (server, player, handler, buf, responseSender) -> {
			String json = ModNet.ToServer.fromBuf(buf).json();
			server.execute(() -> receive(player, json));
		});
		ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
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

	public static boolean modded(final ServerPlayer player) {
		return ServerPlayNetworking.canSend(player, ModNet.TO_CLIENT_ID);
	}

	public static void send(final ServerPlayer player, final JsonObject message) {
		if (player != null && modded(player)) {
			ServerPlayNetworking.send(player, ModNet.TO_CLIENT_ID, new ModNet.ToClient(message.toString()).toBuf());
		}
	}

	public static JsonObject type(final String t) {
		JsonObject m = new JsonObject();
		m.addProperty("t", t);
		return m;
	}

	public static boolean pvp(final MinecraftServer server) {
		return server.overworld().getGameRules().getBoolean(GameRules.RULE_PVP);
	}

	public static boolean alone(final ServerPlayer player) {
		List<ServerPlayer> players = player.level().getServer().getPlayerList().getPlayers();
		return players.size() == 1 && players.get(0) == player;
	}

	private static void receive(final ServerPlayer player, final String json) {
		JsonObject m;
		try {
			m = JsonParser.parseString(json).getAsJsonObject();
		} catch (RuntimeException e) {
			UKPassthrough.LOG.warn("bad message from {}'s client: {}", player.getScoreboardName(), e.toString());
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
				default -> UKPassthrough.LOG.debug("unhandled message {} from {}'s client", m.get("t"), player.getScoreboardName());
			}
		} catch (RuntimeException e) {
			UKPassthrough.LOG.warn("bad message from {}'s client {}: {}", player.getScoreboardName(), json.length() > 200 ? json.substring(0, 200) : json, e.toString());
		}
	}

	private static void state(final ServerPlayer player, final JsonObject m) {
		V1Players.V1 v1 = V1Players.of(player);
		boolean was = v1.driving;
		v1.driving = m.has("v1") && m.get("v1").getAsBoolean();
		v1.dead = m.has("dead") && m.get("dead").getAsBoolean();
		boolean pvp = m.has("pvp") && m.get("pvp").getAsBoolean();
		if (pvp != v1.pvp) {
			v1.pvp = pvp;
			UKPassthrough.LOG.info("{}: PvP {}", player.getScoreboardName(), pvp ? "on" : "off");
		}
		if (m.has("windup")) {
			v1.windupTicks = Math.max(0, Math.min(40, m.get("windup").getAsInt()));
		}

		if (m.has("reach")) {
			v1.reachShare = Math.max(0.0, Math.min(2.0, m.get("reach").getAsDouble()));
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
			UKPassthrough.LOG.info("{}: {}", player.getScoreboardName(), v1.driving ? "V1 drives" : "plays as Steve");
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

	private static void tick(final MinecraftServer server) {
		List<ServerPlayer> players = server.getPlayerList().getPlayers();
		boolean pvp = pvp(server);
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

	public static int windupTicks(final ServerPlayer player) {
		V1Players.V1 v1 = V1Players.find(player);
		return v1 == null ? MeleeWindups.WINDUP_TICKS : v1.windupTicks;
	}

	public static double reachShare(final ServerPlayer player) {
		V1Players.V1 v1 = V1Players.find(player);
		return v1 == null ? MobReach.VL_SHARE : v1.reachShare;
	}
}
