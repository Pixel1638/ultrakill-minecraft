package dev.ukmc.ukpassthrough.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Fire between the two games (uk/src/Fires.cs on the other side):
 * <ul>
 * <li>ULTRAKILL's burning gasoline ({"t":"fire","p":[x, y, z, ...],"gas":bool}, twice a second) goes to the server, which sets flammable
 * blocks around it alight by the rules Minecraft's lava uses (server.ServerFires, round 34).</li>
 * <li>While ULTRAKILL has gasoline anywhere, Minecraft's fire, lava and lit campfires near the player go back to it
 * ({"t":"hot","p":[x, y, z, ...]}), and light the gasoline next to them.</li>
 * </ul>
 */
final class Fires {
	/** Searched for fire and lava around the player: 12 blocks out, 6 up and down. */
	private static final int REACH = 12;
	private static final int REACH_UP = 6;
	/** At most this many hot blocks in one message, the nearest. */
	private static final int MOST_HOT = 48;
	private static final long GAS_FORGOTTEN_NANOS = 2_000_000_000L;
	private static volatile long gasSeenNanos;
	private static int ticks;

	private Fires() {
	}

	/** From the link thread. */
	static void onFire(final JsonObject m) {
		gasSeenNanos = m.has("gas") && m.get("gas").getAsBoolean() ? System.nanoTime() : 0L;
		JsonArray p = m.getAsJsonArray("p");
		if (p == null || p.isEmpty()) {
			return;
		}

		JsonObject out = UkLink.type("fire");
		out.add("p", p);
		ServerLink.send(out);
	}

	/** Client thread, every tick: twice a second while ULTRAKILL has gasoline, the fire and lava around the player go to it. */
	static void tick(final Minecraft minecraft) {
		if (++ticks % 10 != 0 || System.nanoTime() - gasSeenNanos > GAS_FORGOTTEN_NANOS || !UkLink.get().connected()) {
			return;
		}

		ClientLevel level = minecraft.level;
		if (level == null || minecraft.player == null) {
			return;
		}

		BlockPos centre = minecraft.player.blockPosition();
		List<BlockPos> hot = new ArrayList<>();
		for (BlockPos at : BlockPos.betweenClosed(centre.offset(-REACH, -REACH_UP, -REACH), centre.offset(REACH, REACH_UP, REACH))) {
			if (hot(level.getBlockState(at))) {
				hot.add(at.immutable());
			}
		}

		if (hot.isEmpty()) {
			return;
		}

		hot.sort((a, b) -> Double.compare(a.distSqr(centre), b.distSqr(centre)));
		JsonArray p = new JsonArray();
		for (BlockPos at : hot.subList(0, Math.min(hot.size(), MOST_HOT))) {
			p.add(at.getX());
			p.add(at.getY());
			p.add(at.getZ());
		}

		JsonObject m = UkLink.type("hot");
		m.add("p", p);
		UkLink.get().send(m);
	}

	private static boolean hot(final BlockState state) {
		return state.is(BlockTags.FIRE) || state.getFluidState().is(FluidTags.LAVA) || CampfireBlock.isLitCampfire(state);
	}
}
