package dev.ukmc.ukpassthrough.mixin;

import dev.ukmc.ukpassthrough.server.V1Players;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Players hurt each other only while both have the mod's PvP setting on (round 36, the user's request: "if both players have it on they
 * can hurt each other"), whatever hurts: V1's weapons (ServerHits), a sword, an arrow. Minecraft asks this of the player hurt, with the
 * attacker (ServerPlayer.hurtServer); the server's own pvp rule and teams still decide after it.
 */
@Mixin(ServerPlayer.class)
abstract class ServerPlayerMixin {
	@Inject(method = "canHarmPlayer", at = @At("HEAD"), cancellable = true)
	private void ukpassthrough$bothWantPvp(final Player attacker, final CallbackInfoReturnable<Boolean> cir) {
		if (attacker instanceof ServerPlayer other && !V1Players.pvpBetween((ServerPlayer) (Object) this, other)) {
			cir.setReturnValue(false);
		}
	}
}
