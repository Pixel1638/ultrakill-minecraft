package dev.ukmc.ukpassthrough.client;

import com.google.gson.JsonObject;
import dev.ukmc.ukpassthrough.server.ServerPunches;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.animal.allay.Allay;
import net.minecraft.world.entity.npc.villager.AbstractVillager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;

/**
 * V1's fists on Minecraft's blocks (round 13; uk/src/Punches.cs on the other side), the client's side: ULTRAKILL's punch that hit
 * nothing of its own ({"t":"punch","h":heavy,"p":[V1's eyes],"d":[its look],"r":reach in blocks}), the Jackhammer's strike
 * ({"t":"hammer"}, round 27) and the Feedbacker on a mob a right click does something to ({"t":"use","id":mob}) go to the server with
 * this player's settings (how much a punch digs, whether glass shatters, the Jackhammer's pickaxe), where the block is used, dug or
 * mined, or the mob right clicked (server.ServerPunches, round 34). A screen that opens takes the keyboard and mouse back from V1 until
 * it's closed ({@link Control#inputToUltrakill}). Steve's held item takes no part: V1's fists are empty hands.
 */
final class Punches {
	/** The pickaxes the Jackhammer can mine as (round 30's balance settings; none: it doesn't mine), {@link #IRON} the user's choice in round 27. */
	static final int IRON = 3;
	static final Item[] JACKHAMMER_TOOLS = ServerPunches.JACKHAMMER_TOOLS;

	private Punches() {
	}

	/** From the link thread. */
	static void onPunch(final JsonObject m) {
		JsonObject out = m.deepCopy();
		out.addProperty("dig", Math.max(0.0, ModSettings.get().punchDigging));
		out.addProperty("glass", ModSettings.get().glassShatters);
		ServerLink.send(out);
	}

	/** From the link thread: {"t":"hammer","p":[V1's eyes],"d":[the strike's aim],"r":reach in blocks}, the Jackhammer's strike on the blocks. */
	static void onHammer(final JsonObject m) {
		JsonObject out = m.deepCopy();
		// the balance settings' pickaxe (round 30), an iron one unless changed
		out.addProperty("tool", Math.clamp(ModSettings.get().jackhammer, 0, JACKHAMMER_TOOLS.length - 1));
		ServerLink.send(out);
	}

	/**
	 * Client thread ({@link MobStream}): a right click with an empty hand does something to this mob, so the Feedbacker
	 * uses it instead of hitting it. Mobs that need an item for anything (cows, sheep, golems) and mobs a right click
	 * would mount (horses, saddled pigs: riding isn't there for V1 yet) aren't, and get punched.
	 */
	static boolean usable(final LivingEntity mob, final Player player) {
		return mob instanceof AbstractVillager
			|| mob instanceof TamableAnimal pet && pet.isTame() && pet.isOwnedBy(player)
			|| mob instanceof Allay allay && allay.hasItemInHand();
	}

	/** From the link thread: {"t":"use","id":mob}, the Feedbacker on a mob {@link #usable} said yes to. */
	static void onUse(final JsonObject m) {
		ServerLink.send(m);
	}
}
