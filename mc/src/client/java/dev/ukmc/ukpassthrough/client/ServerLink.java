package dev.ukmc.ukpassthrough.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.ukmc.ukpassthrough.Knocked;
import dev.ukmc.ukpassthrough.UKPassthrough;
import dev.ukmc.ukpassthrough.net.ModNet;
import java.util.HashSet;
import java.util.Set;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.minecraft.client.Minecraft;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;

public final class ServerLink {
	private static final int STATE_EVERY = 40;
	private static final int SHOTS_PART = 25_000;
	private static final ResourceLocation TO_SERVER_ID = new ResourceLocation(UKPassthrough.ID, "to_server");
	private static final ResourceLocation TO_CLIENT_ID = new ResourceLocation(UKPassthrough.ID, "to_client");

	private static volatile int serverProtocol;
	private static volatile boolean pvp;
	private static volatile int players = 1;
	private static volatile Set<Integer> pvpOn = Set.of();
	private static String stateSent = "";
	private static int stateTicks;
	private static boolean warned;
	private static boolean shareSent;
	private static int shareTicks;

	private ServerLink() {
	}

	static void register() {
		ClientPlayNetworking.registerGlobalReceiver(TO_CLIENT_ID, (client, handler, buf, responseSender) -> {
			String json = buf.readUtf(ModNet.LONGEST);
			client.execute(() -> receive(json));
		});
		ClientPlayConnectionEvents.JOIN.register((handler, sender, minecraft) -> {
			serverProtocol = 0;
			pvp = false;
			pvpOn = Set.of();
			players = 1;
			stateSent = "";
			warned = false;
		});
		ClientPlayConnectionEvents.DISCONNECT.register((handler, minecraft) -> {
			serverProtocol = 0;
			Others.clear();
			UkEnemies.clearGhosts();
		});
	}

	static boolean modded() {
		try {
			return ClientPlayNetworking.canSend(TO_SERVER_ID);
		} catch (RuntimeException e) {
			return false;
		}
	}

	static void send(final JsonObject message) {
		Minecraft minecraft = Minecraft.getInstance();
		if (minecraft.getConnection() == null || !modded()) {
			return;
		}

		String json = message.toString();
		if (json.length() > ModNet.LONGEST) {
			UKPassthrough.LOG.warn("a {} message of {} characters is too long for the server: left out", message.get("t"), json.length());
			return;
		}

		FriendlyByteBuf buf = PacketByteBufs.create();
		buf.writeUtf(json, ModNet.LONGEST);
		ClientPlayNetworking.send(TO_SERVER_ID, buf);
	}

	static boolean pvp() {
		return pvp;
	}

	static boolean pvpWith(final int id) {
		return pvp && ModSettings.get().pvp && pvpOn.contains(id);
	}

	static int players() {
		return players;
	}

	static boolean withoutMod() {
		Minecraft minecraft = Minecraft.getInstance();
		return minecraft.getConnection() != null && minecraft.player != null && minecraft.player.tickCount > 60 && !modded();
	}

	static String status() {
		Minecraft minecraft = Minecraft.getInstance();
		if (minecraft.getConnection() == null || minecraft.player == null) {
			return "";
		}

		if (!modded()) {
			return " · this server hasn't the mod";
		}

		return serverProtocol != 0 && serverProtocol != ModNet.PROTOCOL ? " · the server's mod is another version" : "";
	}

	private static void receive(final String json) {
		JsonObject m;
		try {
			m = JsonParser.parseString(json).getAsJsonObject();
		} catch (RuntimeException e) {
			UKPassthrough.LOG.warn("bad message from the server: {}", e.toString());
			return;
		}

		try {
			UkLink link = UkLink.get();
			switch (m.get("t").getAsString()) {
				case "server" -> hello(m);
				case "hitres", "windup", "splat", "boostboom", "respawned" -> link.send(m);
				case "strike" -> {
					link.send(m);
					UKPassthrough.LOG.info("{} hit mob {} for {}{}: goes to ULTRAKILL", "boost".equals(m.get("kind").getAsString()) ? "a boosted projectile" : "V1's " + m.get("kind").getAsString(),
						m.get("id").getAsInt(), m.get("dmg").getAsFloat(), m.get("dead").getAsBoolean() ? ", killed it" : "");
				}
				case "hurt" -> MobHits.hurtV1(m);
				case "heal" -> PlayerRules.healV1(m.get("amt").getAsFloat());
				case "push" -> PlayerRules.push(vec(m.getAsJsonArray("v")), m.has("why") ? m.get("why").getAsString() : "a push");
				case "void" -> Respawn.fellOutOfWorld();
				case "ukhurt" -> UkEnemies.onHurt(m);
				case "progress" -> Progression.onProgress(m);
				case "air" -> {
					Set<Integer> ids = new HashSet<>();
					m.getAsJsonArray("ids").forEach(e -> ids.add(e.getAsInt()));
					Knocked.setAirborne(ids);
				}
				case "others" -> Others.onOthers(m);
				case "ghosts" -> UkEnemies.onGhosts(m);
				case "fx" -> link.send(m);
				case "watched" -> link.send(m);
				case "release", "adopt" -> {
					link.send(m);
					UKPassthrough.LOG.info("{}", "release".equals(m.get("t").getAsString())
						? "this ULTRAKILL's enemy " + m.get("id").getAsInt() + " goes to " + m.get("to").getAsString() + "'s ULTRAKILL"
						: m.get("from").getAsString() + "'s ULTRAKILL enemy comes to this ULTRAKILL");
				}
				case "ghostkill" -> {
					link.send(m);
					UKPassthrough.LOG.info("V1 killed another player's ULTRAKILL enemy (entity {}): goes to ULTRAKILL", m.get("id").getAsInt());
				}
				default -> UKPassthrough.LOG.debug("unhandled message {} from the server", m.get("t"));
			}
		} catch (RuntimeException e) {
			UKPassthrough.LOG.warn("bad message from the server {}: {}", json.length() > 200 ? json.substring(0, 200) : json, e.toString());
		}
	}

	private static void hello(final JsonObject m) {
		serverProtocol = m.get("v").getAsInt();
		pvp = m.has("pvp") && m.get("pvp").getAsBoolean();
		Set<Integer> on = new HashSet<>();
		if (m.has("pvpon")) {
			m.getAsJsonArray("pvpon").forEach(e -> on.add(e.getAsInt()));
		}

		pvpOn = Set.copyOf(on);
		players = m.has("players") ? m.get("players").getAsInt() : 1;
		if (serverProtocol != ModNet.PROTOCOL && !warned) {
			warned = true;
			String theirs = m.has("mod") ? m.get("mod").getAsString() : "?";
			UKPassthrough.LOG.warn("the server's mod is {} (protocol {}), this one {} (protocol {})", theirs, serverProtocol, UKPassthrough.VERSION, ModNet.PROTOCOL);
			UkLink.chat("§cThe server has ULTRAKILL Passthrough " + theirs + " and you have " + UKPassthrough.VERSION + ". Everyone needs the same version, or V1's hits and damage won't work right.");
		}
	}

	static void sendShots(final JsonObject m) {
		if (players <= 1) {
			return;
		}

		if (m.toString().length() <= SHOTS_PART) {
			send(m);
			return;
		}

		JsonObject part = UkLink.type("fx");
		int length = 0;
		for (String list : new String[] {"x", "n", "b", "e"}) {
			JsonArray all = m.getAsJsonArray(list);
			if (all == null) {
				continue;
			}

			for (com.google.gson.JsonElement e : all) {
				int size = e.toString().length() + 1;
				if (length + size > SHOTS_PART && length > 0) {
					send(part);
					part = UkLink.type("fx");
					length = 0;
				}

				if (!part.has(list)) {
					part.add(list, new JsonArray());
				}

				part.getAsJsonArray(list).add(e);
				length += size;
			}
		}

		if (length > 0) {
			send(part);
		}
	}

	static void tick(final Minecraft minecraft) {
		boolean share = minecraft.getConnection() != null && modded() && players > 1;
		if (share != shareSent || ++shareTicks >= STATE_EVERY) {
			shareSent = share;
			shareTicks = 0;
			JsonObject f = UkLink.type("fxshare");
			f.addProperty("on", share);
			UkLink.get().send(f);
		}

		if (minecraft.player == null || minecraft.getConnection() == null || !modded()) {
			stateSent = "";
			return;
		}

		boolean driving = Control.driving();
		ModSettings.Values v = ModSettings.get();
		JsonObject state = new JsonObject();
		state.addProperty("t", "state");
		state.addProperty("v1", driving);
		state.addProperty("dead", Respawn.dead);
		state.addProperty("windup", Math.max(0, Math.min(v.windupTicks, 40)));
		state.addProperty("reach", Math.max(0.0, Math.min(v.mobReach, 2.0)));
		state.addProperty("prog", v.progression);
		state.addProperty("pxp", Math.max(0, v.pPerXp));
		state.addProperty("pvp", v.pvp);
		String text = state.toString();
		if (!text.equals(stateSent) || ++stateTicks >= STATE_EVERY) {
			stateSent = text;
			stateTicks = 0;
			send(state);
		}

		V1State.Pose p = driving ? V1State.live() : null;
		if (p != null) {
			JsonObject feet = new JsonObject();
			feet.addProperty("t", "feet");
			JsonArray at = new JsonArray();
			at.add(p.fx());
			at.add(p.fy());
			at.add(p.fz());
			feet.add("p", at);
			send(feet);
		}

		Others.tick(minecraft, driving);
	}

	static net.minecraft.world.phys.Vec3 vec(final JsonArray a) {
		return new net.minecraft.world.phys.Vec3(a.get(0).getAsDouble(), a.get(1).getAsDouble(), a.get(2).getAsDouble());
	}

	static JsonArray array(final net.minecraft.world.phys.Vec3 v) {
		JsonArray a = new JsonArray();
		a.add(Math.round(v.x * 1000.0) / 1000.0);
		a.add(Math.round(v.y * 1000.0) / 1000.0);
		a.add(Math.round(v.z * 1000.0) / 1000.0);
		return a;
	}
}
