package dev.ukmc.ukpassthrough.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;

/**
 * Damage between the two games, the client's side (the server's is server.ServerHits, round 34):
 * <ul>
 * <li>V1's hits on mobs ({"t":"hit","h":hit id,"id":mob,"dmg":ULTRAKILL damage,"head":bool,"explosion":bool} from ULTRAKILL) go to the
 * server ({"t":"hit",...,"dmg":Minecraft damage,"push":[blocks a tick]}), scaled by {@link #MOB_DAMAGE} and this player's settings,
 * where they hurt the real mob as the player's attack, so drops and experience work. The answer ({"t":"hitres","h","id","hp","dead"})
 * comes back from the server and is when ULTRAKILL counts style and kills. ULTRAKILL's fire (a burning enemy takes a fire hit twice a
 * second, and burning gasoline hurts what stands in it) is fire damage from the player, which sets the mob alight there too.</li>
 * <li>The Whiplash pulling a mob ({"t":"pull","id":mob,"to":[V1's camera]}) goes to the server, which moves the real mob towards V1.</li>
 * <li>The player's damage while V1 drives (the server's PlayerMixin) comes back as {"t":"hurt","amt":Minecraft health,...} and goes to
 * ULTRAKILL as {"t":"hurt","dmg":V1 hit points,"src":the entity that hit or -1,"proj":whether that was a projectile,"nonlethal":poison's},
 * scaled by {@link #V1_DAMAGE} and the damage taken setting.</li>
 * <li>A push without damage ({"t":"launch","id":mob,"f":[force]}: the ground slam's shockwave) goes to the server, which moves the mob
 * as a hit's force does (round 16), and is seen here at once ({@link Launches}, round 18).</li>
 * <li>A hit from one of ULTRAKILL's own enemies (hitter "enemy", "by": its id) is that enemy's mob attack on the server, from its
 * entity there, on V1's scale ({@link #MOB_DAMAGE}) times the balance settings' share (round 18, round 30).</li>
 * </ul>
 * Strength and Weakness on the player, a mob's windup on V1, a strike of Minecraft's own weapon in V1's hand and a splatter are the
 * server's, and come back as messages ULTRAKILL takes as they are (ServerLink).
 */
final class MobHits {
	/** A revolver shot does 1 in ULTRAKILL: 10 here, so two body shots or one headshot kill a zombie. */
	static final float MOB_DAMAGE = 10.0F;
	/** V1 has 100 hit points against Steve's 20: a zombie's 3 becomes 15. */
	static final float V1_DAMAGE = 5.0F;
	/**
	 * ULTRAKILL's hit force (here in blocks) to a push in blocks per tick. An enemy's knockback there is force/1000
	 * units a second: an explosion (50000) launches it at 25 blocks a second, a nail (3000) nudges it.
	 */
	private static final double PUSH = 1.0 / 20000.0;
	private static final double MAX_PUSH = 1.5;

	private MobHits() {
	}

	/** From the link thread. */
	static void onHit(final JsonObject m) {
		String hitter = m.has("hitter") ? m.get("hitter").getAsString() : "";
		boolean enemy = "enemy".equals(hitter);
		// V1's weapons as hard as the settings say (round 25), ULTRAKILL's own enemies' hits on V1's scale times their balance setting (round 30)
		float base = m.get("dmg").getAsFloat() * MOB_DAMAGE * (float) (enemy ? ModSettings.get().enemyDamage : ModSettings.get().v1Damage);
		JsonObject out = UkLink.type("hit");
		out.add("h", m.get("h"));
		out.add("id", m.get("id"));
		out.addProperty("dmg", base);
		out.addProperty("explosion", m.has("explosion") && m.get("explosion").getAsBoolean());
		out.addProperty("fire", "fire".equals(hitter));
		out.addProperty("parry", m.has("parry") && m.get("parry").getAsBoolean());
		if (enemy) {
			// one of ULTRAKILL's own enemies (its id, or 0 if ULTRAKILL couldn't tell which)
			out.addProperty("enemy", true);
			out.addProperty("by", m.has("by") ? m.get("by").getAsInt() : 0);
			if (m.has("v1")) {
				// on another player's V1 (round 35): what it would do to V1 in this ULTRAKILL; that player's settings scale it there
				out.add("v1", m.get("v1"));
			}
		}

		Vec3 push = force(m);
		if (push.lengthSqr() > 1.0E-8) {
			out.add("push", ServerLink.array(push));
		}

		ServerLink.send(out);
	}

	/**
	 * ULTRAKILL's force ("f", in blocks) as a push in blocks a tick, at most {@link #MAX_PUSH} across and as much up or down: a
	 * rocket beside a mob pushes it away about as hard as it lifts it, and one cap for both took most of the lift away (round 16).
	 * Both times the balance settings' knockback (round 30).
	 */
	static Vec3 force(final JsonObject m) {
		double knockback = Math.clamp(ModSettings.get().knockback, 0.0, 5.0);
		if (!m.has("f") || knockback <= 0.0) {
			return Vec3.ZERO;
		}

		JsonArray f = m.getAsJsonArray("f");
		Vec3 push = new Vec3(f.get(0).getAsDouble(), f.get(1).getAsDouble(), f.get(2).getAsDouble()).scale(PUSH * knockback);
		double most = MAX_PUSH * knockback;
		double across = Math.sqrt(push.x * push.x + push.z * push.z);
		double keep = across > most ? most / across : 1.0;
		return new Vec3(push.x * keep, Math.max(-most, Math.min(most, push.y)), push.z * keep);
	}

	/** From the link thread: {"t":"launch","id":mob,"f":[force]}, a push without damage (the ground slam's shockwave). */
	static void onLaunch(final JsonObject m) {
		long heard = System.currentTimeMillis();
		int id = m.get("id").getAsInt();
		Vec3 push = force(m);
		if (push.lengthSqr() <= 1.0E-4) {
			return;
		}

		// seen going up now, not when the server next sends where the mob is (Launches)
		Minecraft.getInstance().execute(() -> Launches.show(id, push, heard));
		JsonObject out = UkLink.type("launch");
		out.addProperty("id", id);
		out.add("push", ServerLink.array(push));
		out.addProperty("heard", heard);
		ServerLink.send(out);
	}

	/** From the link thread: the Whiplash pulls a mob towards V1's camera. */
	static void onPull(final JsonObject m) {
		JsonObject out = UkLink.type("pull");
		out.add("id", m.get("id"));
		out.add("to", m.getAsJsonArray("to"));
		ServerLink.send(out);
	}

	/** From the server: the player's damage, for V1 (poison's can't kill it). */
	static void hurtV1(final JsonObject s) {
		float amount = s.get("amt").getAsFloat();
		boolean projectile = s.has("proj") && s.get("proj").getAsBoolean();
		int src = s.get("src").getAsInt();
		if (projectile) {
			// it can still be parried for a moment (see Shots.cs): then a copy of it flies back
			Projectiles.hitPlayer(src, s.has("ptype") ? s.get("ptype").getAsString() : null);
		}

		JsonObject m = UkLink.type("hurt");
		m.addProperty("dmg", Math.round(Math.min(amount * V1_DAMAGE * (float) ModSettings.get().damageTaken, 1000.0F)));
		m.add("type", s.get("type"));
		m.add("explosion", s.get("explosion"));
		m.addProperty("src", src);
		m.addProperty("proj", projectile);
		if (s.has("nonlethal") && s.get("nonlethal").getAsBoolean()) {
			m.addProperty("nonlethal", true);
		}

		UkLink.get().send(m);
	}
}
