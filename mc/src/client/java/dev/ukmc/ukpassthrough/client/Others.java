package dev.ukmc.ukpassthrough.client;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/**
 * Other players' V1s (round 34, online multiplayer; server.Puppets on the server, uk/src/Puppets.cs in ULTRAKILL). This V1's pose comes
 * from ULTRAKILL ({"t":"mypose",...}: its feet, look and what its body is doing) and goes to the server every tick while V1 drives; the
 * other V1s near this player come back ({"t":"others","o":[...]}) and go on to ULTRAKILL, which draws each one as V1's own body where
 * that player is. Meanwhile Minecraft doesn't draw those players' own bodies (EntityRenderDispatcherMixin): ULTRAKILL's picture has
 * them, while ULTRAKILL's picture is shown (this player V1 too, or since round 36 Steve watching; without the picture they're drawn as
 * Minecraft draws players).
 */
public final class Others {
	/** The entity ids of the players whose V1 ULTRAKILL draws now, and where each one's feet are, as its own client last said. */
	private static final Set<Integer> DRAWN = ConcurrentHashMap.newKeySet();
	private static final Map<Integer, Vec3> FEET = new ConcurrentHashMap<>();
	/** The players whose V1 lies dead now: no stand-in for them (MobStream). */
	private static final Set<Integer> DEAD = ConcurrentHashMap.newKeySet();
	/** The players whose V1 ULTRAKILL says it draws now ({"t":"drawing"}, round 35): only theirs are left out here. */
	private static volatile Set<Integer> confirmed = Set.of();
	/** This V1's newest pose from ULTRAKILL (link thread writes), or null. */
	private static volatile JsonObject pose;
	private static boolean sentAny;

	private Others() {
	}

	/** From the link thread: {"t":"mypose",...}, this V1's pose. */
	static void onMyPose(final JsonObject m) {
		JsonObject a = m.deepCopy();
		a.remove("t");
		pose = a;
	}

	/** From the server: the other V1s near this player. */
	static void onOthers(final JsonObject m) {
		DRAWN.clear();
		FEET.clear();
		DEAD.clear();
		for (JsonElement e : m.getAsJsonArray("o")) {
			JsonObject o = e.getAsJsonObject();
			int id = o.get("id").getAsInt();
			DRAWN.add(id);
			if (o.has("dead") && o.get("dead").getAsBoolean()) {
				DEAD.add(id);
			}
			if (o.has("p")) {
				FEET.put(id, ServerLink.vec(o.getAsJsonArray("p")));
			}
		}

		UkLink.get().send(m);
	}

	/** Every client tick (ServerLink): this V1's pose to the server while it drives. */
	static void tick(final Minecraft minecraft, final boolean driving) {
		JsonObject a = pose;
		if (!driving || a == null || !UkLink.get().connected()) {
			if (sentAny) {
				sentAny = false;
			}

			return;
		}

		JsonObject m = new JsonObject();
		m.addProperty("t", "pose");
		m.add("a", a);
		ServerLink.send(m);
		sentAny = true;
	}

	/** From the link thread: {"t":"drawing","ids":[...]}, the players whose V1 ULTRAKILL draws now. */
	static void onDrawing(final JsonObject m) {
		Set<Integer> ids = new java.util.HashSet<>();
		m.getAsJsonArray("ids").forEach(e -> ids.add(e.getAsInt()));
		confirmed = Set.copyOf(ids);
	}

	/**
	 * Whether Minecraft leaves {@code entity} out of its picture: another player with V1 in control whose V1 ULTRAKILL draws for this one,
	 * while ULTRAKILL's picture is on the screen (this player V1 too, or since round 36 Steve watching). A player with Steve in control, or
	 * one ULTRAKILL couldn't draw (round 35: until then a V1 that failed to appear there left that player unseen), is drawn as Minecraft
	 * draws players.
	 */
	public static boolean hidden(final Entity entity) {
		return !DRAWN.isEmpty() && DRAWN.contains(entity.getId()) && confirmed.contains(entity.getId()) && Control.picture() && FrameOverlay.shownFrame() >= 0
			&& entity != Minecraft.getInstance().player;
	}

	/**
	 * Where another player's V1's feet are, from its own client (fresher than where Minecraft has that player: it follows a few ticks
	 * behind), or null. MobStream puts that player's stand-in there, on the V1 ULTRAKILL draws.
	 */
	static Vec3 feet(final int id) {
		return FEET.get(id);
	}

	/** How many other players' V1s ULTRAKILL draws now (for the dev demo). */
	static int drawnCount() {
		return DRAWN.size();
	}

	/** Whether player {@code id} has V1 in control, near this player (the server's "others" list has it). */
	static boolean drives(final int id) {
		return DRAWN.contains(id);
	}

	/** Whether player {@code id}'s V1 lies dead (nothing to hit there). */
	static boolean dead(final int id) {
		return DEAD.contains(id);
	}

	/** A new world or server: nobody's drawn. */
	static void clear() {
		DRAWN.clear();
		FEET.clear();
		DEAD.clear();
		confirmed = Set.of();
		pose = null;
	}
}
