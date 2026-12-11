package dev.ukmc.ukpassthrough.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.ukmc.ukpassthrough.UKPassthrough;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.chat.Component;

/**
 * Progression Mode (round 28, the user's request: "when this is on, all guns will be taken away and your ultrakill P will be reset to 0
 * (only in the mod). and then, from this point on, when you pickup minecraft exp it will turn into ultrakill p"). Asked, the user chose:
 * progress kept per world, experience becoming P only (not Minecraft experience), a weapon's alternate free once its three variants
 * are owned, and the arms kept. The world keeps each player's progress (its P and the weapons bought) on the server (round 34:
 * server.ServerProgression, per player); the first time the mode is on in a world it starts there from nothing. The client says whether
 * the mode is on (ServerLink's "state"), and the server sends the progress back whenever it changes ({"t":"progress","p","gear","gain",
 * "ack"}). ULTRAKILL gets it as {"t":"progress","on":bool,"p":P,"gear":[...],"spent":n} (uk/src/Progression.cs): its guns are only the
 * ones bought, its terminal shows this P and sells for it, and each sale comes back as {"t":"spend","cost":P,"gear":name}, which goes
 * to the server numbered; "spent" counts the sales on this ULTRAKILL connection the server has taken in, so ULTRAKILL knows which of its
 * own it can forget. Experience orbs' points (after Mending) become P while the mode is on: {@link #P_PER_XP} each, or as the balance
 * settings say (round 30). Client thread, unless said otherwise.
 */
final class Progression {
	/**
	 * ULTRAKILL's P for a point of Minecraft experience: a zombie's 5 points give 1,000 P. The first gun (the Piercer, 2,500 P here) takes
	 * three kills, ULTRAKILL's own variants (7,500 to 100,000 P) from a few to a hundred, the whole arsenal (about 600,000 P) some hours
	 * of fighting and mining (an Ender Dragon's 12,000 points would buy it all).
	 */
	static final int P_PER_XP = 200;

	/** The server thread (sales) and the link thread change these too. */
	private static final Object LOCK = new Object();
	/** This world's progress as the server last sent it, or null until it has (or while the mode is off). */
	private static long p;
	private static List<String> gear;
	/** The sales sent to the server (numbered from 1 for as long as the game runs), and the last one it took in. */
	private static int spendSeq;
	private static int acked;
	/** {@link #spendSeq} when ULTRAKILL last connected: its "spent" counts from there. */
	private static int spendSeqAtConnect;
	private static boolean sendPending;
	private static int sentGeneration = -1;
	private static boolean sentOn;
	private static ClientPacketListener connection;
	/** P from experience not shown yet. */
	private static long gained;

	private Progression() {
	}

	/** From the server: this player's progress in this world. */
	static void onProgress(final JsonObject m) {
		synchronized (LOCK) {
			p = m.get("p").getAsLong();
			gear = new ArrayList<>();
			m.getAsJsonArray("gear").forEach(e -> gear.add(e.getAsString()));
			gained += m.has("gain") ? m.get("gain").getAsLong() : 0L;
			acked = m.has("ack") ? m.get("ack").getAsInt() : acked;
			sendPending = true;
		}
	}

	/** From the link thread: {"t":"spend","cost":P,"gear":name}, a weapon bought at ULTRAKILL's terminal. */
	static void onSpend(final JsonObject m) {
		JsonObject out = m.deepCopy();
		synchronized (LOCK) {
			out.addProperty("seq", ++spendSeq);
		}

		ServerLink.send(out);
		UKPassthrough.LOG.info("progression: {} bought at ULTRAKILL's terminal for {} P", m.has("gear") ? m.get("gear") : "?", m.has("cost") ? m.get("cost") : "?");
	}

	/** Whether the world's progress is in use (the mode on, and the server sent it). */
	static boolean active() {
		synchronized (LOCK) {
			return ModSettings.get().progression && gear != null;
		}
	}

	/** This world's P, for the menu and /uk (0 without progress). */
	static long p() {
		synchronized (LOCK) {
			return gear == null ? 0L : p;
		}
	}

	/** Every client tick: the progress sent to ULTRAKILL when it changes, and P gained shown. */
	static void tick(final Minecraft minecraft) {
		boolean on = ModSettings.get().progression;
		synchronized (LOCK) {
			if (minecraft.getConnection() != connection || !on) {
				// another world, or the mode off: the server sends the progress (again) once the mode is on there
				connection = minecraft.getConnection();
				gear = null;
				gained = 0L;
			}
		}

		UkLink link = UkLink.get();
		boolean connected = link != null && link.connected();
		if (connected && link.generation() != sentGeneration) {
			sentGeneration = link.generation();
			synchronized (LOCK) {
				spendSeqAtConnect = spendSeq;
			}

			sendPending = true;
		}

		boolean active = active();
		if (connected && (sendPending || active != sentOn)) {
			sendPending = false;
			sentOn = active;
			link.send(message(active));
		}

		long shown;
		synchronized (LOCK) {
			shown = gained;
			gained = 0L;
		}

		if (shown > 0L && minecraft.player != null) {
			minecraft.player.displayClientMessage(Component.literal(String.format(Locale.ROOT, "+%d ", shown)).append(Component.literal("P").withStyle(ChatFormatting.RED)), true);
				.append(Component.literal(String.format(Locale.ROOT, "  (%,d P)", p())).withStyle(ChatFormatting.GRAY)));
		}
	}

	private static JsonObject message(final boolean active) {
		JsonObject m = UkLink.type("progress");
		m.addProperty("on", active);
		synchronized (LOCK) {
			if (active) {
				m.addProperty("p", p);
				JsonArray g = new JsonArray();
				gear.forEach(g::add);
				m.add("gear", g);
			}

			m.addProperty("spent", Math.max(0, acked - spendSeqAtConnect));
		}

		return m;
	}

	/** Development (the dev demo): this world's progress forgotten on the server, so the mode starts here anew. */
	static void forget() {
		ServerLink.send(UkLink.type("progforget"));
		synchronized (LOCK) {
			sendPending = true;
		}
	}
}
