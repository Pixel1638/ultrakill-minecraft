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

/**
 * While V1 drives, the player's healing (instant health, regeneration below full health) goes to V1, and so does the
 * knockback it takes: worked out as LivingEntity.knockback does (knockback resistance, netherite's, takes its share; a
 * hop of at most 0.4 up), but without Steve's own motion, which collects nonsense while V1 moves him.
 * <p>
 * A mob the player's own attack hurts while V1 drives (UKPassthrough.striking: the weapon in V1's hand) goes to ULTRAKILL,
 * with what it lost, for blood and style points there; so does one a projectile V1 boosted hurts (UKPassthrough.boosted,
 * round 20).
 */
@Mixin(LivingEntity.class)
abstract class LivingEntityMixin {
	/** Its health and absorption before a hurt from the player's attack, or -1. */
	@Unique
	private float ukpassthrough$beforeStrike = -1.0F;
	/** Its health and absorption before a hurt from a projectile V1 boosted, or -1. */
	@Unique
	private float ukpassthrough$beforeBoost = -1.0F;

	@Inject(method = "hurtServer", at = @At("HEAD"))
	private void ukpassthrough$strikeStarts(final ServerLevel level, final DamageSource source, final float amount, final CallbackInfoReturnable<Boolean> cir) {
		LivingEntity self = (LivingEntity) (Object) this;
		Player striking = UKPassthrough.striking;
		this.ukpassthrough$beforeStrike = striking != null && self != striking && source.getEntity() == striking ? self.getHealth() + self.getAbsorptionAmount() : -1.0F;
		Integer until = source.getDirectEntity() == null ? null : UKPassthrough.boosted.get(source.getDirectEntity().getId());
		boolean boosted = until != null && level.getServer().getTickCount() <= until && !(self instanceof Player);
		this.ukpassthrough$beforeBoost = boosted ? self.getHealth() + self.getAbsorptionAmount() : -1.0F;
	}

	@Inject(method = "hurtServer", at = @At("RETURN"))
	private void ukpassthrough$strikeEnds(final ServerLevel level, final DamageSource source, final float amount, final CallbackInfoReturnable<Boolean> cir) {
		LivingEntity self = (LivingEntity) (Object) this;
		float boostedBefore = this.ukpassthrough$beforeBoost;
		this.ukpassthrough$beforeBoost = -1.0F;
		// the projectile belongs to the player whose V1 boosted it (the parry made it so)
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

	/**
	 * V1 doesn't breathe (round 35, the user's report: the drowning sound played when V1 had been under water a while): the player's air
	 * doesn't run down while V1 drives, so there's no drowning hurt, its sound or bubbles. On the client it answers for its own player.
	 */
	@Inject(method = "canBreatheUnderwater", at = @At("HEAD"), cancellable = true)
	private void ukpassthrough$v1Breathes(final CallbackInfoReturnable<Boolean> cir) {
		if (V1Players.driving((LivingEntity) (Object) this)) {
			cir.setReturnValue(true);
		}
	}

	@Inject(method = "heal", at = @At("HEAD"))
	private void ukpassthrough$healV1(final float amount, final CallbackInfo ci) {
		if (amount > 0.0F && (Object) this instanceof ServerPlayer player && V1Players.driving(player) && player.isAlive()) {
			ServerHits.healV1(player, amount);
		}
	}

	@Inject(method = "knockback(DDDLnet/minecraft/world/damagesource/DamageSource;FZ)V", at = @At("HEAD"))
	private void ukpassthrough$knockV1(final double strength, final double x, final double z, final DamageSource source, final float unused, final boolean alsoUnused, final CallbackInfo ci) {
		if (!((Object) this instanceof ServerPlayer player) || !V1Players.driving(player) || ServerHits.weaponHit) {
			return;
		}

		double s = strength * (1.0 - player.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE));
		double length = Math.sqrt(x * x + z * z);
		if (s <= 0.0 || length < 1.0E-5) {
			return;
		}

		// (x, z) points from the player towards what hit it; the push goes the other way
		ServerHits.pushV1(player, new Vec3(-x / length * s, Math.min(0.4, s), -z / length * s), source == null ? "knockback" : "knockback (" + source.typeHolder().getRegisteredName() + ")");
	}
}
