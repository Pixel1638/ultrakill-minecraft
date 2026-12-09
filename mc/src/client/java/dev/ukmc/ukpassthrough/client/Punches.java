package dev.ukmc.ukpassthrough.client;

import com.google.gson.JsonObject;
import dev.ukmc.ukpassthrough.server.ServerPunches;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.animal.allay.Allay;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;

final class Punches {
	static final int IRON = 3;
	static final Item[] JACKHAMMER_TOOLS = ServerPunches.JACKHAMMER_TOOLS;

	private Punches() {
	}

	static void onPunch(final JsonObject m) {
		JsonObject out = m.deepCopy();
		out.addProperty("dig", Math.max(0.0, ModSettings.get().punchDigging));
		out.addProperty("glass", ModSettings.get().glassShatters);
		ServerLink.send(out);
	}

	static void onHammer(final JsonObject m) {
		JsonObject out = m.deepCopy();
		out.addProperty("tool", Mth.clamp(ModSettings.get().jackhammer, 0, JACKHAMMER_TOOLS.length - 1));
		ServerLink.send(out);
	}

	static boolean usable(final LivingEntity mob, final Player player) {
		return mob instanceof AbstractVillager
			|| mob instanceof TamableAnimal pet && pet.isTame() && pet.isOwnedBy(player)
			|| mob instanceof Allay allay && allay.hasItemInHand();
	}

	static void onUse(final JsonObject m) {
		ServerLink.send(m);
	}
}
