package dev.ukmc.ukpassthrough.server;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.ukmc.ukpassthrough.PlacedBlocks;
import dev.ukmc.ukpassthrough.UKPassthrough;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.StainedGlassPaneBlock;
import net.minecraft.world.level.block.state.BlockState;

public final class ServerBlockBreaks {
	private static final double SLAM_RADIUS = 1.9;
	private static final double SLAM_RAGGED = 0.6;
	private static final int HALF = 5;
	private static final int CRACK_REFRESH = 300;
	private static final int MAX_CRACKED = 256;
	private static final int CRACK_IDS = -2_000_000;

	private static final Map<BlockPos, Crack> CRACKED = new LinkedHashMap<>();
	private static int nextId;

	private record Crack(ResourceKey<Level> dimension, BlockState state, int id) {
	}

	private ServerBlockBreaks() {
	}

	public static void register() {
		ServerTickEvents.END_SERVER_TICK.register(ServerBlockBreaks::tick);
	}

	public static boolean glass(final BlockState state) {
		return state.is(BlockTags.IMPERMEABLE) || state.is(BlockTags.ICE) || state.is(Blocks.GLASS_PANE) || state.getBlock() instanceof StainedGlassPaneBlock;
	}

	static boolean soft(final BlockState state) {
		return state.is(BlockTags.MINEABLE_WITH_SHOVEL) || state.is(BlockTags.LEAVES) || state.is(BlockTags.WOOL) || state.is(BlockTags.WOOL_CARPETS)
			|| state.is(BlockTags.SNOW) || state.is(Blocks.HAY_BLOCK) || state.is(Blocks.SPONGE) || state.is(Blocks.WET_SPONGE) || state.is(Blocks.MOSS_BLOCK)
			|| state.is(Blocks.MOSS_CARPET) || state.is(Blocks.DRIED_KELP_BLOCK);
	}

	static void onSlam(final ServerPlayer player, final JsonObject m) {
		JsonArray p = m.getAsJsonArray("p");
		if (p == null || !able(player)) {
			return;
		}

		double x = p.get(0).getAsDouble(), y = p.get(1).getAsDouble(), z = p.get(2).getAsDouble();
		double height = m.has("h") ? m.get("h").getAsDouble() : 0.0;
		double highSlam = m.has("high") ? m.get("high").getAsDouble() : 20.0;
		double size = m.has("size") ? m.get("size").getAsDouble() : 1.0;
		boolean glass = !m.has("glass") || m.get("glass").getAsBoolean();
		slam(player, x, y, z, height, highSlam, size, glass);
	}

	static void onShatter(final ServerPlayer player, final JsonObject m) {
		JsonArray p = m.getAsJsonArray("p");
		if (p == null || !able(player)) {
			return;
		}

		BlockPos pos = BlockPos.containing(p.get(0).getAsDouble(), p.get(1).getAsDouble(), p.get(2).getAsDouble());
		String by = m.has("by") ? m.get("by").getAsString() : "a shot";
		ServerLevel level = player.serverLevel();
		BlockState state = level.getBlockState(pos);
		if (!glass(state) || !breakable(level, player, pos, state)) {
			return;
		}

		uncrack(level, pos);
		boolean broken = destroy(level, player, pos);
		UKPassthrough.LOG.info("{} shattered {} at {} {} {}{}", by, name(state), pos.getX(), pos.getY(), pos.getZ(), broken ? "" : ": Minecraft refused (adventure mode?)");
	}

	private static boolean able(final ServerPlayer player) {
		return V1Players.driving(player) && !player.isSpectator() && player.isAlive();
	}

	private static void slam(final ServerPlayer player, final double x, final double y, final double z, final double height, final double highSlam, final double size,
		final boolean glassShatters) {
		ServerLevel level = player.serverLevel();
		BlockPos centre = BlockPos.containing(x, y - 0.05, z);
		boolean high = height >= highSlam;
		double radius = SLAM_RADIUS * Mth.clamp(size, 0.1, 5.0);
		int reach = (int) Math.ceil(radius + SLAM_RAGGED + 0.5);
		Map<String, Integer> broke = new TreeMap<>();
		Map<String, Integer> cracked = new TreeMap<>();
		StringBuilder shape = new StringBuilder();
		for (int dz = -reach; dz <= reach; dz++) {
			shape.append(dz == -reach ? "" : "|");
			for (int dx = -reach; dx <= reach; dx++) {
				BlockPos pos = centre.offset(dx, 0, dz);
				if (!inPatch(pos, x, z, radius, dx == 0 && dz == 0)) {
					shape.append('.');
					continue;
				}

				BlockState state = level.getBlockState(pos);
				boolean glass = glassShatters && glass(state);
				if (!breakable(level, player, pos, state) || !glass && !soft(state)) {
					shape.append('o');
					continue;
				}

				Crack crack = CRACKED.get(pos);
				boolean again = crack != null && crack.state() == state && crack.dimension() == level.dimension();
				if (glass || high || again) {
					uncrack(level, pos);
					if (destroy(level, player, pos)) {
						broke.merge(name(state), 1, Integer::sum);
						shape.append('x');
					} else {
						shape.append('o');
					}
				} else {
					crack(level, pos, state);
					cracked.merge(name(state), 1, Integer::sum);
					shape.append('/');
				}
			}
		}

		UKPassthrough.LOG.info(String.format(Locale.ROOT, "V1's slam from %.1f blocks up%s landed on %d %d %d: broke %s; cracked halfway %s; %s", height, high ? " (high)" : "",
			centre.getX(), centre.getY(), centre.getZ(), broke.isEmpty() ? "nothing" : broke, cracked.isEmpty() ? "nothing" : cracked, shape));
	}

	@SuppressWarnings("deprecation")
	private static boolean inPatch(final BlockPos pos, final double x, final double z, final double radius, final boolean middle) {
		double dx = pos.getX() + 0.5 - x, dz = pos.getZ() + 0.5 - z;
		double ragged = ((Mth.getSeed(pos) >>> 16) & 0xFFFF) / 65535.0 * 2.0 - 1.0;
		return middle || Math.sqrt(dx * dx + dz * dz) <= radius + ragged * SLAM_RAGGED;
	}

	private static boolean breakable(final ServerLevel level, final ServerPlayer player, final BlockPos pos, final BlockState state) {
		return !state.isAir() && state.getDestroySpeed(level, pos) >= 0.0F && level.mayInteract(player, pos) && !PlacedBlocks.kept(level, pos, state);
	}

	static boolean destroy(final ServerLevel level, final ServerPlayer player, final BlockPos pos) {
		ItemStack held = ServerPunches.emptyHand(player);
		UKPassthrough.punchingPlayer = player;
		try {
			return player.gameMode.destroyBlock(pos);
		} finally {
			UKPassthrough.punchingPlayer = null;
			ServerPunches.giveBack(player, level, held);
		}
	}

	private static void crack(final ServerLevel level, final BlockPos pos, final BlockState state) {
		Crack old = CRACKED.remove(pos);
		int id = old != null ? old.id() : CRACK_IDS - nextId++ % 1_000_000;
		CRACKED.put(pos.immutable(), new Crack(level.dimension(), state, id));
		level.destroyBlockProgress(id, pos, HALF);
		if (CRACKED.size() > MAX_CRACKED) {
			Iterator<Map.Entry<BlockPos, Crack>> oldest = CRACKED.entrySet().iterator();
			Map.Entry<BlockPos, Crack> e = oldest.next();
			oldest.remove();
			ServerLevel there = level.getServer().getLevel(e.getValue().dimension());
			if (there != null) {
				there.destroyBlockProgress(e.getValue().id(), e.getKey(), -1);
			}
		}
	}

	private static void uncrack(final ServerLevel level, final BlockPos pos) {
		Crack crack = CRACKED.remove(pos);
		if (crack != null) {
			level.destroyBlockProgress(crack.id(), pos, -1);
		}
	}

	private static void tick(final MinecraftServer server) {
		if (CRACKED.isEmpty() || server.getTickCount() % CRACK_REFRESH != 0) {
			return;
		}

		for (Iterator<Map.Entry<BlockPos, Crack>> i = CRACKED.entrySet().iterator(); i.hasNext();) {
			Map.Entry<BlockPos, Crack> e = i.next();
			ServerLevel level = server.getLevel(e.getValue().dimension());
			if (level != null && !level.isLoaded(e.getKey())) {
				continue;
			}

			if (level == null || level.getBlockState(e.getKey()) != e.getValue().state()) {
				if (level != null) {
					level.destroyBlockProgress(e.getValue().id(), e.getKey(), -1);
				}

				i.remove();
			} else {
				level.destroyBlockProgress(e.getValue().id(), e.getKey(), HALF);
			}
		}
	}

	private static String name(final BlockState state) {
		return BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath();
	}
}
