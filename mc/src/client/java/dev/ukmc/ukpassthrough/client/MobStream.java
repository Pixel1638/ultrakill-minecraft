package dev.ukmc.ukpassthrough.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.ukmc.ukpassthrough.Knocked;
import dev.ukmc.ukpassthrough.UkEnemy;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/**
 * The living things around the player go to ULTRAKILL every tick (20 a second), where each becomes an
 * invisible enemy V1 can hit: {"t":"mobs","m":[id, x, y, z, width, height, eye height, health, flags, ...]}, feet
 * position in blocks. Dying mobs come with health 0 until they're gone. Flags: 1 = on fire (it then lights ULTRAKILL's
 * gasoline), 2 = the Feedbacker uses it instead of hitting it ({@link Punches#usable}), 4 = in the air off its feet (round 33:
 * jumping, falling, launched or pulled; not one that flies, swims, climbs or rides), which ULTRAKILL's rockets go off bigger on, as
 * on its own enemies in the air, 8 = another player (round 34: only where players may hurt each other, since round 36 where both have
 * the PvP setting on and the server's pvp rule allows it; the Whiplash pulls V1 to it, as to a heavy mob), 16 = another player's
 * ULTRAKILL enemy (round 35: its entity here; ULTRAKILL draws the enemy there and V1's hits on it go to that player's ULTRAKILL), 32 =
 * another player ULTRAKILL's enemies may go for (round 35: whose V1 drives it, listed where players can't hurt each other too; since
 * round 37 every other player, Steve too), 64 =
 * this player and that one can't hurt each other (V1's own hits on it do nothing, and the coin's ricochet leaves it alone). Client
 * thread.
 */
final class MobStream {
	/** About as far as V1 can reliably hit something. */
	private static final double RANGE = 48.0;
	private static boolean sentAny;

	private MobStream() {
	}

	static void tick(final Minecraft minecraft) {
		UkLink link = UkLink.get();
		if (!link.connected() || minecraft.level == null || minecraft.player == null) {
			sentAny = false;
			return;
		}

		// another player, whether its V1 drives it or (round 37) it plays as Steve: for ULTRAKILL's enemies to go for, and V1's weapons where
		// this one and it may hurt each other (round 36: both have PvP on); ULTRAKILL's enemies' entities: only other players' (round 35;
		// this player's ULTRAKILL has its own)
		List<LivingEntity> mobs = minecraft.level.getEntitiesOfClass(LivingEntity.class, minecraft.player.getBoundingBox().inflate(RANGE),
			e -> (e instanceof Player p ? p != minecraft.player && !p.isSpectator() && !p.isCreative() && !p.isDeadOrDying() && !Others.dead(p.getId())
				: !(e instanceof ArmorStand) && (!(e instanceof UkEnemy) || UkEnemies.ghost(e.getId()))) && !e.isRemoved());
		if (mobs.isEmpty() && !sentAny) {
			return;
		}

		JsonArray m = new JsonArray();
		for (LivingEntity e : mobs) {
			boolean player = e instanceof Player;
			// another player's stand-in goes on the V1 ULTRAKILL draws for it (Others), where its client last put it
			Vec3 at = player ? Others.feet(e.getId()) : null;
			m.add(e.getId());
			m.add(round(at != null ? at.x : e.getX()));
			m.add(round(at != null ? at.y : e.getY()));
			m.add(round(at != null ? at.z : e.getZ()));
			m.add(e.getBbWidth());
			m.add(e.getBbHeight());
			m.add(e.getEyeHeight());
			m.add(e.isDeadOrDying() ? 0.0F : e.getHealth());
			boolean ghost = e instanceof UkEnemy;
			m.add((e.isOnFire() && !ghost ? 1 : 0) | (!player && !ghost && Punches.usable(e, minecraft.player) ? 2 : 0) | (!player && !ghost && Knocked.inAir(e.getId()) ? 4 : 0)
				| (player ? 8 : 0) | (ghost ? 16 : 0) | (player ? 32 : 0) | (player && !ServerLink.pvpWith(e.getId()) ? 64 : 0));
		}

		JsonObject message = UkLink.type("mobs");
		message.add("m", m);
		link.send(message);
		// one empty list after the last mob goes, then quiet
		sentAny = !mobs.isEmpty();
	}

	private static double round(final double v) {
		return Math.round(v * 1000.0) / 1000.0;
	}
}
