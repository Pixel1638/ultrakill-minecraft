package dev.ukmc.ukpassthrough.mixin;

import dev.ukmc.ukpassthrough.UKPassthrough;
import dev.ukmc.ukpassthrough.server.ServerHits;
import dev.ukmc.ukpassthrough.server.V1Players;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LivingEntity.class)
abstract class LivingEntityMixin {
	@Unique
	private float ukpassthrough$beforeStrike = -1.0F;
	@Unique
	private float ukpassthrough$beforeBoost = -1.0F;

	@Inject(method = "hurt", at = @At("HEAD"))
	private void ukpassthrough$strikeStarts(final DamageSource source, final float amount, final CallbackInfoReturnable<Boolean> cir) {
		LivingEntity self = (LivingEntity) (Object) this;
		if (!(self.level() instanceof ServerLevel level)) {
			return;
		}
		Player striking = UKPassthrough.striking;
		this.ukpassthrough$beforeStrike = striking != null && self != striking && source.getEntity() == striking ? self.getHealth() + self.getAbsorptionAmount() : -1.0F;
		Integer until = source.getDirectEntity() == null ? null : UKPassthrough.boosted.get(source.getDirectEntity().getId());
		boolean boosted = until != null && level.getServer().getTickCount() <= until && !(self instanceof Player);
		this.ukpassthrough$beforeBoost = boosted ? self.getHealth() + self.getAbsorptionAmount() : -1.0F;
	}

	@Inject(method = "hurt", at = @At("RETURN"))
	private void ukpassthrough$strikeEnds(final DamageSource source, final float amount, final CallbackInfoReturnable<Boolean> cir) {
		LivingEntity self = (LivingEntity) (Object) this;
		if (self.level().isClientSide()) {
			return;
		}
		float boostedBefore = this.ukpassthrough$beforeBoost;
		this.ukpassthrough$beforeBoost = -1.0F;
		if (boostedBefore >= 0.0F && cir.getReturnValue() && source.getEntity() instanceof ServerPlayer booster) {
			ServerHits.boosted(booster, self, Math.max(0.0F, boostedBefore - self.getHealth() - self.getAbsorptionAmount()), self.isDeadOrDying());
		}

		float before = this.ukpassthrough$beforeStrike;
		this.ukpassthrough$beforeStrike = -1.0F;
		Player striking = UKPassthrough.striking;
		if (before < 0.0F || !(striking instanceof ServerPlayer player) || !cir.getReturnValue()) {
			return;
		}

		ServerHits.struck(player, self, Math.max(0.0F, before - self.getHealth() - self.getAbsorptionAmount()), self.isDeadOrDying(), striking.getMainHandItem());
	}

	@Inject(method = "decreaseAirSupply", at = @At("HEAD"), cancellable = true)
	private void ukpassthrough$v1Breathes(final int currentAir, final CallbackInfoReturnable<Integer> cir) {
		if (V1Players.driving((LivingEntity) (Object) this)) {
			cir.setReturnValue(currentAir);
		}
	}

	@Inject(method = "heal", at = @At("HEAD"))
	private void ukpassthrough$healV1(final float amount, final CallbackInfo ci) {
		if (amount > 0.0F && (Object) this instanceof ServerPlayer player && V1Players.driving(player) && player.isAlive()) {
			ServerHits.healV1(player, amount);
		}
	}

	@Inject(method = "knockback", at = @At("HEAD"))
	private void ukpassthrough$knockV1(final double strength, final double x, final double z, final CallbackInfo ci) {
		if (!((Object) this instanceof ServerPlayer player) || !V1Players.driving(player) || ServerHits.weaponHit) {
			return;
		}

		double s = strength * (1.0 - player.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE));
		double length = Math.sqrt(x * x + z * z);
		if (s <= 0.0 || length < 1.0E-5) {
			return;
		}

		ServerHits.pushV1(player, new Vec3(-x / length * s, Math.min(0.4, s), -z / length * s), "knockback");
	}
}
