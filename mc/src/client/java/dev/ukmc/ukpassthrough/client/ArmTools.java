package dev.ukmc.ukpassthrough.client;

import com.google.gson.JsonObject;

/**
 * ULTRAKILL's Sandbox arm (key 6) on Minecraft's blocks and mobs (round 17; uk/src/SandboxTools.cs on the other side): Destroy
 * ({"t":"erase","p":[x,y,z]} or {"t":"erase","id":mob}) and Move ({"t":"carry","id":mob,"to":[feet]}, "drop" and "v" to throw it) go to
 * the server as they are, which breaks the block, removes the mob, or carries and throws it (server.ServerArmTools, round 34).
 */
final class ArmTools {
	private ArmTools() {
	}

	/** From the link thread. */
	static void onErase(final JsonObject m) {
		ServerLink.send(m);
	}

	/** From the link thread. */
	static void onCarry(final JsonObject m) {
		ServerLink.send(m);
	}
}
