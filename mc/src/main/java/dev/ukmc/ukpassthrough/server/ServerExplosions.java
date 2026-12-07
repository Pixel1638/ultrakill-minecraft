package dev.ukmc.ukpassthrough.server;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.ukmc.ukpassthrough.PlacedBlocks;
import dev.ukmc.ukpassthrough.UKPassthrough;
import java.util.Locale;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.decoration.HangingEntity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.ExplosionDamageCalculator;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.Vec3;

public final class ServerExplosions {
	public static final float MOST_POWER = 12.0F;
	public static final int NOTHING = 0, SOFT = 1, STONE = 2, IRON_ORE = 3, DIAMOND_ORE = 4, OBSIDIAN = 5, LIKE_TNT = 6;
	private static final int UNBREAKABLE = 7;
	private static final float OBSIDIAN_RESISTANCE = 600.0F;
	private static final float DIRT_RESISTANCE = 0.5F;
	private static final float BEDROCK_RESISTANCE = 3_600_000.0F;

	private ServerExplosions() {
	}

	private static boolean hitInUltrakill(final Entity entity) {
		return entity instanceof LivingEntity && !(entity instanceof ArmorStand);
	}

	private static boolean keptThing(final Entity entity) {
		return PlacedBlocks.on && (entity instanceof HangingEntity || entity instanceof ArmorStand);
	}

	public static int tier(final BlockState state, final BlockGetter level, final BlockPos pos) {
		if (state.getDestroySpeed(level, pos) < 0.0F) {
			return UNBREAKABLE;
		}

		int tool;
		if (!state.requiresCorrectToolForDrops() && !state.is(BlockTags.MINEABLE_WITH_PICKAXE)) {
			tool = SOFT;
		} else if (!state.is(BlockTags.NEEDS_STONE_TOOL) && !state.is(BlockTags.NEEDS_IRON_TOOL) && !state.is(BlockTags.NEEDS_DIAMOND_TOOL)) {
			tool = STONE;
		} else if (state.is(BlockTags.NEEDS_STONE_TOOL)) {
			tool = IRON_ORE;
		} else if (state.is(BlockTags.NEEDS_IRON_TOOL)) {
			tool = DIAMOND_ORE;
		} else {
			tool = OBSIDIAN;
		}

		return state.getBlock().getExplosionResistance() > OBSIDIAN_RESISTANCE ? Math.max(tool, OBSIDIAN) : tool;
	}

	private static final class Rules extends ExplosionDamageCalculator {
		private final ServerLevel level;
		private final int breaks;

		Rules(final ServerLevel level, final int breaks) {
			this.level = level;
			this.breaks = breaks;
		}

		@Override
		public Optional<Float> getBlockExplosionResistance(final Explosion explosion, final BlockGetter level, final BlockPos pos, final BlockState state, final FluidState fluid) {
			if (state.isAir() && fluid.isEmpty()) {
				return Optional.empty();
			}

			if (!this.mayBreak(level, pos, state)) {
				return Optional.of(BEDROCK_RESISTANCE);
			}

			return this.breaks == LIKE_TNT ? super.getBlockExplosionResistance(explosion, level, pos, state, fluid) : Optional.of(Math.max(DIRT_RESISTANCE, fluid.getExplosionResistance()));
		}

		@Override
		public boolean shouldBlockExplode(final Explosion explosion, final BlockGetter level, final BlockPos pos, final BlockState state, final float power) {
			return this.mayBreak(level, pos, state) && super.shouldBlockExplode(explosion, level, pos, state, power);
		}

		private boolean mayBreak(final BlockGetter level, final BlockPos pos, final BlockState state) {
			if (PlacedBlocks.kept(this.level, pos, state)) {
				return false;
			}

			return this.breaks == LIKE_TNT || state.isAir() || tier(state, level, pos) <= this.breaks;
		}
	}

	static void onBoom(final ServerPlayer player, final JsonObject m) {
		JsonArray b = m.getAsJsonArray("b");
		JsonArray k = m.getAsJsonArray("k");
		if (b == null) {
			return;
		}

		ServerLevel level = player.serverLevel();
		if (!level.getGameRules().getBoolean(GameRules.RULE_TNT_EXPLODES)) {
			UKPassthrough.LOG.info("ULTRAKILL explosion: the tnt_explodes game rule is off, no blocks broken");
			return;
		}

		Explosion.BlockInteraction destroy = level.getGameRules().getBoolean(GameRules.RULE_TNT_EXPLOSION_DROP_DECAY) ? Explosion.BlockInteraction.DESTROY_WITH_DECAY : Explosion.BlockInteraction.DESTROY;
		for (int i = 0, n = 0; i + 4 < b.size(); i += 5, n++) {
			Vec3 centre = new Vec3(b.get(i).getAsDouble(), b.get(i + 1).getAsDouble(), b.get(i + 2).getAsDouble());
			float power = Math.min(b.get(i + 3).getAsFloat(), MOST_POWER);
			int breaks = Math.max(NOTHING, Math.min(LIKE_TNT, b.get(i + 4).getAsInt()));
			String kind = k != null && n < k.size() ? k.get(n).getAsString() : "other";
			if (power <= 0.0F || !level.isLoaded(BlockPos.containing(centre))) {
				continue;
			}

			Explosion explosion = new Explosion(level, player, null, new Rules(level, breaks), centre.x, centre.y, centre.z, power, false, destroy);
			explosion.explode();
			explosion.getToBlow().removeIf(pos -> !new Rules(level, breaks).mayBreak(level, pos, level.getBlockState(pos)));
			int reached = explosion.getToBlow().size();
			explosion.finalizeExplosion(false);
			UKPassthrough.LOG.info("ULTRAKILL explosion ({}, breaking {}){} at {} {} {}, power {}: its rays reached {} blocks", kind, breakName(breaks),
					PlacedBlocks.on ? ", placed blocks kept" : "", String.format(Locale.ROOT, "%.1f", centre.x), String.format(Locale.ROOT, "%.1f", centre.y),
					String.format(Locale.ROOT, "%.1f", centre.z), String.format(Locale.ROOT, "%.1f", power), reached);
		}
	}

	public static String breakName(final int breaks) {
		return switch (breaks) {
			case NOTHING -> "Nothing";
			case SOFT -> "Soft Blocks";
			case STONE -> "Stone";
			case IRON_ORE -> "Iron Ore";
			case DIAMOND_ORE -> "Diamond Ore";
			case OBSIDIAN -> "Obsidian";
			default -> "Like TNT";
		};
	}
}
