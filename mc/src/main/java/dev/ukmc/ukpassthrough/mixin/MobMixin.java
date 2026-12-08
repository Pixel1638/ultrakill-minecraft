package dev.ukmc.ukpassthrough.mixin;

import dev.ukmc.ukpassthrough.Knocked;
import dev.ukmc.ukpassthrough.MeleeWindups;
import dev.ukmc.ukpassthrough.MobReach;
import dev.ukmc.ukpassthrough.server.ServerLink;
import dev.ukmc.ukpassthrough.server.V1Players;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Mob.class)
abstract class MobMixin {
	@Inject(method = "isWithinMeleeAttackRange", at = @At("HEAD"), cancellable = true)
	private void ukpassthrough$reachV1(final LivingEntity target, final CallbackInfoReturnable<Boolean> cir) {
		if (!(target instanceof ServerPlayer player) || !V1Players.driving(player)) {
			return;
		}

		AABB v1 = MobReach.v1Box(player);
		if (v1 == null) {
			return;
		}

		Mob self = (Mob) (Object) this;
		double max = MobReach.REACH * ServerLink.reachShare(player);
		AABB box = self.getBoundingBox().inflate(max, 0.0, max);
		cir.setReturnValue(box.intersects(v1));
	}

	@Inject(method = "serverAiStep", at = @At("HEAD"), cancellable = true)
	private void ukpassthrough$stunned(final CallbackInfo ci) {
		if (Knocked.stunned((Mob) (Object) this)) {
			ci.cancel();
		}
	}

	@Inject(method = "doHurtTarget", at = @At("HEAD"), cancellable = true)
	private void ukpassthrough$windUp(final Entity target, final CallbackInfoReturnable<Boolean> cir) {
		Mob self = (Mob) (Object) this;
		if (self.level() instanceof ServerLevel level && MeleeWindups.holdBack(self, level, target)) {
			cir.setReturnValue(false);
		}
	}
}
