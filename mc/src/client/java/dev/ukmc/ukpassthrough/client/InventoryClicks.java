package dev.ukmc.ukpassthrough.client;

import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;

public interface InventoryClicks {
	void ukpassthrough$click(Slot slot, int button, ClickType input);

	boolean ukpassthrough$outside(double x, double y);

	void ukpassthrough$throwCarried();
}
