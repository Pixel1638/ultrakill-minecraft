package dev.ukmc.ukpassthrough.client;

import java.nio.ByteBuffer;
import java.util.Locale;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Development (demo 49, round 35: the user saw the blood shift with Picture Sync on): where the blood shown lies on Minecraft's world.
 * Each new picture's stain plane is traced back, pixel by pixel, through the camera Minecraft drew its world from that frame, onto a
 * flat floor, into a grid of 0.1-block cells. While V1 stands still that grid is the blood as it really lies (the reference: still,
 * every camera agrees); while it moves, each picture's grid is compared with the reference over the cells both saw, at every offset
 * up to {@link #SEARCH} cells each way, and the best offset is how far the blood is shown off where it lies. The same picture is also
 * traced through the cameras of ULTRAKILL's frames just before and after its own ({@link #LAGS}): the one that puts the blood where it
 * lies is the camera the stain plane was really drawn with. Render thread.
 */
final class StainProbe {
	private static final double CELL = 0.1;
	private static final int SEARCH = 8;
	/** The other frames' cameras each picture is traced through too: its own frame plus these. */
	private static final int[] LAGS = {-2, -1, 0, 1};

	/** The floor's height and the area (x0, z0, x1, z1), or null: not measuring. */
	private static double[] floor;
	private static int nx, nz;
	/** The reference: blood summed per cell over the still pictures, and how many of them saw each cell. */
	private static float[] ref;
	private static int[] refSeen;
	private static boolean recording;
	/** What's measured: the stain plane (false), or a grey marker lying on the floor in the picture itself (true). */
	private static boolean picture;
	private static int pictures;
	private static double sumOff, mostOff, sumX, sumZ;
	private static int unmatched;
	/** Per entry of {@link #LAGS}: how many pictures had that frame's camera, and the blood's offset through it summed. */
	private static final int[] LAG_PICTURES = new int[LAGS.length];
	private static final double[] LAG_OFF = new double[LAGS.length];

	private StainProbe() {
	}

	static boolean active() {
		return floor != null;
	}

	/**
	 * Starts measuring over {@code area} (floor height, x0, z0, x1, z1), recording the reference until {@link #compare}: the blood, or with
	 * {@code inPicture} a grey square ULTRAKILL draws on the floor in its picture (RenderProbe.Marker, "flat").
	 */
	static void record(final double[] area, final boolean inPicture) {
		picture = inPicture;
		floor = area;
		nx = (int) Math.ceil((area[3] - area[1]) / CELL);
		nz = (int) Math.ceil((area[4] - area[2]) / CELL);
		ref = new float[nx * nz];
		refSeen = new int[nx * nz];
		recording = true;
		take();
	}

	/** From now on, each picture is compared with the reference. */
	static void compare() {
		recording = false;
		take();
	}

	static void stop() {
		floor = null;
	}

	/** FrameOverlay: a new picture (ULTRAKILL's frame {@code frame}), shown over the world drawn from {@code pose}. */
	static void measure(final V1State.Pose pose, final int frame, final ByteBuffer stains, final ByteBuffer rgba, final int width, final int height) {
		if (floor == null) {
			return;
		}

		ByteBuffer plane = picture ? rgba : stains;
		float[] grid = new float[nx * nz];
		int[] seen = new int[nx * nz];
		trace(pose, plane, width, height, grid, seen);
		if (recording) {
			for (int c = 0; c < grid.length; c++) {
				if (seen[c] > 0) {
					ref[c] += grid[c] / seen[c];
					refSeen[c]++;
				}
			}

			return;
		}

		double[] off = offset(grid, seen);
		if (off == null) {
			unmatched++;
		} else {
			double d = Math.sqrt(off[0] * off[0] + off[1] * off[1]);
			pictures++;
			sumOff += d;
			mostOff = Math.max(mostOff, d);
			sumX += off[0];
			sumZ += off[1];
		}

		for (int i = 0; i < LAGS.length; i++) {
			V1State.Pose other = V1State.forFrame(frame + LAGS[i]);
			if (other == null || other.frame() != frame + LAGS[i]) {
				continue;
			}

			java.util.Arrays.fill(grid, 0.0F);
			java.util.Arrays.fill(seen, 0);
			trace(other, plane, width, height, grid, seen);
			double[] o = offset(grid, seen);
			if (o != null) {
				LAG_PICTURES[i]++;
				LAG_OFF[i] += Math.sqrt(o[0] * o[0] + o[1] * o[1]);
			}
		}
	}

	/** The stain plane traced through {@code pose} onto the floor: blood summed per cell, and how many pixels landed in each. */
	private static void trace(final V1State.Pose pose, final ByteBuffer stains, final int width, final int height, final float[] grid, final int[] seen) {
		double[] area = floor;
		float deg = (float) (Math.PI / 180.0);
		Quaternionf q = new Quaternionf().rotationYXZ((float) Math.PI - pose.cyaw() * deg, -pose.cpitch() * deg, pose.croll() * deg);
		Vector3f forward = new Vector3f(0.0F, 0.0F, -1.0F).rotate(q);
		Vector3f up = new Vector3f(0.0F, 1.0F, 0.0F).rotate(q);
		Vector3f right = new Vector3f(1.0F, 0.0F, 0.0F).rotate(q);
		double tanV = Math.tan(Math.toRadians(pose.fov()) / 2.0);
		double tanH = tanV * width / height;
		for (int py = 0; py < height; py += 2) {
			double ny = 1.0 - (py + 0.5) / height * 2.0;
			for (int px = 0; px < width; px += 2) {
				double sx = (px + 0.5) / width * 2.0 - 1.0;
				double dx = forward.x + right.x * sx * tanH + up.x * ny * tanV;
				double dy = forward.y + right.y * sx * tanH + up.y * ny * tanV;
				double dz = forward.z + right.z * sx * tanH + up.z * ny * tanV;
				if (dy > -1.0E-4) {
					continue;
				}

				double t = (area[0] - pose.cy()) / dy;
				int cx = (int) Math.floor((pose.cx() + t * dx - area[1]) / CELL);
				int cz = (int) Math.floor((pose.cz() + t * dz - area[2]) / CELL);
				if (t <= 0.0 || cx < 0 || cz < 0 || cx >= nx || cz >= nz) {
					continue;
				}

				int c = cz * nx + cx;
				grid[c] += value(stains, py * width + px);
				seen[c]++;
			}
		}
	}

	/** At pixel {@code i}: how much blood, or whether the grey marker is there (opaque, grey: not the HUD's colours or white). */
	private static float value(final ByteBuffer plane, final int i) {
		if (!picture) {
			return (plane.get(i) & 0xFF) / 255.0F;
		}

		int r = plane.get(i * 4) & 0xFF, g = plane.get(i * 4 + 1) & 0xFF, b = plane.get(i * 4 + 2) & 0xFF, a = plane.get(i * 4 + 3) & 0xFF;
		return a > 230 && Math.abs(r - g) < 24 && Math.abs(g - b) < 24 && r > 40 && r < 215 ? 1.0F : 0.0F;
	}

	/**
	 * How far the blood in {@code grid} is shown off the reference (blocks east, south), the offset that matches it best over the cells both
	 * saw (coarse, then fine around the best); null if too few cells were seen by both.
	 */
	private static double[] offset(final float[] grid, final int[] seen) {
		int bestX = 0, bestZ = 0;
		double best = Double.MAX_VALUE;
		for (int pass = 0; pass < 2; pass++) {
			int step = pass == 0 ? 2 : 1, cx0 = pass == 0 ? 0 : bestX, cz0 = pass == 0 ? 0 : bestZ, reach = pass == 0 ? SEARCH : 2;
			for (int ox = cx0 - reach; ox <= cx0 + reach; ox += step) {
				for (int oz = cz0 - reach; oz <= cz0 + reach; oz += step) {
					double e = difference(grid, seen, ox, oz);
					if (e < best) {
						best = e;
						bestX = ox;
						bestZ = oz;
					}
				}
			}
		}

		// the picture shows at c what lies at c + offset: the blood is shown that much the other way
		return best == Double.MAX_VALUE ? null : new double[] {-bestX * CELL, -bestZ * CELL};
	}

	/** How unlike the reference this picture is with its cells moved by (ox, oz): the mean difference in blood over the cells both saw. */
	private static double difference(final float[] grid, final int[] seen, final int ox, final int oz) {
		double sum = 0.0;
		int n = 0;
		for (int z = Math.max(0, -oz); z < nz && z + oz < nz; z++) {
			for (int x = Math.max(0, -ox); x < nx && x + ox < nx; x++) {
				int c = z * nx + x, r = (z + oz) * nx + (x + ox);
				if (seen[c] > 0 && refSeen[r] > 0) {
					sum += Math.abs(grid[c] / seen[c] - ref[r] / refSeen[r]);
					n++;
				}
			}
		}

		return n < nx * nz / 8 ? Double.MAX_VALUE : sum / n;
	}

	/** Since the last call: how far the blood was shown off where it lies, through each frame's camera, and starts again. */
	static String take() {
		StringBuilder lags = new StringBuilder();
		for (int i = 0; i < LAGS.length; i++) {
			lags.append(String.format(Locale.ROOT, "%s frame %+d's camera %.3f", i == 0 ? "" : ",", LAGS[i], LAG_PICTURES[i] == 0 ? 0.0 : LAG_OFF[i] / LAG_PICTURES[i]));
			LAG_PICTURES[i] = 0;
			LAG_OFF[i] = 0.0;
		}

		String s = String.format(Locale.ROOT, "%d pictures: the blood shown %.3f blocks off where it lies on average (most %.3f; on average %.3f east, %.3f south)%s; traced through%s",
			pictures, pictures == 0 ? 0.0 : sumOff / pictures, mostOff, pictures == 0 ? 0.0 : sumX / pictures, pictures == 0 ? 0.0 : sumZ / pictures,
			unmatched > 0 ? ", " + unmatched + " not matched" : "", lags);
		pictures = 0;
		unmatched = 0;
		sumOff = mostOff = sumX = sumZ = 0.0;
		return s;
	}
}
