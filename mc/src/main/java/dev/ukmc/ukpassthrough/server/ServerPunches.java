package dev.ukmc.ukpassthrough.server;

import com.google.gson.JsonObject;
import dev.ukmc.ukpassthrough.UKPassthrough;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.advancements.triggers.CriteriaTriggers;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * V1's fists on Minecraft's blocks, on the server (round 13; round 34: the server's half of the client's Punches, for whichever player
 * sent it, each with its own digging). A punch that hit nothing of ULTRAKILL's comes as {"t":"punch","h":heavy,"p":[V1's eyes],"d":[its
 * look],"r":reach in blocks,"dig":the player's punch digging setting,"glass":whether glass shatters}, and the block it reaches is found
 * along that line as Minecraft's own crosshair finds it (outline shapes, so buttons, levers, torches and open fence gates count):
 * <ul>
 * <li>the Feedbacker (the blue arm) uses it as a right click with an empty hand does: doors, trapdoors, fence gates, buttons, levers,
 * chests, crafting tables, furnaces, beds, note blocks.</li>
 * <li>the Knuckleblaster (the red arm) digs at it as Steve's bare hand would, a second of digging a punch, with Minecraft's cracks, and
 * breaks it once that's done: drops, stats and the block's own rules as when Steve mines it. Only blocks that drop something by hand
 * or need no time at all break; in creative every punch breaks the block, as a click does there. Glass and ice shatter at the first
 * punch (round 23).</li>
 * <li>the Jackhammer's strike ({"t":"hammer",...,"tool":0 to 5}, round 27) mines it at once as the pickaxe the player's balance
 * settings say ({@link #JACKHAMMER_TOOLS}) would.</li>
 * </ul>
 * The Feedbacker on a mob a right click with an empty hand does something to (villagers, the player's own pets, an allay holding
 * something; the client's MobStream marks them) comes as {"t":"use","id":mob}, and the mob gets that right click. Steve's held item
 * takes no part: V1's fists are empty hands. Server thread.
 */
public final class ServerPunches {
	/** A Knuckleblaster punch digs as much as this many ticks of Steve's bare hand (it punches about once every 1.2 s), times the balance setting. */
	private static final float TICKS_PER_PUNCH = 20.0F;
	/** The pickaxes the Jackhammer can mine as (round 30's balance settings; none: it doesn't mine), iron the user's choice in round 27. */
	public static final Item[] JACKHAMMER_TOOLS = {null, Items.WOODEN_PICKAXE, Items.STONE_PICKAXE, Items.IRON_PICKAXE, Items.DIAMOND_PICKAXE, Items.NETHERITE_PICKAXE};
	/** What each of them can't mine (Minecraft's tags). */
	private static final List<TagKey<Block>> JACKHAMMER_CANT = Arrays.asList(null, BlockTags.INCORRECT_FOR_WOODEN_TOOL, BlockTags.INCORRECT_FOR_STONE_TOOL, BlockTags.INCORRECT_FOR_IRON_TOOL,
		BlockTags.INCORRECT_FOR_DIAMOND_TOOL, BlockTags.INCORRECT_FOR_NETHERITE_TOOL);
	/** Digging at a block that isn't punched again for this long (ticks) starts over, as when Steve stops mining. */
	private static final int FORGET_TICKS = 100;
	/** Done digging from here: three punches at a plank (a third each, in floats) add up to a hair under 1. */
	private static final float DONE = 0.999F;

	/** The block each player's V1 is digging, how far (0..1), the punch before and the state then. */
	private static final class Dig {
		BlockPos pos;
		BlockState state;
		float progress;
		int lastPunchTick;
	}

	private static final Map<UUID, Dig> DIGS = new HashMap<>();

	private ServerPunches() {
	}

	/** At load: digging that has stopped starts over, and its cracks go. */
	public static void register() {
		ServerTickEvents.END_SERVER_TICK.register(ServerPunches::tick);
	}

	static void onPunch(final ServerPlayer player, final JsonObject m) {
		boolean heavy = m.get("h").getAsBoolean();
		Vec3 eye = ServerLink.vec(m.getAsJsonArray("p"));
		Vec3 look = ServerLink.vec(m.getAsJsonArray("d"));
		double reach = m.get("r").getAsDouble();
		double dig = m.has("dig") ? m.get("dig").getAsDouble() : 1.0;
		boolean glass = !m.has("glass") || m.get("glass").getAsBoolean();
		punch(player, heavy, eye, look, reach, dig, glass);
	}

	/** {"t":"hammer","p":[V1's eyes],"d":[the strike's aim],"r":reach in blocks,"tool":the balance settings' pickaxe}. */
	static void onHammer(final ServerPlayer player, final JsonObject m) {
		Vec3 eye = ServerLink.vec(m.getAsJsonArray("p"));
		Vec3 look = ServerLink.vec(m.getAsJsonArray("d"));
		double reach = m.get("r").getAsDouble();
		int tool = m.has("tool") ? m.get("tool").getAsInt() : 3;
		hammer(player, eye, look, reach, tool);
	}

	/**
	 * Round 27, the user's request: "the player should be able to mine with the jackhammer, which should be able to mine anything that
	 * the iron pickaxe is able to mine"; one strike breaks it, the user's choice. The block the strike reaches, found as the punches find
	 * theirs, breaks as if Steve mined it with a fresh pickaxe: Minecraft's left click first, then its drops for that pickaxe (stone gives
	 * cobblestone, diamond ore a diamond, with experience), stats and the block's own rules. Not blocks the pickaxe isn't good enough for,
	 * nor unbreakable ones; in creative anything, as a click there. The pickaxe is only lent for the strike: it never stays. Since round 30
	 * the balance settings choose the pickaxe (wooden to netherite, or none: the Jackhammer doesn't mine).
	 */
	private static void hammer(final ServerPlayer player, final Vec3 eye, final Vec3 look, final double reach, final int toolSetting) {
		if (!V1Players.driving(player) || look.lengthSqr() < 1.0E-6 || player.isSpectator() || !player.isAlive()) {
			return;
		}

		ServerLevel level = player.level();
		BlockHitResult hit = level.clip(new ClipContext(eye, eye.add(look.normalize().scale(reach)), ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, player));
		if (hit.getType() != HitResult.Type.BLOCK) {
			UKPassthrough.LOG.info("V1's Jackhammer: no block within {} blocks", reach);
			return;
		}

		BlockPos pos = hit.getBlockPos();
		BlockState state = level.getBlockState(pos);
		boolean creative = player.isCreative();
		float hardness = state.getDestroySpeed(level, pos);
		if (!level.mayInteract(player, pos)) {
			return;
		}

		int tool = Math.clamp(toolSetting, 0, JACKHAMMER_TOOLS.length - 1);
		if (tool == 0) {
			UKPassthrough.LOG.info("V1's Jackhammer struck {} at {}: the balance settings say it doesn't mine", name(state), at(pos));
			return;
		}

		Item pickaxe = JACKHAMMER_TOOLS[tool];
		if (!creative && (hardness < 0.0F || state.is(JACKHAMMER_CANT.get(tool)))) {
			UKPassthrough.LOG.info("V1's Jackhammer struck {} at {}: {}", name(state), at(pos), hardness < 0.0F ? "it can't be broken" : "a " + name(pickaxe) + " can't mine it");
			return;
		}

		UKPassthrough.punchingPlayer = player;
		Inventory inventory = player.getInventory();
		ItemStack held = inventory.setSelectedItem(new ItemStack(pickaxe));
		try {
			if (!creative) {
				state.attack(level, pos, player);
				if (level.getBlockState(pos) != state) {
					// the click itself changed it (a dragon egg teleports away, redstone ore lights up)
					UKPassthrough.LOG.info("V1's Jackhammer struck {} at {}: it changed", name(state), at(pos));
					return;
				}
			}

			Dig dig = DIGS.get(player.getUUID());
			if (dig != null && pos.equals(dig.pos)) {
				// the Knuckleblaster's cracks on it
				forget(level, player);
			}

			boolean broken = player.gameMode.destroyBlock(pos);
			UKPassthrough.LOG.info("V1's Jackhammer mined {} at {}{}", name(state), at(pos), broken ? "" : ": Minecraft refused (adventure mode?)");
		} finally {
			// the lent pickaxe goes (not into the inventory), the player's own item comes back
			inventory.setSelectedItem(held);
			UKPassthrough.punchingPlayer = null;
		}
	}

	/** {"t":"use","id":mob}: the player's right click on the mob, with an empty hand. */
	static void onUse(final ServerPlayer player, final JsonObject m) {
		int id = m.get("id").getAsInt();
		if (!V1Players.driving(player)) {
			return;
		}

		ServerLevel level = player.level();
		Entity mob = level.getEntity(id);
		if (mob == null || !mob.isAlive() || player.isSpectator() || !player.isAlive()) {
			return;
		}

		UKPassthrough.punchingPlayer = player;
		ItemStack held = emptyHand(player);
		InteractionResult result;
		try {
			// where on the mob it was clicked only matters to armor stands
			result = player.interactOn(mob, InteractionHand.MAIN_HAND, mob.getBoundingBox().getCenter().subtract(mob.position()));
		} finally {
			giveBack(player, level, held);
			UKPassthrough.punchingPlayer = null;
		}

		UKPassthrough.LOG.info("V1's Feedbacker used {} {}: {}", BuiltInRegistries.ENTITY_TYPE.getKey(mob.getType()), id, result.consumesAction() ? "it did something" : "nothing to do");
	}

	private static void punch(final ServerPlayer player, final boolean heavy, final Vec3 eye, final Vec3 look, final double reach, final double digShare, final boolean glass) {
		if (!V1Players.driving(player) || look.lengthSqr() < 1.0E-6 || player.isSpectator() || !player.isAlive()) {
			return;
		}

		ServerLevel level = player.level();
		BlockHitResult hit = level.clip(new ClipContext(eye, eye.add(look.normalize().scale(reach)), ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, player));
		String fist = heavy ? "V1's Knuckleblaster" : "V1's Feedbacker";
		if (hit.getType() != HitResult.Type.BLOCK) {
			UKPassthrough.LOG.debug("{}: no block within {} blocks", fist, reach);
			return;
		}

		BlockPos pos = hit.getBlockPos();
		if (!level.mayInteract(player, pos)) {
			return;
		}

		// what the player does itself plays for everyone else; V1's punches don't come through the player's client, so the
		// player gets it too (ServerLevelMixin)
		UKPassthrough.punchingPlayer = player;
		try {
			if (heavy) {
				dig(level, player, pos, fist, digShare, glass);
			} else {
				use(level, player, hit, fist);
			}
		} finally {
			UKPassthrough.punchingPlayer = null;
		}
	}

	/** An empty hand's right click: the block's own use without an item, as ServerPlayerGameMode.useItemOn ends up doing. */
	private static void use(final ServerLevel level, final ServerPlayer player, final BlockHitResult hit, final String fist) {
		BlockPos pos = hit.getBlockPos();
		BlockState state = level.getBlockState(pos);
		InteractionResult result = state.useWithoutItem(level, player, hit);
		if (result.consumesAction()) {
			CriteriaTriggers.DEFAULT_BLOCK_USE.trigger(player, pos);
		}

		UKPassthrough.LOG.info("{} used {} at {}: {}", fist, name(state), at(pos), result.consumesAction() ? "it did something" : "nothing to do");
	}

	/**
	 * Steve's bare-handed mining, a punch at a time: Minecraft's left click on the block (note blocks play, redstone ore lights), then
	 * progress by the block's hardness and the player's own digging speed (Haste, Mining Fatigue, under water) with an empty hand.
	 */
	private static void dig(final ServerLevel level, final ServerPlayer player, final BlockPos pos, final String fist, final double digShare, final boolean glass) {
		BlockState state = level.getBlockState(pos);
		int now = level.getServer().getTickCount();
		Dig dig = DIGS.get(player.getUUID());
		if (dig == null || !pos.equals(dig.pos) || state != dig.state || now - dig.lastPunchTick > FORGET_TICKS) {
			forget(level, player);
			dig = new Dig();
			dig.pos = pos.immutable();
			dig.state = state;
			DIGS.put(player.getUUID(), dig);
		}

		dig.lastPunchTick = now;
		ItemStack held = emptyHand(player);
		try {
			// creative breaks at once, without the click (as ServerPlayerGameMode.handleBlockBreakAction)
			boolean creative = player.isCreative();
			if (!creative) {
				state.attack(level, pos, player);
				if (level.getBlockState(pos) != state) {
					// the click itself changed it (a dragon egg teleports away, redstone ore lights up)
					forget(level, player);
					return;
				}
			}

			float hardness = state.getDestroySpeed(level, pos);
			if (hardness >= 0.0F && glass && ServerBlockBreaks.glass(state)) {
				// glass and ice shatter at the first punch, as ULTRAKILL's glass does under the Knuckleblaster (round 23)
				boolean broken = player.gameMode.destroyBlock(pos);
				UKPassthrough.LOG.info("{} shattered {} at {}{}", fist, name(state), at(pos), broken ? "" : ": Minecraft refused (adventure mode?)");
				forget(level, player);
				return;
			}

			if (!creative && (hardness < 0.0F || state.requiresCorrectToolForDrops())) {
				UKPassthrough.LOG.info("{} punched {} at {}: {}", fist, name(state), at(pos), hardness < 0.0F ? "it can't be broken" : "it needs a tool, not a hand");
				forget(level, player);
				return;
			}

			dig.progress = creative ? 1.0F : dig.progress + state.getDestroyProgress(player, level, pos) * TICKS_PER_PUNCH * (float) Math.max(0.0, digShare);
			if (dig.progress < DONE) {
				// the cracks, under an id that isn't the player's: Minecraft sends a breaker's own cracks to everyone else
				level.destroyBlockProgress(cracksId(player), pos, (int) (dig.progress * 10.0F));
				SoundType sound = state.getSoundType();
				level.playSound(null, pos, sound.getHitSound(), SoundSource.BLOCKS, (sound.getVolume() + 1.0F) / 8.0F, sound.getPitch() * 0.5F);
				UKPassthrough.LOG.info(String.format(Locale.ROOT, "%s dug at %s at %s: %.2f of the way", fist, name(state), at(pos), dig.progress));
				return;
			}

			boolean broken = player.gameMode.destroyBlock(pos);
			UKPassthrough.LOG.info("{} broke {} at {}{}", fist, name(state), at(pos), broken ? "" : ": Minecraft refused (adventure mode?)");
			forget(level, player);
		} finally {
			giveBack(player, level, held);
		}
	}

	/** Nothing in the player's main hand, for one action; what was there, for {@link #giveBack}. */
	static ItemStack emptyHand(final ServerPlayer player) {
		return player.getInventory().setSelectedItem(ItemStack.EMPTY);
	}

	/** The main hand's item back; anything that landed in the emptied hand (an allay's item) goes into the inventory. */
	static void giveBack(final ServerPlayer player, final ServerLevel level, final ItemStack held) {
		Inventory inventory = player.getInventory();
		ItemStack landed = inventory.setSelectedItem(held);
		if (!landed.isEmpty() && !inventory.add(landed)) {
			player.spawnAtLocation(level, landed);
		}
	}

	/** No block being dug by {@code player}'s V1 any more, its cracks gone. */
	private static void forget(final ServerLevel level, final ServerPlayer player) {
		Dig dig = DIGS.remove(player.getUUID());
		if (dig != null && dig.pos != null) {
			level.destroyBlockProgress(cracksId(player), dig.pos, -1);
		}
	}

	/** Every server tick: digging that has stopped starts over, and its cracks go (and a player who left takes its digging with it). */
	private static void tick(final MinecraftServer server) {
		if (DIGS.isEmpty()) {
			return;
		}

		int now = server.getTickCount();
		for (Iterator<Map.Entry<UUID, Dig>> i = DIGS.entrySet().iterator(); i.hasNext();) {
			Map.Entry<UUID, Dig> e = i.next();
			ServerPlayer player = server.getPlayerList().getPlayer(e.getKey());
			if (player == null) {
				i.remove();
			} else if (now - e.getValue().lastPunchTick > FORGET_TICKS) {
				i.remove();
				player.level().destroyBlockProgress(cracksId(player), e.getValue().pos, -1);
			}
		}
	}

	private static int cracksId(final ServerPlayer player) {
		return -1 - player.getId();
	}

	private static String name(final BlockState state) {
		return BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString();
	}

	/** "iron pickaxe". */
	private static String name(final Item item) {
		return BuiltInRegistries.ITEM.getKey(item).getPath().replace('_', ' ');
	}

	private static String at(final BlockPos pos) {
		return pos.getX() + " " + pos.getY() + " " + pos.getZ();
	}
}
