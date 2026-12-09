package dev.ukmc.ukpassthrough.mixin;

import dev.ukmc.ukpassthrough.MobReach;
import dev.ukmc.ukpassthrough.UKPassthrough;
import dev.ukmc.ukpassthrough.server.ServerHits;
import dev.ukmc.ukpassthrough.server.ServerProgression;
import dev.ukmc.ukpassthrough.server.ServerRespawn;
import dev.ukmc.ukpassthrough.server.V1Players;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Player.class)
abstract class PlayerMixin {
	@Inject(method = "giveExperiencePoints", at = @At("HEAD"), cancellable = true)
	private void ukpassthrough$experienceToP(final int points, final CallbackInfo ci) {
		if (UKPassthrough.orbTouch && points > 0 && (Object) this instanceof ServerPlayer player && ServerProgression.take(player, points)) {
			ci.cancel();
		}
	}

	@Inject(method = "touch", at = @At("HEAD"), cancellable = true)
	private void ukpassthrough$nothingWhileDead(final Entity entity, final CallbackInfo ci) {
		if (V1Players.dead((Entity) (Object) this)) {
			ci.cancel();
		}
	}

	@Inject(method = "tick", at = @At(value = "FIELD", target = "Lnet/minecraft/world/entity/player/Player;noPhysics:Z", opcode = Opcodes.PUTFIELD, shift = At.Shift.AFTER))
	private void ukpassthrough$ghost(final CallbackInfo ci) {
		if (V1Players.driving((Entity) (Object) this)) {
			((Entity) (Object) this).noPhysics = true;
			if ((Object) this instanceof ServerPlayer player && player.isAlive() && player.getHealth() < player.getMaxHealth()) {
				player.setHealth(player.getMaxHealth());
			}
		}
	}

	@Inject(method = "travel", at = @At("HEAD"), cancellable = true)
	private void ukpassthrough$stayOnV1(final Vec3 input, final CallbackInfo ci) {
		if ((Object) this instanceof ServerPlayer player && V1Players.driving(player)) {
			ci.cancel();
		}
	}

	@Inject(method = "attack", at = @At("HEAD"))
	private void ukpassthrough$attackStarts(final Entity target, final CallbackInfo ci) {
		this.ukpassthrough$strikeStarts();
	}

	@Inject(method = "attack", at = @At("RETURN"))
	private void ukpassthrough$attackEnds(final Entity target, final CallbackInfo ci) {
		UKPassthrough.striking = null;
	}

	private void ukpassthrough$strikeStarts() {
		if ((Object) this instanceof ServerPlayer player && V1Players.driving(player)) {
			UKPassthrough.striking = player;
		}
	}

	@Inject(method = "actuallyHurt", at = @At("HEAD"), cancellable = true)
	private void ukpassthrough$toV1(final DamageSource source, final float amount, final CallbackInfo ci) {
		if (!((Object) this instanceof ServerPlayer player) || !V1Players.driving(player)) {
			return;
		}

		ci.cancel();
		if (source.is(DamageTypes.FELL_OUT_OF_WORLD)) {
			ServerRespawn.fellOutOfWorld(player, source);
			return;
		}

		if (source.is(DamageTypes.FALL) || source.is(DamageTypes.DROWN) || source.is(DamageTypes.STARVE) || source.is(DamageTypes.IN_WALL)
			|| source.is(DamageTypes.CRAMMING) || source.is(DamageTypes.FLY_INTO_WALL) || player.isInvulnerableTo(source)) {
			return;
		}

		LivingEntityInvoker steps = (LivingEntityInvoker) player;
		float left = steps.ukpassthrough$afterMagic(source, steps.ukpassthrough$afterArmor(source, amount));
		float absorbed = Math.min(player.getAbsorptionAmount(), left);
		if (absorbed > 0.0F) {
			player.setAbsorptionAmount(player.getAbsorptionAmount() - absorbed);
			left -= absorbed;
		}

		String type = source.typeHolder().unwrapKey().map(k -> k.location().toString()).orElse("unknown");
		if (source.getDirectEntity() instanceof Mob mob) {
			AABB v1 = MobReach.v1Box(player);
			UKPassthrough.LOG.info("melee hit from {} {}: V1 {} blocks past its box, the player on the server {} (a mob reaches V1 {}, Steve {})", type, mob.getId(),
				v1 == null ? "?" : String.format(java.util.Locale.ROOT, "%.2f", MobReach.gap(mob, v1)), String.format(java.util.Locale.ROOT, "%.2f", MobReach.gap(mob, player.getBoundingBox())),
				String.format(java.util.Locale.ROOT, "%.2f", MobReach.REACH * dev.ukmc.ukpassthrough.server.ServerLink.reachShare(player)), String.format(java.util.Locale.ROOT, "%.2f", MobReach.REACH));
		}

		UKPassthrough.LOG.info("player damage {} ({}) goes to {}'s V1: {} after armor, effects and absorption{}", amount, type, player.getName().getString(), left,
			UKPassthrough.poisonTick ? ", can't kill" : "");
		if (left > 0.0F) {
			player.getCombatTracker().recordDamage(source, left);
			ServerHits.hurtV1(player, left, type, source.is(DamageTypeTags.IS_EXPLOSION), source.getDirectEntity(), UKPassthrough.poisonTick);
		}
	}
}
