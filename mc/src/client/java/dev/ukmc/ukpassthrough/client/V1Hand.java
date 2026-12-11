package dev.ukmc.ukpassthrough.client;

import com.google.gson.JsonObject;
import com.mojang.blaze3d.platform.InputConstants;
import dev.ukmc.ukpassthrough.UKPassthrough;
import dev.ukmc.ukpassthrough.client.mixin.KeyMappingAccessor;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

public final class V1Hand {
	private static boolean held;
	private static int slot;
	private static int holdId;
	private static ItemStack shown = ItemStack.EMPTY;
	private static boolean block;
	private static boolean hits;
	private static KeyMapping down;
	private static int announcedGeneration = -1;
	private static boolean wasSwinging;

	private V1Hand() {
	}

	private static volatile long armOutUntil;

	public static boolean drawsItem() {
		return held && !block && !shown.isEmpty() && Control.driving() && System.nanoTime() >= armOutUntil;
	}

	static void onArmOut(final JsonObject m) {
		armOutUntil = System.nanoTime() + (m.has("ms") ? m.get("ms").getAsLong() : 350L) * 1_000_000L;
	}

	static void take(final Minecraft minecraft, final int index) {
		LocalPlayer player = minecraft.player;
		Inventory inventory = player.getInventory();
		int hotbar = index;
		if (!Inventory.isHotbarSlot(index)) {
			hotbar = inventory.getSuitableHotbarSlot();
			Slot from = menuSlot(player.inventoryMenu, inventory, index);
			if (from == null) {
				return;
			}

			minecraft.gameMode.handleInventoryMouseClick(player.inventoryMenu.containerId, from.index, hotbar, ClickType.SWAP, player);
		}

		hold(minecraft, hotbar);
	}

	static void takeNew(final Minecraft minecraft, final ItemStack stack) {
		Inventory inventory = minecraft.player.getInventory();
		int hotbar = inventory.getSuitableHotbarSlot();
		inventory.setItem(hotbar, stack);
		minecraft.gameMode.handleCreativeModeItemAdd(stack, InventoryMenu.USE_ROW_SLOT_START + hotbar);
		hold(minecraft, hotbar);
	}

	private static Slot menuSlot(final InventoryMenu menu, final Inventory inventory, final int index) {
		for (Slot s : menu.slots) {
			if (s.container == inventory && s.getContainerSlot() == index) {
				return s;
			}
		}

		return null;
	}

	private static void hold(final Minecraft minecraft, final int hotbar) {
		release();
		minecraft.player.getInventory().selected = hotbar;
		held = true;
		slot = hotbar;
		holdId++;
		shown = ItemStack.EMPTY;
	}

	static void tick(final Minecraft minecraft) {
		LocalPlayer player = minecraft.player;
		UkLink link = UkLink.get();
		if (!held) {
			return;
		}

		if (player == null || !link.connected()) {
			letGo("the link or the world is gone", false);
			return;
		}

		if (!Control.v1Mode()) {
			letGo("Steve has the controls", true);
			return;
		}

		Inventory inventory = player.getInventory();
		ItemStack now = inventory.getItem(slot);
		if (inventory.selected != slot) {
			letGo("another hotbar slot was selected", true);
			return;
		}

		if (!shown.isEmpty() && (now.isEmpty() || !ItemStack.isSameItem(now, shown)) && minecraft.screen != null) {
			letGo("it was moved in the inventory", true);
			return;
		}

		if (now.isEmpty()) {
			letGo("the stack is used up", true);
			return;
		}

		if (link.generation() != announcedGeneration || !ItemStack.isSameItem(now, shown)) {
			announce(minecraft, now);
		}

		boolean swinging = player.swinging;
		if (block && swinging && !wasSwinging) {
			link.send(UkLink.type("swing"));
		}

		wasSwinging = swinging;
	}

	private static void announce(final Minecraft minecraft, final ItemStack stack) {
		UkLink link = UkLink.get();
		announcedGeneration = link.generation();
		BakedModel look = HeldModel.resolve(minecraft, stack);
		block = HeldModel.isBlock(look);
		hits = stack.is(ItemTags.SWORDS) || stack.is(ItemTags.AXES) || stack.is(ItemTags.PICKAXES) || stack.is(ItemTags.SHOVELS);
		JsonObject m = UkLink.type("held");
		m.addProperty("k", block ? "block" : "item");
		m.addProperty("id", holdId);
		m.addProperty("name", BuiltInRegistries.ITEM.getKey(stack.getItem()).toString());
		m.addProperty("hits", hits);
		if (block) {
			m.add("m", HeldModel.write(look, stack));
		}

		link.send(m);
		shown = stack.copy();
		wasSwinging = false;
		UKPassthrough.LOG.info("V1 holds {} in its blue hand ({}; its punch key {})", V1Inventory.describe(stack), block ? "a block, drawn by ULTRAKILL" : "drawn by Minecraft",
			hits ? "hits and mines" : "uses it");
	}

	private static void letGo(final String why, final boolean tell) {
		release();
		held = false;
		if (tell && !shown.isEmpty()) {
			JsonObject m = UkLink.type("held");
			m.addProperty("k", "none");
			m.addProperty("id", holdId);
			UkLink.get().send(m);
		}

		UKPassthrough.LOG.info("V1's blue hand is empty again: {}", why);
		shown = ItemStack.EMPTY;
	}

	private static void release() {
		if (down != null) {
			down.setDown(false);
			down = null;
		}
	}

	static void onHand(final JsonObject m) {
		boolean d = m.get("d").getAsBoolean();
		Minecraft minecraft = Minecraft.getInstance();
		minecraft.execute(() -> press(minecraft, d));
	}

	private static void press(final Minecraft minecraft, final boolean d) {
		if (!d || !held || !Control.driving() || minecraft.screen != null) {
			release();
			return;
		}

		KeyMapping key = hits ? minecraft.options.keyAttack : minecraft.options.keyUse;
		InputConstants.Key bound = ((KeyMappingAccessor) key).ukpassthrough$key();
		release();
		KeyMapping.set(bound, true);
		KeyMapping.click(bound);
		down = key;
	}

	static void onLetGo(final JsonObject m) {
		int id = m.has("id") ? m.get("id").getAsInt() : -1;
		Minecraft.getInstance().execute(() -> {
			if (held && id == holdId) {
				letGo("ULTRAKILL let go (a Knuckleblaster punch or an arm change)", false);
			}
		});
	}
}
