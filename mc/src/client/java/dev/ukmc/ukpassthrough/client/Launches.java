package dev.ukmc.ukpassthrough.client;

import dev.ukmc.ukpassthrough.UKPassthrough;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

final class Launches {
	private static final int FOLLOW_TICKS = 40;
	private static final double GRAVITY = 0.08;
	private static final double DRAG_UP = 0.98;
	private static final double DRAG_ACROSS = 0.91;
	private static final double SPENT = 0.1;
	private static final int MOST_PREDICTED = 12;
	private static final int MOST_HELD = 4;
	private static final double NEAR = 0.15;
	private static final double ON_GROUND_Y = -GRAVITY * DRAG_UP;
	private static final Map<Integer, Shown> SHOWN = new HashMap<>();
	static volatile boolean enabled = true;
	private static int clientTicks;

	private static final class Shown {
		final Vec3 along;
		final int until;
		final List<Vec3> path = new ArrayList<>();
		double t;
		int heldTicks;
		int frames;
		boolean ticked;
		Vec3 lastServer;
		boolean following;

		Shown(final Vec3 push, final int until) {
			this.along = push.normalize();
			this.until = until;
		}

		Vec3 at(final double t) {
			if (t <= 0.0) {
				return this.path.get(0).add(this.path.get(1).subtract(this.path.get(0)).scale(t));
			}

			int i = (int) Math.floor(t);
			if (i >= this.path.size() - 1) {
				return this.path.get(this.path.size() - 1);
			}

			return this.path.get(i).add(this.path.get(i + 1).subtract(this.path.get(i)).scale(t - i));
		}

		boolean over() {
			return this.t >= this.path.size() - 1;
		}
	}

	private Launches() {
	}

	static void show(final int id, final Vec3 push, final long heard) {
		Minecraft minecraft = Minecraft.getInstance();
		if (!enabled || minecraft.level == null || !(minecraft.level.getEntity(id) instanceof LivingEntity mob) || push.lengthSqr() < 1.0E-6) {
			return;
		}

		mob.lerpTo(mob.getX(), mob.getY(), mob.getZ(), mob.getYRot(), mob.getXRot(), 0, false);
		Shown s = new Shown(push, clientTicks + FOLLOW_TICKS);
		work(minecraft, mob, s, mob.onGround() ? push.add(0.0, ON_GROUND_Y, 0.0) : push, push.length());
		if (s.path.size() < 2) {
			return;
		}

		float partial = minecraft.getFrameTime();
		s.t = 1.0 - partial;
		place(mob, s);
		SHOWN.put(id, s);
		UKPassthrough.LOG.info("launch of mob {} shown {} ms after the link heard of it", id, System.currentTimeMillis() - heard);
	}

	private static void place(final Entity mob, final Shown s) {
		Vec3 old = s.at(s.t - 1.0);
		mob.setPos(s.at(s.t));
		mob.xo = mob.xOld = old.x;
		mob.yo = mob.yOld = old.y;
		mob.zo = mob.zOld = old.z;
	}

	static void frame() {
		for (Shown s : SHOWN.values()) {
			s.frames++;
		}
	}

	private static void work(final Minecraft minecraft, final Entity mob, final Shown s, final Vec3 start, final double speed) {
		Vec3 at = mob.position();
		Vec3 v = start;
		s.path.add(at);
		AABB box = mob.getBoundingBox();
		while (s.path.size() <= MOST_PREDICTED && v.dot(s.along) > SPENT * speed) {
			AABB next = box.move(at.add(v).subtract(mob.position()));
			if (!minecraft.level.noCollision(mob, next)) {
				break;
			}

			at = at.add(v);
			s.path.add(at);
			v = new Vec3(v.x * DRAG_ACROSS, (v.y - GRAVITY) * DRAG_UP, v.z * DRAG_ACROSS);
		}
	}

	static void clientTick(final Minecraft minecraft) {
		clientTicks++;
		dev.ukmc.ukpassthrough.server.ServerHits.launchesFollowed = enabled;
		if (SHOWN.isEmpty()) {
			return;
		}

		for (Iterator<Map.Entry<Integer, Shown>> i = SHOWN.entrySet().iterator(); i.hasNext();) {
			Map.Entry<Integer, Shown> e = i.next();
			Shown s = e.getValue();
			Entity mob = minecraft.level == null ? null : minecraft.level.getEntity(e.getKey());
			if (mob == null || !mob.isAlive() || clientTicks > s.until) {
				i.remove();
				continue;
			}

			Vec3 server = mob.position();
			if (!s.ticked) {
				s.ticked = true;
				if (s.frames == 0) {
					place(mob, s);
					continue;
				}
			}

			if (!s.following) {
				s.t += 1.0;
				Vec3 shown = s.at(s.t);
				boolean caughtUp = server != null && (server.subtract(shown).dot(s.along) >= -NEAR || (s.lastServer != null && server.y < s.lastServer.y && s.over()));
				if (server != null) {
					s.lastServer = server;
				}

				if (caughtUp || (s.over() && ++s.heldTicks > MOST_HELD)) {
					s.following = true;
				} else {
					mob.setPos(shown);
					continue;
				}
			}

			if (server != null) {
				mob.setPos(server);
			}
		}
	}

	static String describe() {
		return String.format(Locale.ROOT, "%d shown", SHOWN.size());
	}
}
