package dev.ukmc.ukpassthrough.client.mixin;

import dev.ukmc.ukpassthrough.client.Others;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Another player whose V1 ULTRAKILL draws for this one (round 34, {@link Others}) isn't drawn by Minecraft as well: its Steve would stand
 * inside its V1. Its name, shadow and what it holds go with it.
 */
@Mixin(EntityRenderDispatcher.class)
abstract class EntityRenderDispatcherMixin {
	@Inject(method = "shouldRender", at = @At("HEAD"), cancellable = true)
	private <E extends Entity> void ukpassthrough$otherV1(final E entity, final Frustum frustum, final double x, final double y, final double z, final float partial,
		final CallbackInfoReturnable<Boolean> cir) {
		if (Others.hidden(entity)) {
			cir.setReturnValue(false);
		}
	}
}
