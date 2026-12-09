package dev.ukmc.ukpassthrough.mixin;

import dev.ukmc.ukpassthrough.MeleeWindups;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.MagmaCube;
import net.minecraft.world.entity.monster.Slime;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin({Slime.class, MagmaCube.class})
abstract class AbstractCubeMobMixin {
	@Shadow
	protected abstract void dealDamage(LivingEntity target);

	@Inject(method = "dealDamage", at = @At("HEAD"), cancellable = true)
	private void ukpassthrough$windUp(final LivingEntity target, final CallbackInfo ci) {
		Mob self = (Mob) (Object) this;
		if (target instanceof ServerPlayer player && self.level() instanceof ServerLevel level && MeleeWindups.holdBack(self, level, player, () -> this.dealDamage(player))) {
			ci.cancel();
		}
	}
}
