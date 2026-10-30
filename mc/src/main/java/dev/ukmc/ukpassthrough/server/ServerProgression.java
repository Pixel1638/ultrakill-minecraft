package dev.ukmc.ukpassthrough.server;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import dev.ukmc.ukpassthrough.UKPassthrough;
import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.LevelResource;

/**
 * Progression Mode's progress, kept by the world on the server (round 28; round 34: per player, so everyone on a shared world has their
 * own). Each player's P and the weapons they bought are in the world's folder: the host's (or a single player's) in
 * {@code ukpassthrough_progression.json} as before round 34, everyone else's in {@code ukpassthrough_progression/<their id>.json}. The
 * first time the mode is on for a player in a world it starts there from nothing. The client says whether the mode is on (its "state":
 * "prog", "pxp"); while it is, experience orbs' points (after Mending) become P instead of experience ({@link #take}), each sale at
 * ULTRAKILL's terminal comes as {"t":"spend","cost":P,"gear":name,"seq":n}, and the progress goes back to the client as
 * {"t":"progress","p":P,"gear":[...],"gain":P just gained,"ack":the last sale's seq}. Server thread.
 */
public final class ServerProgression {
	private static final String FILE = "ukpassthrough_progression.json";
	private static final String FOLDER = "ukpassthrough_progression";
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	/** Saved this long after the last change (ticks; experience comes in many small orbs). */
	private static final int SAVE_AFTER_TICKS = 20;

	/** One player's progress in this world: its P and the weapons bought (ULTRAKILL's gear names, "rev0" to "rock2"), as saved. */
	static final class State {
		long p;
		List<String> gear = new ArrayList<>();
	}

	/** A player's progress while it's in use, and what's waiting to be saved and sent. */
	private static final class Open {
		State state;
		boolean dirty;
		int changedAt;
		boolean sendPending;
		long gained;
		int ack;
	}

	private static final Map<UUID, Open> OPEN = new HashMap<>();

	private ServerProgression() {
	}

	public static void register() {
		ServerTickEvents.END_SERVER_TICK.register(ServerProgression::tick);
		// Save and Quit, or the server stopping: saved now (round 29b, the user's "make sure progression mode data saves in the world")
		ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
			for (ServerPlayer player : server.getPlayerList().getPlayers()) {
				save(player);
			}

			OPEN.clear();
		});
	}

	/** The player's client turned the mode on or off. */
	static void modeChanged(final ServerPlayer player, final boolean on) {
		if (!on) {
			save(player);
			OPEN.remove(player.getUUID());
			return;
		}

		Open open = new Open();
		open.state = load(file(player));
		if (open.state == null) {
			// the first time in this world: no guns, no P
			open.state = new State();
			open.dirty = true;
			UKPassthrough.LOG.info("progression: started in this world for {} (no guns, 0 P)", player.getPlainTextName());
		} else {
			UKPassthrough.LOG.info("progression: {}'s progress in this world loaded ({} P, bought {})", player.getPlainTextName(), open.state.p, open.state.gear);
		}

		open.sendPending = true;
		OPEN.put(player.getUUID(), open);
	}

	/** PlayerMixin: an orb's points (after Mending), taken as P while the mode is on for {@code player} (true: the player doesn't get them). */
	public static boolean take(final ServerPlayer player, final int points) {
		V1Players.V1 v1 = V1Players.find(player);
		Open open = OPEN.get(player.getUUID());
		if (v1 == null || !v1.progression || open == null) {
			return false;
		}

		long p = (long) points * Math.max(0, v1.pPerXp);
		open.state.p += p;
		open.gained += p;
		changed(player, open);
		return true;
	}

	static void onSpend(final ServerPlayer player, final JsonObject m) {
		long cost = m.has("cost") ? m.get("cost").getAsLong() : 0L;
		String gear = m.has("gear") && !m.get("gear").isJsonNull() ? m.get("gear").getAsString() : null;
		Open open = OPEN.get(player.getUUID());
		if (open == null) {
			return;
		}

		open.state.p = Math.max(0L, open.state.p - Math.max(0L, cost));
		if (gear != null && !open.state.gear.contains(gear)) {
			open.state.gear.add(gear);
		}

		open.ack = m.has("seq") ? m.get("seq").getAsInt() : open.ack;
		changed(player, open);
		UKPassthrough.LOG.info("progression: {} bought {} at ULTRAKILL's terminal for {} P", player.getPlainTextName(), gear, cost);
	}

	/** Development (the dev demo): the player's progress in this world forgotten, its file deleted, so the mode starts here anew. */
	static void forget(final ServerPlayer player) {
		Path path = file(player);
		try {
			Files.deleteIfExists(path);
		} catch (IOException e) {
			UKPassthrough.LOG.warn("couldn't delete {}: {}", path, e.toString());
		}

		Open open = OPEN.get(player.getUUID());
		if (open != null) {
			open.state = new State();
			changed(player, open);
		}
	}

	private static void changed(final ServerPlayer player, final Open open) {
		open.dirty = true;
		open.changedAt = player.level().getServer().getTickCount();
		open.sendPending = true;
	}

	/** Every server tick: progress sent when it changed (once a tick at most), saved once it settles. */
	private static void tick(final MinecraftServer server) {
		if (OPEN.isEmpty()) {
			return;
		}

		int now = server.getTickCount();
		for (Map.Entry<UUID, Open> e : OPEN.entrySet()) {
			ServerPlayer player = server.getPlayerList().getPlayer(e.getKey());
			Open open = e.getValue();
			if (player == null) {
				continue;
			}

			if (open.sendPending) {
				open.sendPending = false;
				JsonObject m = ServerLink.type("progress");
				m.addProperty("p", open.state.p);
				JsonArray gear = new JsonArray();
				open.state.gear.forEach(gear::add);
				m.add("gear", gear);
				m.addProperty("gain", open.gained);
				m.addProperty("ack", open.ack);
				open.gained = 0L;
				ServerLink.send(player, m);
			}

			if (open.dirty && now - open.changedAt > SAVE_AFTER_TICKS) {
				save(player);
			}
		}
	}

	/** The player left: its progress saved and let go. */
	static void left(final ServerPlayer player) {
		save(player);
		OPEN.remove(player.getUUID());
	}

	/** The player's progress to its file if it changed. */
	private static void save(final ServerPlayer player) {
		Open open = OPEN.get(player.getUUID());
		if (open == null || !open.dirty) {
			return;
		}

		open.dirty = false;
		Path path = file(player);
		try {
			Files.createDirectories(path.getParent());
			Path tmp = path.resolveSibling(path.getFileName() + ".tmp");
			try (Writer w = Files.newBufferedWriter(tmp)) {
				w.write(GSON.toJson(open.state));
			}

			Files.move(tmp, path, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
		} catch (IOException e) {
			UKPassthrough.LOG.warn("couldn't save {}: {}", path, e.toString());
		}
	}

	/** The host of its own world (or the one player in single-player) keeps the file from before round 34; everyone else one of their own. */
	private static Path file(final ServerPlayer player) {
		MinecraftServer server = player.level().getServer();
		Path root = server.getWorldPath(LevelResource.ROOT);
		return !server.isDedicatedServer() && server.isSingleplayerOwner(player.nameAndId()) ? root.resolve(FILE) : root.resolve(FOLDER).resolve(player.getUUID() + ".json");
	}

	private static State load(final Path path) {
		if (!Files.isRegularFile(path)) {
			return null;
		}

		try (Reader r = Files.newBufferedReader(path)) {
			State loaded = GSON.fromJson(r, State.class);
			if (loaded != null && loaded.gear == null) {
				loaded.gear = new ArrayList<>();
			}

			return loaded;
		} catch (IOException | JsonParseException e) {
			UKPassthrough.LOG.warn("couldn't read {} ({}): this progression starts again", path, e.toString());
			return null;
		}
	}
}
