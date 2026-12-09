package dev.ukmc.ukpassthrough;

import dev.ukmc.ukpassthrough.server.ServerHits;
import dev.ukmc.ukpassthrough.server.ServerLink;
import dev.ukmc.ukpassthrough.server.V1Players;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;

public final class MeleeWindups {
	public static final int WINDUP_TICKS = 6;
	private static final Map<Integer, Pending> PENDING = new HashMap<>();
	private static boolean landing;
	public static volatile int lastWindupTick = -1;
	public static volatile int lastWindupMob = -1;

	private record Pending(Mob mob, ServerPlayer player, int due, Runnable land) {
	}

	private MeleeWindups() {
	}

	public static boolean holdBack(final Mob mob, final ServerLevel level, final Entity target) {
		return target instanceof ServerPlayer player && holdBack(mob, level, player, () -> mob.doHurtTarget(player));
	}

	public static boolean holdBack(final Mob mob, final ServerLevel level, final ServerPlayer player, final Runnable land) {
		if (landing || !V1Players.driving(player) || !mob.isAlive()) {
			return false;
		}

		if (!PENDING.containsKey(mob.getId())) {
			int now = level.getServer().getTickCount();
			int windupTicks = ServerLink.windupTicks(player);
			PENDING.put(mob.getId(), new Pending(mob, player, now + windupTicks, land));
			lastWindupTick = now;
			lastWindupMob = mob.getId();
			ServerHits.windup(player, mob, windupTicks * 50);
		}

		return true;
	}

	public static void tick(final MinecraftServer server) {
		if (PENDING.isEmpty()) {
			return;
		}

		int now = server.getTickCount();
		for (Iterator<Pending> i = PENDING.values().iterator(); i.hasNext();) {
			Pending p = i.next();
			if (!p.mob().isAlive() || p.mob().isRemoved() || !p.player().isAlive()) {
				i.remove();
			} else if (now >= p.due()) {
				i.remove();
				land(p);
			}
		}
	}

	private static void land(final Pending p) {
		if (!(p.mob().level() instanceof ServerLevel level) || p.player().level() != level) {
			return;
		}

		if (!p.mob().isWithinMeleeAttackRange(p.player())) {
			UKPassthrough.LOG.info("mob {}'s hit missed: V1 was out of its reach when it landed", p.mob().getId());
			return;
		}

		landing = true;
		try {
			p.land().run();
		} finally {
			landing = false;
		}
	}

	public static boolean parried(final int id) {
		return PENDING.remove(id) != null;
	}

	public static boolean interrupted(final int id) {
		return PENDING.remove(id) != null;
	}
}
