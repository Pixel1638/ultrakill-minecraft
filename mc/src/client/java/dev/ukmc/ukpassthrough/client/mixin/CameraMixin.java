package dev.ukmc.ukpassthrough.client.mixin;

import dev.ukmc.ukpassthrough.client.Control;
import dev.ukmc.ukpassthrough.client.FrameOverlay;
import dev.ukmc.ukpassthrough.client.SteveCamera;
import dev.ukmc.ukpassthrough.client.V1State;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.joml.Vector3fc;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * While V1 drives, Minecraft renders from V1's camera: its position, rotation (with roll) and field of view. In third
 * person that's the camera ULTRAKILL drew its picture from, behind or in front of V1; the camera stays "attached", so
 * Minecraft doesn't draw Steve there (V1's body is in ULTRAKILL's picture) or move the camera back a second time.
 * <p>
 * While Steve watches (round 36, V1 mode off: {@link Control#watching}) it's the other way round: Minecraft's own camera goes to
 * ULTRAKILL each frame, and the world is drawn from the one the picture shown over it was drawn from (a few frames older).
 */
@Mixin(Camera.class)
abstract class CameraMixin {
	private static final float DEG = (float) (Math.PI / 180.0);
	@Shadow @Final private static Vector3fc FORWARDS;
	@Shadow @Final private static Vector3fc UP;
	@Shadow @Final private static Vector3fc LEFT;
	@Shadow @Final private Vector3f forwards;
	@Shadow @Final private Vector3f up;
	@Shadow @Final private Vector3f left;
	@Shadow @Final private Quaternionf rotation;
	@Shadow private float xRot;
	@Shadow private float yRot;
	@Shadow private boolean detached;
	@Shadow private int matrixPropertiesDirty;
	@Shadow private Vec3 position;
	@Shadow private Entity entity;
	/** The pose of the picture shown this frame, for the field of view too (null: ULTRAKILL's newest). */
	@Unique private V1State.Pose ukpassthrough$shown;
	/**
	 * While Steve watches (round 36): Minecraft's own camera this frame, before the shown picture's took its place, since round 37 with
	 * its view bob and hurt tilt in it ({x, y, z, yaw, pitch, roll}, SteveCamera), or null; where Steve looks without them; his feet.
	 */
	@Unique private double[] ukpassthrough$own;
	@Unique private float ukpassthrough$lookYaw;
	@Unique private float ukpassthrough$lookPitch;
	@Unique private Vec3 ukpassthrough$feet;

	@Shadow
	protected abstract void setPosition(double x, double y, double z);

	@Inject(method = "alignWithEntity", at = @At("TAIL"))
	private void ukpassthrough$v1Camera(final float partialTicks, final CallbackInfo ci) {
		boolean watching = Control.watching();
		double[] own = watching ? SteveCamera.withShake(this.entity, partialTicks, this.position, this.rotation) : null;
		this.ukpassthrough$own = own;
		this.ukpassthrough$lookYaw = this.yRot;
		this.ukpassthrough$lookPitch = this.xRot;
		Entity steve = Minecraft.getInstance().player;
		this.ukpassthrough$feet = watching && steve != null ? steve.getPosition(partialTicks) : null;
		// the camera ULTRAKILL drew the picture shown this frame from (round 35), else its newest; while Steve watches, the camera this
		// Minecraft sent for the picture shown (round 36), else its own with the shake (round 37: Minecraft's bob is left out of the world's
		// projection then, and is here instead)
		V1State.Pose shown = FrameOverlay.beforeWorld();
		V1State.Pose p = shown != null ? shown : Control.driving() ? V1State.live() : own != null ? ownPose(own) : null;
		this.ukpassthrough$shown = shown;
		if (p == null) {
			return;
		}

		this.xRot = p.cpitch();
		this.yRot = p.cyaw();
		// what Camera.setRotation does, plus roll
		this.rotation.rotationYXZ((float) Math.PI - p.cyaw() * DEG, -p.cpitch() * DEG, p.croll() * DEG);
		FORWARDS.rotate(this.rotation, this.forwards);
		UP.rotate(this.rotation, this.up);
		LEFT.rotate(this.rotation, this.left);
		this.matrixPropertiesDirty |= 3;
		this.setPosition(p.cx(), p.cy(), p.cz());
		// Steve's own third person stays his (Minecraft draws him there)
		if (!watching) {
			this.detached = false;
		}

		float[] c = p.check();
		if (c != null) {
			// development: how far this camera is off the one ULTRAKILL drew from
			V1State.noteCameraError(angle(this.forwards, c[0], c[1], c[2]), angle(this.up, c[3], c[4], c[5]));
		}
	}

	@Unique
	private static V1State.Pose ownPose(final double[] c) {
		float yaw = (float) c[3], pitch = (float) c[4], roll = (float) c[5];
		return new V1State.Pose(c[0], c[1], c[2], yaw, pitch, roll, 70.0F, c[0], c[1], c[2], 0.0, 0.0, 0.0, c[0], c[1], c[2], yaw, pitch, roll, -1, System.nanoTime(), null);
	}

	private static float angle(final Vector3f a, final float x, final float y, final float z) {
		Vector3f b = new Vector3f(x, y, z);
		return b.lengthSquared() < 1.0E-8F ? 0.0F : (float) Math.toDegrees(a.angle(b.normalize()));
	}

	@Inject(method = "calculateFov", at = @At("HEAD"), cancellable = true)
	private void ukpassthrough$v1Fov(final float partialTicks, final CallbackInfoReturnable<Float> cir) {
		V1State.Pose p = !Control.driving() ? null : this.ukpassthrough$shown != null ? this.ukpassthrough$shown : V1State.live();
		if (p != null) {
			cir.setReturnValue(p.fov());
		}
	}

	/**
	 * While Steve watches (round 36): this frame's own camera and field of view go to ULTRAKILL, which draws its picture from them; the
	 * world is drawn with the field of view of the picture shown (the one it was drawn from), as with its place.
	 */
	@Inject(method = "calculateFov", at = @At("RETURN"), cancellable = true)
	private void ukpassthrough$steveFov(final float partialTicks, final CallbackInfoReturnable<Float> cir) {
		double[] own = this.ukpassthrough$own;
		if (own == null || !Control.watching()) {
			return;
		}

		Control.sendEye(own, cir.getReturnValueF(), this.ukpassthrough$feet, this.ukpassthrough$lookYaw, this.ukpassthrough$lookPitch);
		if (this.ukpassthrough$shown != null) {
			cir.setReturnValue(this.ukpassthrough$shown.fov());
		}
	}
}
