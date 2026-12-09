package dev.ukmc.ukpassthrough.client;

import net.minecraft.client.Minecraft;

final class DevMultiplayer {
	static final int LAN_PORT = 25570;
	static boolean shotsOnly;
	static boolean round36;
	static boolean round37;
	static boolean round38;

	private DevMultiplayer() {
	}

	static boolean host(final Minecraft minecraft, final int at) {
		return false;
	}

	static boolean guest(final Minecraft minecraft, final int at) {
		return false;
	}
}
