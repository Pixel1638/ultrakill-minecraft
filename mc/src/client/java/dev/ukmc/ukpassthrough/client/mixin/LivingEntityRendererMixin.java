package dev.ukmc.ukpassthrough.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.ukmc.ukpassthrough.client.Oil;
import dev.ukmc.ukpassthrough.client.PlayerShapes;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Mobs with ULTRAKILL's gasoline on them look oiled (see Oil). Wolves and tropical fish have their own tint and stay as they are. Since
 * round 37 a player's model, as it's handed over to be drawn while ULTRAKILL's picture is shown, goes to ULTRAKILL cube by cube
 * (PlayerShapes), so its things behind the player stay behind it.
 */
@Mixin(LivingEntityRenderer.class)
abstract class LivingEntityRendererMixin {
	@Shadow protected EntityModel<?> model;

	@SuppressWarnings({"unchecked", "rawtypes"})
	@Inject(method = "submit(Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/level/CameraRenderState;)V",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/SubmitNodeCollector;submitModel(Lnet/minecraft/client/model/Model;Ljava/lang/Object;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/rendertype/RenderType;IIILnet/minecraft/client/renderer/texture/UvMapping;I)V"))
	private void ukpassthrough$playerShape(final LivingEntityRenderState state, final PoseStack poseStack, final SubmitNodeCollector collector, final CameraRenderState camera,
		final CallbackInfo ci) {
		if (state instanceof AvatarRenderState avatar && !avatar.isSpectator && PlayerShapes.wanted()) {
			// posed for this player now (the collector poses it again when it draws: the pose is the state's alone)
			((EntityModel) this.model).setupAnim(state);
			PlayerShapes.capture(avatar.id, this.model.root(), poseStack, camera.pos);
		}
	}
	@Inject(method = "extractRenderState(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;F)V", at = @At("TAIL"))
	private void ukpassthrough$oil(final LivingEntity entity, final LivingEntityRenderState state, final float partialTicks, final CallbackInfo ci) {
		((Oil.Tinted) state).ukpassthrough$setOil(Oil.amount(entity.getId()));
	}

	@Inject(method = "getModelTint", at = @At("RETURN"), cancellable = true)
	private void ukpassthrough$oiled(final LivingEntityRenderState state, final CallbackInfoReturnable<Integer> cir) {
		float oil = ((Oil.Tinted) state).ukpassthrough$oil();
		if (oil > 0.0F) {
			cir.setReturnValue(Oil.tint(cir.getReturnValueI(), oil));
		}
	}
}
