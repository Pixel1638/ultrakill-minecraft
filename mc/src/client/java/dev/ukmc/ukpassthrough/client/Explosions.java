package dev.ukmc.ukpassthrough.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.ukmc.ukpassthrough.server.ServerExplosions;
import java.util.Optional;
import net.minecraft.world.phys.Vec3;

/**
 * Explosions between the two games (stage 6; uk/src/Explosions.cs on the other side), the client's side:
 * <ul>
 * <li>ULTRAKILL's explosions ({"t":"boom","b":[x, y, z, radius, ...],"k":[kind, ...]}, the radius in blocks) go to the server with each
 * one's power and its rule on blocks from this player's balance settings ({"t":"boom","b":[x, y, z, power, breaks, ...],"k":[...]}),
 * where they break Minecraft's blocks as its TNT does (server.ServerExplosions, round 34). The broken blocks go back to ULTRAKILL as any
 * block change does ({@link BlockStream}), and become a hole V1 can walk into.</li>
 * <li>Each {@link Kind} of explosion (rockets, cores, the Knuckleblaster's blast and so on) has its own size there and its own rule for
 * the toughest blocks it breaks (round 30's balance settings, the user's "changing what explodes certain materials"): like TNT (the
 * default), or up to a pickaxe's level, every block within it as easy as dirt and none past it.</li>
 * <li>Minecraft's own explosions (creepers, TNT, beds) push the player; while V1 drives that push goes to V1
 * ({"t":"push","v":[x, y, z]}, blocks a tick). Their damage already reaches V1 as any damage does.</li>
 * </ul>
 */
public final class Explosions {
	/**
	 * Minecraft's explosion power for each block of ULTRAKILL's radius. An explosion's rays carry about the power in blocks
	 * through air, but lose it quickly in blocks: at 1, ULTRAKILL's sphere is roughly what goes in dirt, and stone near
	 * the middle.
	 */
	private static final float POWER_PER_BLOCK = 1.0F;
	/** The toughest blocks an explosion breaks: by the pickaxe a block needs, or like TNT (by blast resistance). */
	static final int NOTHING = ServerExplosions.NOTHING, SOFT = ServerExplosions.SOFT, STONE = ServerExplosions.STONE, LIKE_TNT = ServerExplosions.LIKE_TNT;

	/**
	 * The kinds of ULTRAKILL explosion, as uk/src/Explosions.cs tells them apart, by the key it sends and the settings use: each one's
	 * size on Minecraft's blocks by default ({@link #size}; the Knuckleblaster's blast a quarter, round 29: "far less damage to terrain").
	 */
	enum Kind {
		ROCKET("rocket", 1.0), CANNONBALL("cannonball", 1.0), CORE("core", 1.0), PUMP("pump", 1.0), HAMMER("hammer", 1.0), KNUCKLEBLASTER("knuckle", 0.25),
		MALICIOUS("malicious", 1.0), ENEMY("enemy", 1.0), OTHER("other", 1.0);

		private final String key;
		private final double size;

		Kind(final String key, final double size) {
			this.key = key;
			this.size = size;
		}

		String key() {
			return this.key;
		}

		double size() {
			return this.size;
		}

		static Kind of(final String key) {
			for (Kind k : values()) {
				if (k.key.equals(key)) {
					return k;
				}
			}

			return OTHER;
		}
	}

	private Explosions() {
	}

	/** From the link thread. */
	static void onBoom(final JsonObject m) {
		JsonArray b = m.getAsJsonArray("b");
		JsonArray k = m.getAsJsonArray("k");
		if (b == null) {
			return;
		}

		ModSettings.Values v = ModSettings.get();
		JsonArray out = new JsonArray();
		JsonArray kinds = new JsonArray();
		for (int i = 0, n = 0; i + 3 < b.size(); i += 4, n++) {
			Kind kind = Kind.of(k != null && n < k.size() ? k.get(n).getAsString() : null);
			float power = Math.min((float) (b.get(i + 3).getAsDouble() * v.boomSize(kind)) * POWER_PER_BLOCK, ServerExplosions.MOST_POWER);
			if (power <= 0.0F) {
				continue;
			}

			out.add(b.get(i));
			out.add(b.get(i + 1));
			out.add(b.get(i + 2));
			out.add(Math.round(power * 1000.0F) / 1000.0F);
			out.add(Math.clamp(v.boomBreaks(kind), NOTHING, LIKE_TNT));
			kinds.add(kind.key());
		}

		if (out.isEmpty()) {
			return;
		}

		JsonObject message = UkLink.type("boom");
		message.add("b", out);
		message.add("k", kinds);
		ServerLink.send(message);
	}

	/** Client thread, after Minecraft handled an explosion packet (ClientPacketListenerMixin). */
	public static void onMinecraftExplosion(final Optional<Vec3> knockback) {
		if (knockback.isEmpty() || !Control.driving()) {
			return;
		}

		PlayerRules.push(knockback.get(), "a Minecraft explosion pushed the player");
	}
}
