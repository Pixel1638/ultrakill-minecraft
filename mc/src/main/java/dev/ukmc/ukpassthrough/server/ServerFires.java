package dev.ukmc.ukpassthrough.server;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.ukmc.ukpassthrough.PlacedBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.state.BlockState;

public final class ServerFires {
	private static final int TRIES = 2;
	private static final float CATCH = 0.5F;
	private static final RandomSource RANDOM = RandomSource.create();

	private ServerFires() {
	}

	static void onFire(final ServerPlayer player, final JsonObject m) {
		JsonArray p = m.getAsJsonArray("p");
		if (p == null || p.isEmpty()) {
			return;
		}

		ServerLevel level = player.serverLevel();
		if (!level.getGameRules().getBoolean(GameRules.RULE_DOFIRETICK)) {
			return;
		}

		for (int i = 0; i + 2 < p.size(); i += 3) {
			BlockPos centre = BlockPos.containing(p.get(i).getAsDouble(), p.get(i + 1).getAsDouble(), p.get(i + 2).getAsDouble());

			for (int t = 0; t < TRIES; t++) {
				BlockPos at = centre.offset(RANDOM.nextInt(3) - 1, RANDOM.nextInt(3) - 1, RANDOM.nextInt(3) - 1);
				if (RANDOM.nextFloat() >= CATCH || !level.isLoaded(at)) {
					continue;
				}

				BlockPos fire = level.isEmptyBlock(at) && hasFlammableNeighbours(level, at) ? at : flammable(level, at) && level.isEmptyBlock(at.above()) ? at.above() : null;
				if (fire != null) {
					level.setBlockAndUpdate(fire, BaseFireBlock.getState(level, fire));
					PlacedBlocks.gasFire(level, fire);
				}
			}
		}
	}

	private static boolean hasFlammableNeighbours(final ServerLevel level, final BlockPos at) {
		for (Direction d : Direction.values()) {
			if (flammable(level, at.relative(d))) {
				return true;
			}
		}

		return false;
	}

	private static boolean flammable(final ServerLevel level, final BlockPos at) {
		BlockState state = level.getBlockState(at);
		return state.ignitedByLava() && !PlacedBlocks.kept(level, at, state);
	}
}
