package dev.ukmc.ukpassthrough.mixin;

import dev.ukmc.ukpassthrough.MeleeWindups;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.Bee;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.entity.monster.Zoglin;
import net.minecraft.world.entity.monster.hoglin.Hoglin;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin({IronGolem.class, Hoglin.class, Zoglin.class, Bee.class})
abstract class OwnAttackMobsMixin {
	@Inject(method = "doHurtTarget", at = @At("HEAD"), cancellable = true)
	private void ukpassthrough$windUp(final Entity target, final CallbackInfoReturnable<Boolean> cir) {
		Mob self = (Mob) (Object) this;
		if (self.level() instanceof ServerLevel level && MeleeWindups.holdBack(self, level, target)) {
			cir.setReturnValue(false);
		}
	}
}
