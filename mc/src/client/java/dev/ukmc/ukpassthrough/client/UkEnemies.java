package dev.ukmc.ukpassthrough.client;

import com.google.gson.JsonObject;
import java.util.HashSet;
import java.util.Set;

/**
 * ULTRAKILL's own enemies (spawned with V1's Sandbox arm) in Minecraft's world, the client's side (round 18): ULTRAKILL's living enemies
 * ({"t":"ukenemies","e":[id, x, y, z, width, height, ...]}, 20 times a second) go to the server, where each has an entity that
 * Minecraft's mobs fight (server.ServerUkEnemies, round 34: each player's own). What hurts one of them there comes back
 * ({"t":"ukhurt",...,"dmg":Minecraft damage}) and goes on to ULTRAKILL as damage on that enemy, times this player's balance setting for
 * mobs on ULTRAKILL's enemies (round 30); another player's V1's hit ("player": true, round 35) as it is.
 * <p>
 * Round 35: the other players' enemies near this one come from the server ({"t":"ghosts","g":[...]}) and go on to ULTRAKILL, which draws
 * them; their entities go into this player's mob list ({@link MobStream}, flag 16), so V1's weapons hit them there.
 */
final class UkEnemies {
	/** The entity ids of the other players' ULTRAKILL enemies near this player, as the server last said. */
	private static volatile Set<Integer> ghosts = Set.of();
	/** At most this many characters of looks in one message to the server (its limit is 30,000 for the whole message). */
	private static final int LOOK_PART = 25_000;

	private UkEnemies() {
	}

	/**
	 * From the link thread: ULTRAKILL's living enemies now. How they look (round 35, while other players' V1s are near) goes first, in
	 * messages of its own ({"t":"uklooks","look":[...]}) small enough for the server to take (ModNet: 30,000 characters a message), then
	 * the list, which the server reads them with.
	 */
	static void onList(final JsonObject m) {
		if (m.getAsJsonArray("e") == null) {
			return;
		}

		JsonObject list = m.deepCopy();
		com.google.gson.JsonElement looks = list.remove("look");
		if (looks != null && looks.isJsonArray() && !looks.getAsJsonArray().isEmpty()) {
			com.google.gson.JsonArray part = new com.google.gson.JsonArray();
			int length = 0;
			for (com.google.gson.JsonElement look : looks.getAsJsonArray()) {
				int size = look.toString().length();
				if (size > LOOK_PART) {
					// one enemy alone too big (a great many animator parameters): it isn't drawn for the others
					continue;
				}

				if (length + size > LOOK_PART && !part.isEmpty()) {
					sendLooks(part);
					part = new com.google.gson.JsonArray();
					length = 0;
				}

				part.add(look);
				length += size + 1;
			}

			if (!part.isEmpty()) {
				sendLooks(part);
			}
		}

		ServerLink.send(list);
	}

	private static void sendLooks(final com.google.gson.JsonArray part) {
		JsonObject m = UkLink.type("uklooks");
		m.add("look", part);
		ServerLink.send(m);
	}

	/** From the server: something hurt one of them. */
	static void onHurt(final JsonObject m) {
		JsonObject out = m.deepCopy();
		if (!m.has("player") || !m.get("player").getAsBoolean()) {
			out.addProperty("dmg", m.get("dmg").getAsFloat() * Math.max(0.0, ModSettings.get().mobsOnEnemies));
		} else if (net.minecraft.client.Minecraft.getInstance().player != null && m.get("by").getAsInt() == net.minecraft.client.Minecraft.getInstance().player.getId()) {
			// this player as Steve (round 37): the enemy goes for the V1 standing in for him there
			out.addProperty("self", true);
		}

		UkLink.get().send(out);
	}

	/** From the server: the other players' ULTRAKILL enemies near this player (round 35). */
	static void onGhosts(final JsonObject m) {
		Set<Integer> ids = new HashSet<>();
		m.getAsJsonArray("g").forEach(e -> ids.add(e.getAsJsonObject().get("id").getAsInt()));
		ghosts = Set.copyOf(ids);
		UkLink.get().send(m);
	}

	/** Whether {@code id} is another player's ULTRAKILL enemy's entity, drawn by this player's ULTRAKILL. */
	static boolean ghost(final int id) {
		return ghosts.contains(id);
	}

	/** A new server: nobody's enemies. */
	static void clearGhosts() {
		ghosts = Set.of();
	}
}
