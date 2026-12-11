package dev.ukmc.ukpassthrough.client;

import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Steve's camera with Minecraft's view bob and hurt tilt in it (round 37, the user: "view bobbing and stuff didnt work as steve").
 * Minecraft puts both into its projection after the camera (GameRenderer.bobHurt and bobView, which the mod leaves out while ULTRAKILL's
 * picture is shown: ULTRAKILL's picture can't follow a change it never sees, and its enemies and blood slid on the world). Here the same
 * shake becomes part of the camera itself: the camera ULTRAKILL draws its picture from, and the one Minecraft draws its world from, so
 * both shake together. Only the rigid part: the nausea and portal wobble (a stretch of the view) stays Minecraft's own. Client thread.
 */
public final class SteveCamera {
	private static final float DEG = (float) (Math.PI / 180.0);
	private static final float PI = (float) Math.PI;

	/** Development (demo 54): the most the shake turned the camera's roll and moved it since the last {@link #takeStats}. */
	private static double mostRoll;
	private static double mostMove;

	private SteveCamera() {
	}

	/** Development: the shake's most roll (degrees) and move (blocks) since the last call, and starts again. */
	static String takeStats() {
		String s = String.format(java.util.Locale.ROOT, "the view's shake turned the camera's roll by at most %.2f degrees and moved it at most %.3f blocks", mostRoll, mostMove);
		mostRoll = 0.0;
		mostMove = 0.0;
		return s;
	}

	/**
	 * The camera at {@code position}, turned by {@code rotation} (Camera's own, before the shake), with the shake of {@code entity} (the
	 * camera's entity) this frame: {x, y, z, yaw, pitch, roll} in Minecraft's terms (as Camera sets its rotation: rotationYXZ(180 - yaw,
	 * -pitch, roll)).
	 */
	public static double[] withShake(final Entity entity, final float partialTicks, final Vec3 position, final Quaternionf rotation) {
		Matrix4f shake = shake(entity, partialTicks);
		// Minecraft draws with projection x shake x view: the same picture comes from the camera turned and moved by the shake's inverse
		Matrix4f inverse = shake.invert(new Matrix4f());
		Vector3f move = rotation.transform(inverse.getTranslation(new Vector3f()), new Vector3f());
		Quaternionf turned = new Quaternionf(rotation).mul(inverse.getUnnormalizedRotation(new Quaternionf()).normalize());
		Vector3f e = turned.getEulerAnglesYXZ(new Vector3f());
		mostRoll = Math.max(mostRoll, Math.abs(e.z / DEG));
		mostMove = Math.max(mostMove, move.length());
		return new double[] {position.x + move.x, position.y + move.y, position.z + move.z, Mth.wrapDegrees((PI - e.y) / DEG), -e.x / DEG, e.z / DEG};
	}

	/** GameRenderer.bobHurt, then bobView (when Minecraft's own View Bobbing option is on), as one matrix. */
	private static Matrix4f shake(final Entity entity, final float partialTicks) {
		Minecraft minecraft = Minecraft.getInstance();
		Matrix4f m = new Matrix4f();
		if (entity instanceof LivingEntity living) {
			float hurt = living.hurtTime - partialTicks;
			if (living.isDeadOrDying()) {
				float dying = Math.min(living.deathTime + partialTicks, 20.0F);
				m.rotate(Axis.ZP.rotationDegrees(40.0F - 8000.0F / (dying + 200.0F)));
			}

			if (hurt >= 0.0F && living.hurtDuration > 0) {
				float f = hurt / living.hurtDuration;
				f = Mth.sin(f * f * f * f * PI);
				float direction = living.getHurtDir();
				m.rotate(Axis.YP.rotationDegrees(-direction));
				m.rotate(Axis.ZP.rotationDegrees((float) (-f * 14.0 * minecraft.options.damageTiltStrength().get())));
				float walk = Mth.lerp(partialTicks, player.walkDistO, player.walkDist);
			}
		}

		if (minecraft.options.bobView().get() && entity instanceof AbstractClientPlayer player) {
			float walk = player.avatarState().getBackwardsInterpolatedWalkDistance(partialTicks);
			float bob = Mth.lerp(partialTicks, player.oBob, player.bob);
			m.translate(Mth.sin(walk * PI) * bob * 0.5F, -Math.abs(Mth.cos(walk * PI) * bob), 0.0F);
			m.rotate(Axis.ZP.rotationDegrees(Mth.sin(walk * PI) * bob * 3.0F));
			m.rotate(Axis.XP.rotationDegrees(Math.abs(Mth.cos(walk * PI - 0.2F) * bob) * 5.0F));
		}

		return m;
	}
}
