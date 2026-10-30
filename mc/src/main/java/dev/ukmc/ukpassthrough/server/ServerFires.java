package dev.ukmc.ukpassthrough.server;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.ukmc.ukpassthrough.PlacedBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * ULTRAKILL's burning gasoline on Minecraft's blocks, on the server (round 34: the server's half of the client's Fires, for whichever
 * player sent it). {"t":"fire","p":[x, y, z, ...]}, twice a second: flammable blocks around each burning spot catch by the rules
 * Minecraft's lava uses: an empty spot next to something that burns (or on top of it) catches, wherever the game rules let fire spread.
 * A few tries around each burning spot each time, so wood, leaves, wool and plants catch within a second or two, and Minecraft's own
 * fire takes it from there. With Safe Building on (round 30, {@link PlacedBlocks}) the blocks players placed don't count as fuel for
 * it, and the fire it starts (and what spreads from that) neither burns them nor counts them as fuel either. Server thread.
 */
public final class ServerFires {
	/** Tries per burning spot per report, and the chance each one catches (if the spot can). */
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

		ServerLevel level = player.level();
		for (int i = 0; i + 2 < p.size(); i += 3) {
			BlockPos centre = BlockPos.containing(p.get(i).getAsDouble(), p.get(i + 1).getAsDouble(), p.get(i + 2).getAsDouble());
			if (!level.canSpreadFireAround(centre)) {
				continue;
			}

			// tries around each burning spot, a block out each way
			for (int t = 0; t < TRIES; t++) {
				BlockPos at = centre.offset(RANDOM.nextInt(3) - 1, RANDOM.nextInt(3) - 1, RANDOM.nextInt(3) - 1);
				if (RANDOM.nextFloat() >= CATCH || !level.isLoaded(at)) {
					continue;
				}

				// as LavaFluid.randomTick: beside something that burns, or on top of it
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

	/** It burns, and Safe Building doesn't keep it from gasoline's fire. */
	private static boolean flammable(final ServerLevel level, final BlockPos at) {
		BlockState state = level.getBlockState(at);
		return state.ignitedByLava() && !PlacedBlocks.kept(level, at, state);
	}
}
