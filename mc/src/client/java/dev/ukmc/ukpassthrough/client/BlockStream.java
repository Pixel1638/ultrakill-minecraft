package dev.ukmc.ukpassthrough.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongIterator;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.chunk.ChunkStatus;
import net.minecraft.world.level.chunk.LevelChunk;

public final class BlockStream {
	private static final int RADIUS = Integer.getInteger("ukpassthrough.radius", 4);
	private static final int VRADIUS = Integer.getInteger("ukpassthrough.vradius", 2);
	private static final int BUDGET = 32;
	private static final int SKY_CHECKED = 32;

	private static final LongOpenHashSet sent = new LongOpenHashSet();
	private static final LongOpenHashSet dirty = new LongOpenHashSet();
	private static volatile long[] keep = new long[0];
	private static final it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap<byte[]> lastSent = new it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap<>();
	private static volatile ClientLevel announced;
	private static boolean announcedNone;
	private static int linkGeneration = -1;
	private static volatile int worldId;
	private static int ticks;
	private static int statNew;
	private static int statChanged;
	private static int statSame;
	private static long statNanos;

	private BlockStream() {
	}

	public static int sentCount() {
		return sent.size();
	}

	public static void blockChanged(final int x, final int y, final int z) {
		mark(key(x >> 4, y >> 4, z >> 4));
		if ((y & 15) == 0) {
			mark(key(x >> 4, (y >> 4) - 1, z >> 4));
		}
	}

	private static void mark(final long key) {
		if (sent.contains(key)) {
			dirty.add(key);
		}
	}

	static void onKeep(final JsonObject m) {
		JsonArray s = m.getAsJsonArray("s");
		long[] keys = new long[s == null ? 0 : s.size() / 3];
		for (int i = 0; i < keys.length; i++) {
			keys[i] = key(s.get(3 * i).getAsInt(), s.get(3 * i + 1).getAsInt(), s.get(3 * i + 2).getAsInt());
		}

		keep = keys;
	}

	private static boolean nearEnemy(final long[] enemies, final long k, final int reach) {
		for (long e : enemies) {
			if (Math.abs(kx(k) - kx(e)) <= reach && Math.abs(ky(k) - ky(e)) <= reach && Math.abs(kz(k) - kz(e)) <= reach) {
				return true;
			}
		}

		return false;
	}

	static int worldId() {
		return worldId;
	}

	static ClientLevel announcedLevel() {
		return announced;
	}

	static void tick(final Minecraft minecraft) {
		UkLink link = UkLink.get();
		if (!link.connected()) {
			forget();
			linkGeneration = -1;
			Respawn.dead = false;
			return;
		}

		if (link.generation() != linkGeneration) {
			linkGeneration = link.generation();
			forget();
		}

		ClientLevel level = minecraft.level;
		Player player = minecraft.player;
		if (level == null || player == null) {
			if (!announcedNone) {
				JsonObject none = UkLink.type("world");
				none.addProperty("id", ++worldId);
				none.add("dim", null);
				link.send(none);
				announcedNone = true;
			}

			forget();
			announcedNone = true;
			return;
		}

		if (level != announced) {
			forget();
			announced = level;
			V1State.clear();
			Oil.clear();
			Respawn.dead = false;
			announcedNone = false;
			JsonObject world = UkLink.type("world");
			world.addProperty("id", ++worldId);
			world.addProperty("dim", level.dimension().location().toString());
			world.addProperty("minY", level.getMinBuildHeight());
			world.addProperty("maxY", level.getMaxBuildHeight());
			JsonArray at = new JsonArray();
			at.add(player.getX());
			at.add(player.getY());
			at.add(player.getZ());
			world.add("at", at);
			link.send(world);
		}

		if ((ticks++ & 1) == 0) {
			JsonObject p = UkLink.type("player");
			JsonArray at = new JsonArray();
			at.add(player.getX());
			at.add(player.getY());
			at.add(player.getZ());
			p.add("p", at);
			JsonArray r = new JsonArray();
			r.add(Mth.positiveModulo(player.getYRot(), 360.0F));
			r.add(player.getXRot());
			p.add("r", r);
			p.addProperty("sky", skyAbove(level, player));
			link.send(p);
		}

		boolean v1 = V1State.fresh();
		int csx = floor(v1 ? V1State.x() : player.getX()) >> 4;
		int csy = floor(v1 ? V1State.y() : player.getY()) >> 4;
		int csz = floor(v1 ? V1State.z() : player.getZ()) >> 4;
		int minSy = level.getMinSection();
		int maxSy = level.getMaxSection();

		long[] enemies = keep;
		LongArrayList unload = new LongArrayList();
		for (LongIterator it = sent.iterator(); it.hasNext(); ) {
			long k = it.nextLong();
			if ((Math.abs(kx(k) - csx) > RADIUS + 1 || Math.abs(kz(k) - csz) > RADIUS + 1 || Math.abs(ky(k) - csy) > VRADIUS + 1) && !nearEnemy(enemies, k, 2)) {
				it.remove();
				dirty.remove(k);
				lastSent.remove(k);
				unload.add(k);
			}
		}

		if (!unload.isEmpty()) {
			JsonObject m = UkLink.type("unload");
			JsonArray s = new JsonArray();
			for (long k : unload) {
				s.add(kx(k));
				s.add(ky(k));
				s.add(kz(k));
			}

			m.add("s", s);
			link.send(m);
		}

		if (!dirty.isEmpty()) {
			long start = System.nanoTime();
			for (LongIterator it = dirty.iterator(); it.hasNext(); ) {
				long k = it.nextLong();
				LevelChunk chunk = loadedChunk(level, kx(k), kz(k));
				if (chunk != null) {
					byte[] section = SectionEncoder.encode(level, chunk, kx(k), ky(k), kz(k));
					if (java.util.Arrays.equals(section, lastSent.put(k, section))) {
						statSame++;
					} else {
						link.sendBinary(section);
						statChanged++;
					}
				}
			}

			statNanos += System.nanoTime() - start;
			dirty.clear();
		}

		LongArrayList wanted = new LongArrayList();
		for (long e : enemies) {
			for (int dx = -1; dx <= 1; dx++) {
				for (int dz = -1; dz <= 1; dz++) {
					if (loadedChunk(level, kx(e) + dx, kz(e) + dz) == null) {
						continue;
					}

					for (int dy = -1; dy <= 1; dy++) {
						int sy = ky(e) + dy;
						long k = key(kx(e) + dx, sy, kz(e) + dz);
						if (sy >= minSy && sy <= maxSy && !sent.contains(k) && !wanted.contains(k)) {
							wanted.add(k);
						}
					}
				}
			}
		}

		for (int dx = -RADIUS; dx <= RADIUS; dx++) {
			for (int dz = -RADIUS; dz <= RADIUS; dz++) {
				if (loadedChunk(level, csx + dx, csz + dz) == null) {
					continue;
				}

				for (int dy = -VRADIUS; dy <= VRADIUS; dy++) {
					int sy = csy + dy;
					long k = key(csx + dx, sy, csz + dz);
					if (sy >= minSy && sy <= maxSy && !sent.contains(k) && !(enemies.length > 0 && wanted.contains(k))) {
						wanted.add(k);
					}
				}
			}
		}

		if (wanted.isEmpty()) {
			return;
		}

		wanted.sort((a, b) -> Integer.compare(nearest(enemies, a, csx, csy, csz), nearest(enemies, b, csx, csy, csz)));
		long start = System.nanoTime();
		for (int i = 0; i < Math.min(BUDGET, wanted.size()); i++) {
			long k = wanted.getLong(i);
			link.sendBinary(SectionEncoder.encode(level, loadedChunk(level, kx(k), kz(k)), kx(k), ky(k), kz(k)));
			sent.add(k);
			statNew++;
		}

		statNanos += System.nanoTime() - start;
	}

	static String stats() {
		String s = String.format(java.util.Locale.ROOT, "%d new and %d changed sections sent, %d changes that came out the same not sent (%.0f ms encoding)", statNew, statChanged, statSame,
			statNanos / 1.0e6);
		statNew = 0;
		statChanged = 0;
		statSame = 0;
		statNanos = 0L;
		return s;
	}

	private static int skyAbove(final ClientLevel level, final Player player) {
		int up = 0;
		while (up < SKY_CHECKED && level.noCollision(player, player.getBoundingBox().move(0.0, up + 1.0, 0.0))) {
			up++;
		}

		return up;
	}

	private static void forget() {
		keep = new long[0];
		sent.clear();
		dirty.clear();
		lastSent.clear();
		announced = null;
		announcedNone = false;
	}

	private static LevelChunk loadedChunk(final ClientLevel level, final int cx, final int cz) {
		return level.getChunkSource().getChunk(cx, cz, ChunkStatus.FULL, false);
	}

	private static int nearest(final long[] enemies, final long k, final int x, final int y, final int z) {
		int d = distance(k, x, y, z);
		for (long e : enemies) {
			d = Math.min(d, distance(k, kx(e), ky(e), kz(e)));
		}

		return d;
	}

	private static int distance(final long k, final int x, final int y, final int z) {
		int dx = kx(k) - x, dy = ky(k) - y, dz = kz(k) - z;
		return dx * dx + 2 * dy * dy + dz * dz;
	}

	private static int floor(final double v) {
		return (int) Math.floor(v);
	}

	static long key(final int sx, final int sy, final int sz) {
		return ((long) (sx & 0x3FFFFF) << 42) | ((long) (sz & 0x3FFFFF) << 20) | (sy & 0xFFFFFL);
	}

	static int kx(final long k) {
		return (int) (k << 0 >> 42);
	}

	static int kz(final long k) {
		return (int) (k << 22 >> 42);
	}

	static int ky(final long k) {
		return (int) (k << 44 >> 44);
	}
}
