package dev.ukmc.ukpassthrough.server;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

public final class Puppets {
	private static final double RANGE = 128.0;
	private static final int STALE_TICKS = 20;

	private record Pose(JsonObject pose, int tick) {
	}

	private static final Map<UUID, Pose> POSES = new HashMap<>();
	private static final Set<UUID> SENT_SOME = new HashSet<>();

	private Puppets() {
	}

	static void onPose(final ServerPlayer player, final JsonObject m) {
		if (!V1Players.driving(player) || !m.has("a")) {
			return;
		}

		POSES.put(player.getUUID(), new Pose(m.getAsJsonObject("a"), player.level().getServer().getTickCount()));
	}

	static void modeChanged(final ServerPlayer player) {
		if (!V1Players.driving(player)) {
			POSES.remove(player.getUUID());
		}
	}

	static void left(final ServerPlayer player) {
		POSES.remove(player.getUUID());
		SENT_SOME.remove(player.getUUID());
	}

	static void tick(final MinecraftServer server) {
		if (POSES.isEmpty() && SENT_SOME.isEmpty()) {
			return;
		}

		int now = server.getTickCount();
		POSES.values().removeIf(p -> now - p.tick() > STALE_TICKS);
		List<ServerPlayer> players = server.getPlayerList().getPlayers();
		for (ServerPlayer to : players) {
			if (!ServerLink.modded(to)) {
				continue;
			}

			JsonArray list = new JsonArray();
			for (ServerPlayer other : players) {
				Pose pose = POSES.get(other.getUUID());
				if (other == to || pose == null || other.level() != to.level() || other.distanceToSqr(to) > RANGE * RANGE || !V1Players.driving(other)) {
					continue;
				}

				JsonObject o = pose.pose().deepCopy();
				o.addProperty("id", other.getId());
				o.addProperty("name", other.getName().getString());
				o.addProperty("dead", V1Players.dead(other));
				list.add(o);
			}

			if (list.isEmpty() && !SENT_SOME.contains(to.getUUID())) {
				continue;
			}

			JsonObject m = ServerLink.type("others");
			m.add("o", list);
			ServerLink.send(to, m);
			if (list.isEmpty()) {
				SENT_SOME.remove(to.getUUID());
			} else {
				SENT_SOME.add(to.getUUID());
			}
		}
	}
}
