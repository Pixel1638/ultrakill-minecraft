package dev.ukmc.ukpassthrough.client;

import com.mojang.blaze3d.platform.InputConstants;
import dev.ukmc.ukpassthrough.UKPassthrough;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

public final class V1Inventory {
	private static Slot pressed;

	private V1Inventory() {
	}

	static boolean onTab(final Minecraft minecraft, final int action) {
		if (!Control.driving()) {
			return false;
		}

		Screen screen = minecraft.gui.screen();
		if (screen == null) {
			if (action == InputConstants.PRESS) {
				if (minecraft.gameMode.isServerControlledInventory()) {
					minecraft.player.sendOpenInventory();
				} else {
					minecraft.gui.setScreen(new InventoryScreen(minecraft.player));
				}
			}

			return true;
		}

		if (isInventory(screen)) {
			if (action == InputConstants.PRESS) {
				screen.onClose();
			}

			return true;
		}

		return false;
	}

	private static boolean isInventory(final Screen screen) {
		return screen instanceof InventoryScreen || screen instanceof CreativeModeInventoryScreen;
	}

	public static void onPress(final AbstractContainerScreen<?> screen, final int button, final Slot slot) {
		pressed = null;
		if (Control.driving() && isInventory(screen) && button == InputConstants.MOUSE_BUTTON_LEFT && !Screen.hasShiftDown() && slot != null
			&& slot.hasItem() && screen.getMenu().getCarried().isEmpty()) {
			pressed = slot;
		}
	}

	public static boolean dragging() {
		return pressed != null;
	}

	public static boolean onRelease(final AbstractContainerScreen<?> screen, final InventoryClicks clicks, final double mouseX, final double mouseY, final int button, final Slot target) {
		Slot from = pressed;
		if (from == null || button != InputConstants.MOUSE_BUTTON_LEFT) {
			return false;
		}

		pressed = null;
		if (!Control.driving() || !isInventory(screen)) {
			return false;
		}

		AbstractContainerMenu menu = screen.getMenu();
		Minecraft minecraft = Minecraft.getInstance();
		if (target == from) {
			ItemStack picked = menu.getCarried().copy();
			putBack(screen, clicks, from);
			select(minecraft, screen, from, picked);
			return true;
		}

		if (target != null) {
			String what = describe(menu.getCarried());
			clicks.ukpassthrough$click(target, 0, ClickType.PICKUP);
			putBack(screen, clicks, from);
			UKPassthrough.LOG.info("V1's inventory: {} dragged from slot {} to slot {}{}", what, from.index, target.index,
				menu.getCarried().isEmpty() ? "" : ", something is left on the cursor");
			return true;
		}

		if (clicks.ukpassthrough$outside(mouseX, mouseY) && minecraft.player.canDropItems()) {
			String what = describe(menu.getCarried());
			clicks.ukpassthrough$throwCarried();
			UKPassthrough.LOG.info("V1's inventory: {} dragged from slot {} out of the window: thrown{}", what, from.index,
				menu.getCarried().isEmpty() ? "" : ", something is left on the cursor");
			putBack(screen, clicks, from);
			return true;
		}

		putBack(screen, clicks, from);
		return true;
	}

	private static void putBack(final AbstractContainerScreen<?> screen, final InventoryClicks clicks, final Slot from) {
		AbstractContainerMenu menu = screen.getMenu();
		if (menu.getCarried().isEmpty()) {
			return;
		}

		if (creativeTab(screen, from)) {
			menu.setCarried(ItemStack.EMPTY);
			return;
		}

		clicks.ukpassthrough$click(from, 0, ClickType.PICKUP);
	}

	private static void select(final Minecraft minecraft, final AbstractContainerScreen<?> screen, final Slot slot, final ItemStack picked) {
		Inventory inventory = minecraft.player.getInventory();
		int index = indexOf(inventory, slot.getItem());
		if (index >= 0 && (index < Inventory.INVENTORY_SIZE || index == Inventory.SLOT_OFFHAND)) {
			UKPassthrough.LOG.info("V1's inventory: {} clicked (inventory slot {}): into V1's hand", describe(slot.getItem()), index);
			screen.onClose();
			V1Hand.take(minecraft, index);
		} else if (creativeTab(screen, slot) && !picked.isEmpty()) {
			UKPassthrough.LOG.info("V1's inventory: {} clicked in a creative tab: a stack into V1's hand", describe(picked));
			screen.onClose();
			V1Hand.takeNew(minecraft, picked);
		} else {
			UKPassthrough.LOG.info("V1's inventory: {} clicked (not an inventory slot): nothing for V1's hand", describe(slot.getItem()));
		}
	}

	private static int indexOf(final Inventory inventory, final ItemStack stack) {
		if (stack.isEmpty()) {
			return -1;
		}

		for (int i = 0; i < inventory.getContainerSize(); i++) {
			if (inventory.getItem(i) == stack) {
				return i;
			}
		}

		return -1;
	}

	private static boolean creativeTab(final AbstractContainerScreen<?> screen, final Slot slot) {
		return screen instanceof CreativeModeInventoryScreen && !(slot.container instanceof Inventory);
	}

	static String describe(final ItemStack stack) {
		return stack.isEmpty() ? "nothing" : stack.getCount() + " " + BuiltInRegistries.ITEM.getKey(stack.getItem());
	}
}
