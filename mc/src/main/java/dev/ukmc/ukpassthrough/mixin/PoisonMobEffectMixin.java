package dev.ukmc.ukpassthrough.mixin;

import dev.ukmc.ukpassthrough.UKPassthrough;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MobEffect.class)
abstract class PoisonMobEffectMixin {
	@Inject(method = "applyEffectTick", at = @At("HEAD"))
	private void ukpassthrough$poisonStarts(final LivingEntity entity, final int amplifier, final CallbackInfo ci) {
		if ((Object) this == MobEffects.POISON) {
			UKPassthrough.poisonTick = true;
		}
	}

	@Inject(method = "applyEffectTick", at = @At("RETURN"))
	private void ukpassthrough$poisonEnds(final LivingEntity entity, final int amplifier, final CallbackInfo ci) {
		if ((Object) this == MobEffects.POISON) {
			UKPassthrough.poisonTick = false;
		}
	}
}
