package dev.ukmc.ukpassthrough.client;

import com.google.gson.JsonObject;
import net.minecraft.client.Minecraft;

final class HitStops {
	private static final long LONGEST = 1000L;

	private static volatile long until;
	private static boolean frozen;
	static volatile boolean off;

	private HitStops() {
	}

	static void onStop(final JsonObject m) {
		long ms = Math.max(0L, Math.min(m.get("ms").getAsLong(), LONGEST));
		if (off || ms <= 0L) {
			return;
		}

		long end = System.nanoTime() + ms * 1_000_000L;
		if (end > until) {
			until = end;
		}

		Minecraft.getInstance().execute(() -> frame(Minecraft.getInstance()));
	}

	static void frame(final Minecraft minecraft) {
		boolean wanted = until != 0L && System.nanoTime() < until && Control.driving() && minecraft.level != null;
		if (wanted == frozen) {
			return;
		}

		if (wanted) {
			frozen = true;
			freezeServer(true);
			return;
		}

		until = 0L;
		frozen = false;
		freezeServer(false);
	}

	private static void freezeServer(final boolean on) {
		JsonObject m = UkLink.type("freeze");
		m.addProperty("on", on);
		ServerLink.send(m);
	}

	static boolean frozen() {
		return frozen;
	}
}
