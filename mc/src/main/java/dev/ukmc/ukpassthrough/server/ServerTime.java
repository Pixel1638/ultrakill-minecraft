package dev.ukmc.ukpassthrough.server;

import com.google.gson.JsonObject;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

public final class ServerTime {
	private ServerTime() {
	}

	public static void register() {
		ServerTickEvents.END_SERVER_TICK.register(ServerTime::tick);
	}

	static void onFreeze(final ServerPlayer player, final JsonObject m) {
		// ServerTickRateManager (/tick) появился только в Minecraft 1.20.3
	}

	static void onRate(final ServerPlayer player, final JsonObject m) {
		// ServerTickRateManager (/tick) появился только в Minecraft 1.20.3
	}

	static void left(final ServerPlayer player) {
	}

	private static void tick(final MinecraftServer server) {
	}
}
