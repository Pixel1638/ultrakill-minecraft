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
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.Vec3;

final class Projectiles {
	private static final double RANGE = 24.0;
	private static final int REMEMBER_TICKS = 40;

	private static final Map<Integer, Seen> seen = new ConcurrentHashMap<>();
	private static final Set<Integer> parried = ConcurrentHashMap.newKeySet();
	private static boolean sentAny;
	private static int ticks;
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
		sentAny = !shots.isEmpty();
	}

	private static boolean parryable(final Projectile p) {
		if (p.isRemoved() || p instanceof FishingHook) {
			return false;
		}

		return !(p instanceof AbstractArrow arrow) || !((AbstractArrowAccessor) arrow).ukpassthrough$isInGround();
	}

	static void hitPlayer(final int id, final String type) {
		if (type != null) {
			seen.put(id, new Seen(type, ticks));
		}

		lastHitNanos = System.nanoTime();
	}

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
