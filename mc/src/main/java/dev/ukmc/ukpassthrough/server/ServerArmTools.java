package dev.ukmc.ukpassthrough.server;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.ukmc.ukpassthrough.UKPassthrough;
import java.util.Locale;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

public final class ServerArmTools {
	private static final double CARRY_SHARE = 0.6;
	private static final double CARRY_SPEED = 3.0;
	private static final double THROW_MAX = 3.0;

	private ServerArmTools() {
	}

	static void onErase(final ServerPlayer player, final JsonObject m) {
		ServerLevel level = player.serverLevel();
		if (m.has("id")) {
			int id = m.get("id").getAsInt();
			Entity e = level.getEntity(id);
			if (e instanceof LivingEntity living && !(e instanceof Player) && living.isAlive()) {
				level.broadcastEntityEvent(living, (byte) 60);
				living.discard();
				UKPassthrough.LOG.info("V1's Sandbox arm: Destroy removed mob {} ({})", id, living.getType().toShortString());
			}

			return;
		}

		JsonArray p = m.getAsJsonArray("p");
		if (p == null) {
			return;
		}

		BlockPos pos = BlockPos.containing(p.get(0).getAsDouble(), p.get(1).getAsDouble(), p.get(2).getAsDouble());
		BlockState state = level.getBlockState(pos);
		if (state.isAir() || state.getDestroySpeed(level, pos) < 0.0F) {
			UKPassthrough.LOG.info("V1's Sandbox arm: Destroy at {} {} {}: {}", pos.getX(), pos.getY(), pos.getZ(), state.isAir() ? "nothing there" : "it can't be broken");
			return;
		}

		level.destroyBlock(pos, true, player);
		UKPassthrough.LOG.info("V1's Sandbox arm: Destroy broke {} at {} {} {}", state.getBlock().getDescriptionId(), pos.getX(), pos.getY(), pos.getZ());
	}

	static void onCarry(final ServerPlayer player, final JsonObject m) {
		int id = m.get("id").getAsInt();
		Vec3 target = ServerLink.vec(m.getAsJsonArray("to"));
		boolean drop = ServerHits.flag(m, "drop");
		JsonArray v = m.has("v") ? m.getAsJsonArray("v") : null;
		Vec3 thrown = v == null ? Vec3.ZERO : ServerLink.vec(v).scale(1.0 / 20.0);
		if (!(player.level().getEntity(id) instanceof LivingEntity living) || living instanceof Player || !living.isAlive()) {
			return;
		}

		if (drop) {
			Vec3 to = thrown.length() > THROW_MAX ? thrown.normalize().scale(THROW_MAX) : thrown;
			living.setDeltaMovement(to);
			living.hurtMarked = true;
			UKPassthrough.LOG.info("V1's Sandbox arm: Move let go of mob {} at {}, thrown at {} blocks a tick", id,
				String.format(Locale.ROOT, "%.1f %.1f %.1f", living.getX(), living.getY(), living.getZ()), String.format(Locale.ROOT, "%.2f", to.length()));
			return;
		}

		if (living instanceof Mob mob && mob.isNoAi()) {
			living.setPos(target);
		} else {
			Vec3 d = target.subtract(living.position()).scale(CARRY_SHARE);
			living.setDeltaMovement(d.length() > CARRY_SPEED ? d.normalize().scale(CARRY_SPEED) : d);
		}

		living.hurtMarked = true;
		living.resetFallDistance();
	}
}
