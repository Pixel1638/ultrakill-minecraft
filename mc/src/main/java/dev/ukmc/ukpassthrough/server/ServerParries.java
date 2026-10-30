package dev.ukmc.ukpassthrough.server;

import com.google.gson.JsonObject;
import dev.ukmc.ukpassthrough.UKPassthrough;
import dev.ukmc.ukpassthrough.mixin.AbstractArrowAccessor;
import dev.ukmc.ukpassthrough.mixin.ProjectileAccessor;
import dev.ukmc.ukpassthrough.mixin.ShulkerBulletAccessor;
import java.util.Locale;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityReference;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ShulkerBullet;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.phys.Vec3;

/**
 * V1's parries on the server (round 34: the server's half of the client's Projectiles, for whichever player sent it). A parry
 * ({"t":"parry","id":n,"d":[V1's aim],"type":the projectile's kind,"boost":bool}) turns the projectile along the aim, twice as fast,
 * and makes it the player's, so whatever it hits counts as the player's (a ghast's fireball goes back as when Steve hits it; a parried
 * ender pearl takes the player where it lands). A shulker bullet stops steering for its target. The player's own is boosted, as
 * ULTRAKILL's projectile boost: what it hurts goes to that player's ULTRAKILL for blood and "PROJECTILE BOOST" (UKPassthrough.boosted).
 * If it hit the player in the moment before the parry arrived, a projectile of the same kind flies back from the player's eyes
 * instead. Server thread.
 */
public final class ServerParries {
	/** A parried projectile's speed in blocks per tick: twice what it had, within these (a full bow shot is 3). */
	private static final double MIN_SPEED = 2.5;
	private static final double MAX_SPEED = 5.0;
	/** How long (ticks) a boosted projectile's hits count as boosted. */
	private static final int BOOSTED_TICKS = 200;

	private ServerParries() {
	}

	static void onParry(final ServerPlayer player, final JsonObject m) {
		Vec3 dir = ServerLink.vec(m.getAsJsonArray("d"));
		if (dir.lengthSqr() < 1.0E-6) {
			return;
		}

		int id = m.get("id").getAsInt();
		boolean boost = ServerHits.flag(m, "boost");
		EntityType<?> type = null;
		if (m.has("type")) {
			Identifier key = Identifier.tryParse(m.get("type").getAsString());
			type = key == null ? null : BuiltInRegistries.ENTITY_TYPE.getOptional(key).orElse(null);
		}

		parry(player, id, dir.normalize(), type, boost);
	}

	private static void parry(final ServerPlayer player, final int id, final Vec3 aim, final EntityType<?> type, final boolean boost) {
		ServerLevel level = player.level();
		Entity entity = level.getEntity(id);
		if (entity instanceof Projectile p && !(p instanceof AbstractArrow a && ((AbstractArrowAccessor) a).ukpassthrough$isInGround())) {
			double speed = Mth.clamp(p.getDeltaMovement().length() * 2.0, MIN_SPEED, MAX_SPEED);
			p.deflect((projectile, by, random, hit) -> {
				projectile.setDeltaMovement(aim.scale(speed));
				projectile.needsSync = true;
			}, player, EntityReference.<Entity>of(player), true, Vec3.ZERO);
			sentBack(p);
			if (boost) {
				int now = level.getServer().getTickCount();
				UKPassthrough.boosted.values().removeIf(until -> until < now);
				UKPassthrough.boosted.put(id, now + BOOSTED_TICKS);
			}

			UKPassthrough.LOG.info("{}: {} {} sent {} at {} blocks a tick", boost ? "projectile boost" : "parry", EntityType.getKey(p.getType()), id, boost ? "where V1 aims" : "back",
				String.format(Locale.ROOT, "%.1f", speed));
			return;
		}

		// it hit the player a moment before the parry came (or stuck in a block right next to V1): a copy flies back
		if (entity != null && !(entity instanceof net.minecraft.world.entity.player.Player)) {
			entity.discard();
		}

		Entity copy = type == null ? null : type.create(level, EntitySpawnReason.TRIGGERED);
		if (!(copy instanceof Projectile p)) {
			UKPassthrough.LOG.info("parry: projectile {} is gone and nothing was sent back", id);
			return;
		}

		Vec3 from = player.getEyePosition().add(aim);
		p.setPos(from.x, from.y - p.getBbHeight() / 2.0, from.z);
		p.setOwner(player);
		p.setDeltaMovement(aim.scale(MIN_SPEED));
		sentBack(p);
		level.addFreshEntity(p);
		UKPassthrough.LOG.info("parry: {} {} was gone, a copy was sent back", EntityType.getKey(type), id);
	}

	private static void sentBack(final Projectile p) {
		((ProjectileAccessor) p).ukpassthrough$setLeftOwner(false);
		if (p instanceof AbstractArrow arrow) {
			arrow.setCritArrow(true);
		} else if (p instanceof ShulkerBullet bullet) {
			// it steers for its target every tick; without one it flies straight on
			((ShulkerBulletAccessor) bullet).ukpassthrough$setFinalTarget(null);
		}
	}

	/**
	 * ProjectileMixin: a projectile {@code player}'s V1 boosted hit something there: ULTRAKILL's explosion for it ({"t":"boostboom",
	 * "p":[x,y,z],"d":[its direction]}), as its own boosted projectiles explode (round 20b).
	 */
	public static void boostedHit(final ServerPlayer player, final Projectile p, final Vec3 at) {
		Vec3 d = p.getDeltaMovement().lengthSqr() > 1.0E-6 ? p.getDeltaMovement().normalize() : new Vec3(0.0, -1.0, 0.0);
		JsonObject m = ServerLink.type("boostboom");
		m.add("p", ServerLink.array(at));
		m.add("d", ServerLink.array(d));
		ServerLink.send(player, m);
		UKPassthrough.LOG.info("projectile boost: {} {} hit at {}: ULTRAKILL's explosion there", EntityType.getKey(p.getType()), p.getId(),
			String.format(Locale.ROOT, "%.1f %.1f %.1f", at.x, at.y, at.z));
	}
}
