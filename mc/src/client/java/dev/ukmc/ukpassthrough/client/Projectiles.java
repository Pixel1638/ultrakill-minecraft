package dev.ukmc.ukpassthrough.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.ukmc.ukpassthrough.mixin.AbstractArrowAccessor;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.phys.Vec3;

/**
 * Projectiles flying near the player, for V1's Feedbacker: every kind (round 20: arrows, tridents, fireballs, wind charges,
 * snowballs, eggs, potions, ender pearls, experience bottles, shulker bullets, llama spit, fireworks; not a fishing line), the
 * player's own too. Every tick they go to ULTRAKILL as {"t":"shots","s":[id, x, y, z, vx, vy, vz, width, own, age, ...]}
 * (centre in blocks, velocity in blocks per tick, own 1 for this player's, age in ticks), where each becomes something the
 * punch can parry. A parry comes back as {"t":"parry","id":n,"d":[x,y,z],"boost":bool} and goes to the server (server.ServerParries,
 * round 34) with the projectile's kind: there it turns along d (V1's aim), twice as fast, and belongs to the player from then on.
 * Another player's projectiles aren't this player's own: they can hit V1, and be parried back (round 34). The list is made on the
 * client thread.
 */
final class Projectiles {
	/** Far enough to see one coming; the punch reaches about 3 blocks. */
	private static final double RANGE = 24.0;
	/** How long (ticks) a projectile's kind is remembered, for the copy that flies back if it's gone. */
	private static final int REMEMBER_TICKS = 40;

	private static final Map<Integer, Seen> seen = new ConcurrentHashMap<>();
	/** Parried projectiles: not ULTRAKILL's any more (this client still thinks the mob owns them). */
	private static final Set<Integer> parried = ConcurrentHashMap.newKeySet();
	private static boolean sentAny;
	private static int ticks;
	/** When a projectile last hit the player (System.nanoTime), for the dev demo's late punch. */
	static volatile long lastHitNanos;

	private record Seen(String type, int tick) {
	}

	private Projectiles() {
	}

	static void tick(final Minecraft minecraft) {
		ticks++;
		seen.values().removeIf(s -> ticks - s.tick() > REMEMBER_TICKS);
		UkLink link = UkLink.get();
		if (!link.connected() || minecraft.level == null || minecraft.player == null) {
			sentAny = false;
			parried.clear();
			return;
		}

		parried.removeIf(id -> minecraft.level.getEntity(id) == null);
		List<Projectile> shots = minecraft.level.getEntitiesOfClass(Projectile.class, minecraft.player.getBoundingBox().inflate(RANGE),
			p -> parryable(p) && !parried.contains(p.getId()));
		if (shots.isEmpty() && !sentAny) {
			return;
		}

		JsonArray s = new JsonArray();
		for (Projectile p : shots) {
			Vec3 c = p.getBoundingBox().getCenter();
			Vec3 v = p.getDeltaMovement();
			s.add(p.getId());
			s.add(round(c.x));
			s.add(round(c.y));
			s.add(round(c.z));
			s.add(round(v.x));
			s.add(round(v.y));
			s.add(round(v.z));
			s.add(p.getBbWidth());
			s.add(p.getOwner() == minecraft.player ? 1 : 0);
			s.add(p.tickCount);
			seen.put(p.getId(), new Seen(EntityType.getKey(p.getType()).toString(), ticks));
		}

		JsonObject message = UkLink.type("shots");
		message.add("s", s);
		link.send(message);
		// one empty list after the last one goes, then quiet
		sentAny = !shots.isEmpty();
	}

	/** Every projectile in flight (an arrow or trident stuck in a block isn't), the player's own too; not a fishing line. */
	private static boolean parryable(final Projectile p) {
		if (p.isRemoved() || p instanceof FishingHook) {
			return false;
		}

		return !(p instanceof AbstractArrow arrow) || !((AbstractArrowAccessor) arrow).ukpassthrough$isInGround();
	}

	/** From the server: projectile {@code id} (of kind {@code type}) hit the player. Remembered, in case V1 parries it a moment late. */
	static void hitPlayer(final int id, final String type) {
		if (type != null) {
			seen.put(id, new Seen(type, ticks));
		}

		lastHitNanos = System.nanoTime();
	}

	/** From the link thread. */
	static void onParry(final JsonObject m) {
		JsonArray d = m.getAsJsonArray("d");
		Vec3 dir = new Vec3(d.get(0).getAsDouble(), d.get(1).getAsDouble(), d.get(2).getAsDouble());
		if (dir.lengthSqr() < 1.0E-6) {
			return;
		}

		int id = m.get("id").getAsInt();
		parried.add(id);
		Seen known = seen.get(id);
		JsonObject out = UkLink.type("parry");
		out.addProperty("id", id);
		out.add("d", ServerLink.array(dir.normalize()));
		if (known != null) {
			out.addProperty("type", known.type());
		}

		out.addProperty("boost", m.has("boost") && m.get("boost").getAsBoolean());
		ServerLink.send(out);
	}

	private static double round(final double v) {
		return Math.round(v * 1000.0) / 1000.0;
	}
}
