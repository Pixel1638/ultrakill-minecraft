package dev.ukmc.ukpassthrough.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import dev.ukmc.ukpassthrough.client.Control;
import dev.ukmc.ukpassthrough.client.FrameOverlay;
import dev.ukmc.ukpassthrough.client.PlayerShapes;
import dev.ukmc.ukpassthrough.client.StainMask;
import dev.ukmc.ukpassthrough.client.V1Hand;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.state.level.FirstPersonHandsAndItemsRenderState;
import net.minecraft.client.renderer.state.level.PlayerRenderState;
import net.minecraft.world.entity.HumanoidArm;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * While V1 drives: no Steve hand (V1's arms come from ULTRAKILL; an item V1 holds that isn't a block is Minecraft's, drawn
 * on the left), and none of Minecraft's own view movement on top of
 * V1's camera: the hurt tilt (Steve's damage event still arrives, though V1 takes the damage), the walking bob, and the
 * nausea and portal wobble. ULTRAKILL's picture can't follow them, so against a world that tilts on its own, the blood
 * and shots in the picture looked stuck to the screen. ULTRAKILL's own shake and tilt come through V1's camera.
 * <p>
 * While Steve watches (round 36), the world's bob and hurt tilt likewise, but since round 37 they're in Steve's camera instead
 * (SteveCamera), so they show; his hand keeps Minecraft's own, and the nausea wobble is his as in Minecraft.
 */
@Mixin(GameRenderer.class)
abstract class GameRendererMixin {
	/** The hand is being drawn: Minecraft's bob on it is its own (round 37, while Steve watches). */
	@Unique private static boolean ukpassthrough$inHand;

	@Inject(method = "renderItemInHand", at = @At("HEAD"), cancellable = true)
	private void ukpassthrough$noHand(final CameraRenderState camera, final PlayerRenderState player, final GpuTextureView depth, final CallbackInfo ci) {
		if (!Control.driving()) {
			// drawn as Minecraft draws it (Steve's hand): the RETURN below sets this back
			ukpassthrough$inHand = true;
			return;
		}

		if (V1Hand.drawsItem() && player.avatarRenderState != null) {
			// V1 holds an item (not a block) in its blue hand, its left: Steve's main hand item, drawn on that side alone, as
			// Minecraft draws an offhand item (swings, eating and drawing a bow included)
			player.avatarRenderState.mainArm = HumanoidArm.LEFT;
			player.firstPersonHandsAndItems.handRenderSelection = FirstPersonHandsAndItemsRenderState.HandRenderSelection.RENDER_MAIN_HAND_ONLY;
			return;
		}

		ci.cancel();
	}

	// the item V1 holds is drawn (or since round 36 Steve's hand, while he watches): keep the blood off it (StainMask)
	@Inject(method = "renderItemInHand", at = @At("RETURN"))
	private void ukpassthrough$heldItemDrawn(final CameraRenderState camera, final PlayerRenderState player, final GpuTextureView depth, final CallbackInfo ci) {
		ukpassthrough$inHand = false;
		if ((Control.driving() && V1Hand.drawsItem()) || Control.watching()) {
			StainMask.heldItemDrawn(depth);
		}
	}

	// while Steve watches (round 36) the world's too, whose camera ULTRAKILL's picture is drawn from: since round 37 the camera itself carries
	// the bob and hurt tilt (SteveCamera), and Steve's hand keeps its own
	@Inject(method = {"bobHurt", "bobView"}, at = @At("HEAD"), cancellable = true)
	private void ukpassthrough$noBob(final CameraRenderState camera, final PoseStack poseStack, final CallbackInfo ci) {
		if (Control.driving() || (Control.watching() && !ukpassthrough$inHand)) {
			ci.cancel();
		}
	}

	// the world and the held item are drawn, the GUI (ULTRAKILL's picture and stains) not yet: how much blood each pixel takes, from this
	// frame's depth (round 35: worked out when the GUI was gathered, it came from the frame before)
	@Inject(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/render/GuiRenderer;render()V"))
	private void ukpassthrough$beforeGui(final CallbackInfo ci) {
		FrameOverlay.beforeGui();
		// the players drawn this frame, as posed (round 37)
		PlayerShapes.flush();
	}

	@Inject(method = "renderLevel", at = @At("HEAD"))
	private void ukpassthrough$noWobble(final CallbackInfo ci) {
		// not while Steve watches (round 37: the wobble is his, and stretches the view in a way ULTRAKILL's picture can't follow, rarely)
		if (Control.driving()) {
			// only the world's projection reads these; the purple portal overlay is the HUD's and reads the player's own
			PlayerRenderState player = ((GameRenderer) (Object) this).gameRenderState().levelRenderState.playerRenderState;
			player.portalEffectIntensity = 0.0F;
			player.nauseaEffectIntensity = 0.0F;
		}
	}
}
