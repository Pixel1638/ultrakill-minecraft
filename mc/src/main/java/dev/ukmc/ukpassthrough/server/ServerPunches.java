package dev.ukmc.ukpassthrough.server;

import com.google.gson.JsonObject;
import dev.ukmc.ukpassthrough.UKPassthrough;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.advancements.CriteriaTriggers;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

public final class ServerPunches {
	private static final float TICKS_PER_PUNCH = 20.0F;
	public static final Item[] JACKHAMMER_TOOLS = {null, Items.WOODEN_PICKAXE, Items.STONE_PICKAXE, Items.IRON_PICKAXE, Items.DIAMOND_PICKAXE, Items.NETHERITE_PICKAXE};
	private static final int FORGET_TICKS = 100;
	private static final float DONE = 0.999F;

	private static final class Dig {
		BlockPos pos;
		BlockState state;
		float progress;
		int lastPunchTick;
	}

	private static final Map<UUID, Dig> DIGS = new HashMap<>();

	private ServerPunches() {
	}

	public static void register() {
		ServerTickEvents.END_SERVER_TICK.register(ServerPunches::tick);
	}

	private static boolean cantMineWithTool(final BlockState state, final int tool) {
		if (!state.is(BlockTags.MINEABLE_WITH_PICKAXE) && state.requiresCorrectToolForDrops()) {
			return true;
		}
		if (tool <= 2 && (state.is(BlockTags.NEEDS_STONE_TOOL) || state.is(BlockTags.NEEDS_IRON_TOOL) || state.is(BlockTags.NEEDS_DIAMOND_TOOL))) {
			return true;
		}
		if (tool == 3 && (state.is(BlockTags.NEEDS_IRON_TOOL) || state.is(BlockTags.NEEDS_DIAMOND_TOOL))) {
			return true;
		}
		if (tool == 4 && state.is(BlockTags.NEEDS_DIAMOND_TOOL)) {
			return true;
		}
		return false;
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

	static void onHammer(final ServerPlayer player, final JsonObject m) {
		Vec3 eye = ServerLink.vec(m.getAsJsonArray("p"));
		Vec3 look = ServerLink.vec(m.getAsJsonArray("d"));
		double reach = m.get("r").getAsDouble();
		int tool = m.has("tool") ? m.get("tool").getAsInt() : 3;
		hammer(player, eye, look, reach, tool);
	}

	private static void hammer(final ServerPlayer player, final Vec3 eye, final Vec3 look, final double reach, final int toolSetting) {
		if (!V1Players.driving(player) || look.lengthSqr() < 1.0E-6 || player.isSpectator() || !player.isAlive()) {
			return;
		}

		ServerLevel level = player.serverLevel();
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

		int tool = Math.max(0, Math.min(JACKHAMMER_TOOLS.length - 1, toolSetting));
		if (tool == 0) {
			UKPassthrough.LOG.info("V1's Jackhammer struck {} at {}: the balance settings say it doesn't mine", name(state), at(pos));
			return;
		}

		Item pickaxe = JACKHAMMER_TOOLS[tool];
		if (!creative && (hardness < 0.0F || cantMineWithTool(state, tool))) {
			UKPassthrough.LOG.info("V1's Jackhammer struck {} at {}: {}", name(state), at(pos), hardness < 0.0F ? "it can't be broken" : "a " + name(pickaxe) + " can't mine it");
			return;
		}

		UKPassthrough.punchingPlayer = player;
		Inventory inventory = player.getInventory();
		ItemStack held = inventory.getSelected();
		inventory.items.set(inventory.selected, new ItemStack(pickaxe));
		try {
			if (!creative) {
				state.attack(level, pos, player);
				if (level.getBlockState(pos) != state) {
					UKPassthrough.LOG.info("V1's Jackhammer struck {} at {}: it changed", name(state), at(pos));
					return;
				}
			}

			Dig dig = DIGS.get(player.getUUID());
			if (dig != null && pos.equals(dig.pos)) {
				forget(level, player);
			}

			boolean broken = player.gameMode.destroyBlock(pos);
			UKPassthrough.LOG.info("V1's Jackhammer mined {} at {}{}", name(state), at(pos), broken ? "" : ": Minecraft refused (adventure mode?)");
		} finally {
			inventory.items.set(inventory.selected, held);
			UKPassthrough.punchingPlayer = null;
		}
	}

	static void onUse(final ServerPlayer player, final JsonObject m) {
		int id = m.get("id").getAsInt();
		if (!V1Players.driving(player)) {
			return;
		}

		ServerLevel level = player.serverLevel();
		Entity mob = level.getEntity(id);
		if (mob == null || !mob.isAlive() || player.isSpectator() || !player.isAlive()) {
			return;
		}

		UKPassthrough.punchingPlayer = player;
		ItemStack held = emptyHand(player);
		InteractionResult result;
		try {
			result = player.interactOn(mob, InteractionHand.MAIN_HAND);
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

		ServerLevel level = player.serverLevel();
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

	private static void use(final ServerLevel level, final ServerPlayer player, final BlockHitResult hit, final String fist) {
		BlockPos pos = hit.getBlockPos();
		BlockState state = level.getBlockState(pos);
		InteractionResult result = state.use(level, player, InteractionHand.MAIN_HAND, hit);
		if (result.consumesAction()) {
			CriteriaTriggers.ITEM_USED_ON_BLOCK.trigger(player, pos, ItemStack.EMPTY);
		}

		UKPassthrough.LOG.info("{} used {} at {}: {}", fist, name(state), at(pos), result.consumesAction() ? "it did something" : "nothing to do");
	}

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
			boolean creative = player.isCreative();
			if (!creative) {
				state.attack(level, pos, player);
				if (level.getBlockState(pos) != state) {
					forget(level, player);
					return;
				}
			}

			float hardness = state.getDestroySpeed(level, pos);
			if (hardness >= 0.0F && glass && ServerBlockBreaks.glass(state)) {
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
static ItemStack emptyHand(final ServerPlayer player) {
Inventory inventory = player.getInventory();
ItemStack prev = inventory.getSelected();
inventory.items.set(inventory.selected, ItemStack.EMPTY);
return prev;
}
static void giveBack(final ServerPlayer player, final ServerLevel level, final ItemStack held) {
Inventory inventory = player.getInventory();
ItemStack landed = inventory.getSelected();
inventory.items.set(inventory.selected, held);
if (!landed.isEmpty() && !inventory.add(landed)) {
player.spawnAtLocation(landed);
}
}
private static void forget(final ServerLevel level, final ServerPlayer player) {
Dig dig = DIGS.remove(player.getUUID());
if (dig != null && dig.pos != null) {
level.destroyBlockProgress(cracksId(player), dig.pos, -1);
}
}
private static void tick(final MinecraftServer server) {
if (DIGS.isEmpty()) {
return;
}
int now = server.getTickCount();
for (Iterator<Map.Entry<UUID, Dig>> i = DIGS.entrySet().iterator(); i.hasNext(); ) {
Map.Entry<UUID, Dig> e = i.next();
ServerPlayer player = server.getPlayerList().getPlayer(e.getKey());
if (player == null) {
i.remove();
} else if (now - e.getValue().lastPunchTick > FORGET_TICKS) {
i.remove();
player.serverLevel().destroyBlockProgress(cracksId(player), e.getValue().pos, -1);
}
}
}
private static int cracksId(final ServerPlayer player) {
return -1 - player.getId();
}
private static String name(final BlockState state) {
return BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString();
}
private static String name(final Item item) {
return BuiltInRegistries.ITEM.getKey(item).getPath().replace('_', ' ');
}
private static String at(final BlockPos pos) {
return pos.getX() + " " + pos.getY() + " " + pos.getZ();
}
}
