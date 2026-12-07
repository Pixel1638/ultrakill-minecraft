package dev.ukmc.ukpassthrough.server;

import com.google.gson.JsonObject;
import dev.ukmc.ukpassthrough.UKPassthrough;
import dev.ukmc.ukpassthrough.mixin.AbstractArrowAccessor;
import dev.ukmc.ukpassthrough.mixin.ProjectileAccessor;
import dev.ukmc.ukpassthrough.mixin.ShulkerBulletAccessor;
import java.util.Locale;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ShulkerBullet;
import net.minecraft.world.phys.Vec3;

public final class ServerParries {
	private static final double MIN_SPEED = 2.5;
	private static final double MAX_SPEED = 5.0;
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
			ResourceLocation key = ResourceLocation.tryParse(m.get("type").getAsString());
			type = key != null ? BuiltInRegistries.ENTITY_TYPE.getOptional(key).orElse(null) : null;
		}

		parry(player, id, dir.normalize(), type, boost);
	}

	private static void parry(final ServerPlayer player, final int id, final Vec3 aim, final EntityType<?> type, final boolean boost) {
		ServerLevel level = player.serverLevel();
		Entity entity = level.getEntity(id);
		if (entity instanceof Projectile p && !(p instanceof AbstractArrow a && ((AbstractArrowAccessor) a).ukpassthrough$isInGround())) {
			double speed = Math.max(MIN_SPEED, Math.min(MAX_SPEED, p.getDeltaMovement().length() * 2.0));
			p.setOwner(player);
			p.setDeltaMovement(aim.scale(speed));
			p.hasImpulse = true;
			sentBack(p);
			if (boost) {
				int now = level.getServer().getTickCount();
				UKPassthrough.boosted.values().removeIf(until -> now > until);
				UKPassthrough.boosted.put(id, now + BOOSTED_TICKS);
			}

			UKPassthrough.LOG.info("{} {} sent {} at {} blocks a tick", boost ? "projectile boost" : "parry", EntityType.getKey(p.getType()), id, boost ? "where V1 aims" : "back",
					String.format(Locale.ROOT, "%.1f", speed));
			return;
		}

		if (entity != null && !(entity instanceof net.minecraft.world.entity.player.Player)) {
			entity.discard();
		}

		Entity copy = type != null ? type.create(level) : null;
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
			((ShulkerBulletAccessor) bullet).ukpassthrough$setFinalTarget(null);
		}
	}

	public static void boostedHit(final ServerPlayer player, final Projectile p, final Vec3 at) {
		Vec3 d = p.getDeltaMovement().lengthSqr() > 1.0E-6 ? p.getDeltaMovement().normalize() : new Vec3(0.0, 1.0, 0.0);
		JsonObject m = ServerLink.type("boostboom");
		m.add("p", ServerLink.array(at));
		m.add("d", ServerLink.array(d));
		ServerLink.send(player, m);
		UKPassthrough.LOG.info("projectile boost: {} {} hit at {}: ULTRAKILL's explosion there", EntityType.getKey(p.getType()), p.getId(),
				String.format(Locale.ROOT, "%.1f %.1f %.1f", at.x, at.y, at.z));
	}
}
