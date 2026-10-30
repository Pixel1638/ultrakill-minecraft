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
import net.minecraft.world.level.ServerExplosion;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.Vec3;

/**
 * ULTRAKILL's explosions on Minecraft's blocks, on the server (stage 6; round 34: the server's half of the client's Explosions, for
 * whichever player sent them). {"t":"boom","b":[x, y, z, power, breaks, ...],"k":[kind, ...]}: the client has already worked each one's
 * power and its rule on blocks out from the player's balance settings (round 30). Each breaks Minecraft's blocks as its TNT does,
 * without fire: by blast resistance ({@link #LIKE_TNT}), or up to a pickaxe's level ({@link #tier}), every block within it as easy as
 * dirt and none past it; some of them dropping as items (the tnt_explosion_drop_decay rule), TNT in the blast lit; with the
 * tnt_explodes rule off they break nothing. Living things aren't hurt or pushed by it: ULTRAKILL's own explosion already hit V1 and the
 * mobs' (and players') stand-ins. Items, paintings, item frames, minecarts, boats and armor stands, which ULTRAKILL can't hit, take it
 * as from TNT, unless Safe Building keeps them ({@link PlacedBlocks}, which also keeps the blocks players placed). No particles or
 * sound: ULTRAKILL's fireball and bang are in that player's picture already. Server thread.
 */
public final class ServerExplosions {
	/** No bigger than this: past it a Minecraft explosion takes long enough to hitch the game. */
	public static final float MOST_POWER = 12.0F;
	/** The toughest blocks an explosion breaks ({@link #tier}): by the pickaxe a block needs, or like TNT (by blast resistance). */
	public static final int NOTHING = 0, SOFT = 1, STONE = 2, IRON_ORE = 3, DIAMOND_ORE = 4, OBSIDIAN = 5, LIKE_TNT = 6;
	/** Never breaks: bedrock, barriers, end portal frames. */
	private static final int UNBREAKABLE = 7;
	/** Blocks this hard to blow up count as obsidian, whatever their pickaxe (reinforced deepslate, anvils, enchanting tables, ender chests). */
	private static final float OBSIDIAN_RESISTANCE = 600.0F;
	/** Under a pickaxe-level rule, every block it may break resists as dirt does, and one it may not as bedrock. */
	private static final float DIRT_RESISTANCE = 0.5F;
	private static final float BEDROCK_RESISTANCE = 3_600_000.0F;

	private ServerExplosions() {
	}

	/** Players and every mob the clients send to ULTRAKILL: ULTRAKILL's explosion reached them already. */
	private static boolean hitInUltrakill(final Entity entity) {
		return entity instanceof LivingEntity && !(entity instanceof ArmorStand);
	}

	/** What Safe Building keeps of the things an explosion would hit: paintings, item frames, armor stands. */
	private static boolean keptThing(final Entity entity) {
		return PlacedBlocks.on && (entity instanceof HangingEntity || entity instanceof ArmorStand);
	}

	/**
	 * How tough a block is to blow up, by the pickaxe Minecraft needs to mine it: {@link #SOFT} needs none (dirt, sand, wood, leaves,
	 * glass, ice, wool, plants, snow), {@link #STONE} a wooden one (stone, cobblestone, coal ore, sandstone, bricks, netherrack),
	 * {@link #IRON_ORE} a stone one (iron, copper and lapis ores and blocks), {@link #DIAMOND_ORE} an iron one (diamond, gold, emerald
	 * and redstone ores), {@link #OBSIDIAN} a diamond one (obsidian, crying obsidian, ancient debris, netherite) or what TNT can't
	 * scratch either; {@link #UNBREAKABLE} for what nothing breaks.
	 */
	public static int tier(final BlockState state, final BlockGetter level, final BlockPos pos) {
		if (state.getDestroySpeed(level, pos) < 0.0F) {
			return UNBREAKABLE;
		}

		int tool;
		if (!state.requiresCorrectToolForDrops() || !state.is(BlockTags.MINEABLE_WITH_PICKAXE)) {
			tool = SOFT;
		} else if (!state.is(BlockTags.INCORRECT_FOR_WOODEN_TOOL)) {
			tool = STONE;
		} else if (!state.is(BlockTags.INCORRECT_FOR_STONE_TOOL)) {
			tool = IRON_ORE;
		} else if (!state.is(BlockTags.INCORRECT_FOR_IRON_TOOL)) {
			tool = DIAMOND_ORE;
		} else {
			tool = OBSIDIAN;
		}

		return state.getBlock().getExplosionResistance() >= OBSIDIAN_RESISTANCE ? Math.max(tool, OBSIDIAN) : tool;
	}

	/**
	 * One ULTRAKILL explosion's rules: it hurts and pushes only what ULTRAKILL can't hit; it breaks blocks up to {@code breaks}
	 * ({@link #LIKE_TNT}: as Minecraft has them), and leaves what Safe Building keeps.
	 */
	private static final class Rules extends ExplosionDamageCalculator {
		private final int breaks;

		Rules(final int breaks) {
			this.breaks = breaks;
		}

		@Override
		public boolean shouldDamageEntity(final Explosion explosion, final Entity entity) {
			return !hitInUltrakill(entity) && !keptThing(entity) && super.shouldDamageEntity(explosion, entity);
		}

		@Override
		public float getKnockbackMultiplier(final Entity entity) {
			return hitInUltrakill(entity) || keptThing(entity) ? 0.0F : super.getKnockbackMultiplier(entity);
		}

		@Override
		public Optional<Float> getBlockExplosionResistance(final Explosion explosion, final BlockGetter level, final BlockPos pos, final BlockState state, final FluidState fluid) {
			if (state.isAir() && fluid.isEmpty()) {
				return Optional.empty();
			}

			if (!this.mayBreak(explosion, level, pos, state)) {
				return Optional.of(BEDROCK_RESISTANCE);
			}

			// water still swallows the blast, as it does TNT's
			return this.breaks == LIKE_TNT ? super.getBlockExplosionResistance(explosion, level, pos, state, fluid) : Optional.of(Math.max(DIRT_RESISTANCE, fluid.getExplosionResistance()));
		}

		@Override
		public boolean shouldBlockExplode(final Explosion explosion, final BlockGetter level, final BlockPos pos, final BlockState state, final float power) {
			return this.mayBreak(explosion, level, pos, state) && super.shouldBlockExplode(explosion, level, pos, state, power);
		}

		private boolean mayBreak(final Explosion explosion, final BlockGetter level, final BlockPos pos, final BlockState state) {
			if (PlacedBlocks.kept(explosion.level(), pos, state)) {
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

		ServerLevel level = player.level();
		if (!level.getGameRules().get(GameRules.TNT_EXPLODES)) {
			UKPassthrough.LOG.info("ULTRAKILL explosion: the tnt_explodes game rule is off, no blocks broken");
			return;
		}

		// as ServerLevel.explode does for TNT
		Explosion.BlockInteraction destroy = level.getGameRules().get(GameRules.TNT_EXPLOSION_DROP_DECAY) ? Explosion.BlockInteraction.DESTROY_WITH_DECAY : Explosion.BlockInteraction.DESTROY;
		for (int i = 0, n = 0; i + 4 < b.size(); i += 5, n++) {
			Vec3 centre = new Vec3(b.get(i).getAsDouble(), b.get(i + 1).getAsDouble(), b.get(i + 2).getAsDouble());
			float power = Math.min(b.get(i + 3).getAsFloat(), MOST_POWER);
			int breaks = Math.clamp(b.get(i + 4).getAsInt(), NOTHING, LIKE_TNT);
			String kind = k != null && n < k.size() ? k.get(n).getAsString() : "other";
			if (power <= 0.0F || !level.isLoaded(BlockPos.containing(centre))) {
				continue;
			}

			// the player as the source: what it sets off (TNT, end crystals) and kills count as the player's
			ServerExplosion explosion = new ServerExplosion(level, player, null, new Rules(breaks), centre, power, false, destroy);
			// explode() counts every spot its rays reached, air too
			int reached = explosion.explode();
			UKPassthrough.LOG.info("ULTRAKILL explosion ({}, breaking {}{}) at {} {} {}, power {}: its rays reached {} blocks", kind, breaksName(breaks),
				PlacedBlocks.on ? ", placed blocks kept" : "", String.format(Locale.ROOT, "%.1f", centre.x), String.format(Locale.ROOT, "%.1f", centre.y),
				String.format(Locale.ROOT, "%.1f", centre.z), String.format(Locale.ROOT, "%.1f", power), reached);
		}
	}

	/** The name of an explosion's rule on blocks, as the balance settings show it. */
	public static String breaksName(final int breaks) {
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
