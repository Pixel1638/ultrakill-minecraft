package dev.ukmc.ukpassthrough.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.blaze3d.vertex.PoseStack;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * The players Minecraft draws itself, as their models are posed this frame (round 37, the user: "in third person the box around steve
 * was still a bit too big so lets get it exact"): this player as Steve in third person, and others drawn as Steve (not those whose V1
 * ULTRAKILL draws: Minecraft leaves them out). As each player's model is handed over to be drawn (LivingEntityRendererMixin), every cube
 * of it (head, body, arms, legs, as they swing) is taken in world space; once the world is drawn they go to ULTRAKILL
 * ({"t":"shapes","b":[entity id, cubes, then each cube's x, y, z, turn x, y, z, w, size x, y, z, ...]}, blocks), which puts a depth-only
 * box at each, so its things behind the player stay behind it (uk/src/Mobs.cs). Round 36's boxes were the player's outline from its size
 * alone. Render thread.
 */
public final class PlayerShapes {
	/** The outer layers (hat, jacket, sleeves, trousers) lie on the inner cubes: left out. */
	private static final String[] OUTER = {"hat", "jacket", "sleeve", "pants"};

	private static final List<Number> FRAME = new ArrayList<>();
	private static boolean sentAny;

	private PlayerShapes() {
	}

	/** Whether this frame's players are wanted: ULTRAKILL's picture is on the screen. */
	public static boolean wanted() {
		return Control.picture() && UkLink.get().connected();
	}

	/**
	 * LivingEntityRendererMixin, as a player's model is handed over to be drawn: {@code root} posed for it, {@code poseStack} as the
	 * renderer left it for the model (relative to the camera at {@code camera}).
	 */
	public static void capture(final int id, final ModelPart root, final PoseStack poseStack, final Vec3 camera) {
		List<float[]> cubes = new ArrayList<>();
		root.visit(poseStack, (pose, path, index, cube) -> {
			for (String outer : OUTER) {
				if (path.contains(outer)) {
					return;
				}
			}

			Matrix4f m = pose.pose();
			// a cube's corners are in sixteenths of a block in its part's space
			Vector3f centre = m.transformPosition((cube.minX + cube.maxX) / 32.0F, (cube.minY + cube.maxY) / 32.0F, (cube.minZ + cube.maxZ) / 32.0F, new Vector3f());
			Vector3f scale = m.getScale(new Vector3f());
			Quaternionf turn = m.getNormalizedRotation(new Quaternionf());
			cubes.add(new float[] {centre.x, centre.y, centre.z, turn.x, turn.y, turn.z, turn.w, (cube.maxX - cube.minX) / 16.0F * scale.x,
				(cube.maxY - cube.minY) / 16.0F * scale.y, (cube.maxZ - cube.minZ) / 16.0F * scale.z});
		});

		if (cubes.isEmpty()) {
			return;
		}

		FRAME.add(id);
		FRAME.add(cubes.size());
		for (float[] c : cubes) {
			FRAME.add(round(camera.x + c[0]));
			FRAME.add(round(camera.y + c[1]));
			FRAME.add(round(camera.z + c[2]));
			for (int i = 3; i < 10; i++) {
				FRAME.add(Math.round(c[i] * 10000.0F) / 10000.0F);
			}
		}
	}

	/** GameRendererMixin, once the world is drawn: this frame's players to ULTRAKILL (one empty list after the last). */
	public static void flush() {
		if (FRAME.isEmpty() && !sentAny) {
			return;
		}

		JsonArray b = new JsonArray();
		FRAME.forEach(b::add);
		JsonObject m = UkLink.type("shapes");
		m.add("b", b);
		UkLink.get().send(m);
		sentAny = !FRAME.isEmpty();
		FRAME.clear();
	}

	private static double round(final double v) {
		return Math.round(v * 1000.0) / 1000.0;
	}
}
