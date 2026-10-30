package dev.ukmc.ukpassthrough.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.blaze3d.platform.InputConstants;
import dev.ukmc.ukpassthrough.UKPassthrough;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.core.BlockPos;

/**
 * Demo 48 (round 35, the user's report: "blood stains and ultrakill enemies move a bit unsynced with minecraft when ultrakill is at a low
 * fps"): ULTRAKILL held to 30 frames a second, one of its enemies standing still 6 blocks ahead and a husk's blood on the floor, then V1
 * turns and strafes the old way (Minecraft's world drawn from ULTRAKILL's newest camera) and the new (from the camera of the picture it
 * shows over it), and once more at ULTRAKILL's own frame rate. Each part logs how far the world's camera was from the picture's
 * (FrameOverlay.takeSlip: 0 means the picture sits on the world), with F2 screenshots in the middle of the turns.
 */
final class DevSync {
	/** Mouse units a tick: about 3.5 degrees, 70 a second. */
	private static final double TURN = 30.0;

	private static BlockPos base;
	/** Demo 50: where V1 aims, or null. */
	private static net.minecraft.world.phys.Vec3 aimAt;

	private DevSync() {
	}

	/** Every tick while the demo runs; {@code at} counts ticks from its start. False once it's over. */
	static boolean run(final Minecraft minecraft, final int at) {
		IntegratedServer server = minecraft.getSingleplayerServer();
		V1State.Pose p = V1State.live();
		if (server == null || minecraft.player == null) {
			return false;
		}

		if (at == 0) {
			String me = minecraft.player.getName().getString();
			command(server, "gamemode survival " + me);
			command(server, "time set noon");
			command(server, "weather clear");
			command(server, "difficulty normal");
			command(server, "kill @e[type=!minecraft:player]");
			minecraft.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
			if (p != null) {
				base = BlockPos.containing(p.fx(), p.fy() + 0.01, p.fz());
				int x = base.getX(), y = base.getY(), z = base.getZ();
				command(server, String.format(Locale.ROOT, "fill %d %d %d %d %d %d minecraft:stone", x - 16, y - 1, z - 16, x + 16, y - 1, z + 16));
				command(server, String.format(Locale.ROOT, "fill %d %d %d %d %d %d minecraft:air", x - 16, y, z - 16, x + 16, y + 12, z + 16));
				command(server, String.format(Locale.ROOT, "tp %s %d.5 %d %d.5 -90 0", me, x, y, z));
			}

			return true;
		}

		int x = base == null ? 0 : base.getX(), y = base == null ? 0 : base.getY(), z = base == null ? 0 : base.getZ();
		switch (at) {
			case 20 -> {
				// one of ULTRAKILL's enemies standing still 6 blocks east, and a husk 4 blocks east to bleed on the floor
				spawn("Filth", x + 7.5, y, z + 2.5);
				command(server, String.format(Locale.ROOT, "summon minecraft:husk %d.5 %d %d.5 {NoAI:1b,PersistenceRequired:1b}", x + 4, y, z));
			}
			case 40 -> {
				JsonObject m = UkLink.type("debug");
				m.addProperty("what", "weapon");
				m.addProperty("slot", 1);
				m.addProperty("variation", 0);
				UkLink.get().send(m);
			}
			case 60, 64, 68, 72 -> InputForwarder.button(1, true);
			case 61, 65, 69, 73 -> InputForwarder.button(1, false);
			case 90 -> {
				debug("fps", "cap", 30);
				log("ULTRAKILL held to 30 fps");
			}
			case 120 -> start("A old way, 30 fps, turning", false);
			case 160 -> shot(minecraft, "S1 old way: turning at 30 fps");
			case 200 -> end("A old way, 30 fps, turning");
			case 220 -> start("B new way, 30 fps, turning", true);
			case 260 -> shot(minecraft, "S2 new way: turning at 30 fps");
			case 300 -> end("B new way, 30 fps, turning");
			case 320 -> {
				start("C old way, 30 fps, strafing", false);
				InputForwarder.key(InputConstants.KEY_D, true);
			}
			case 360 -> shot(minecraft, "S3 old way: strafing at 30 fps");
			case 400 -> {
				InputForwarder.key(InputConstants.KEY_D, false);
				end("C old way, 30 fps, strafing");
			}
			case 420 -> {
				start("D new way, 30 fps, strafing", true);
				InputForwarder.key(InputConstants.KEY_A, true);
			}
			case 460 -> shot(minecraft, "S4 new way: strafing at 30 fps");
			case 500 -> {
				InputForwarder.key(InputConstants.KEY_A, false);
				end("D new way, 30 fps, strafing");
			}
			case 520 -> {
				debug("fps", "cap", 0);
				log("ULTRAKILL back to its own frame rate");
			}
			case 560 -> start("E old way, own fps, turning", false);
			case 640 -> end("E old way, own fps, turning");
			case 660 -> start("F new way, own fps, turning", true);
			case 740 -> end("F new way, own fps, turning");
			case 760 -> {
				FrameOverlay.syncCamera = true;
				log(minecraft.getFps() + " fps; ULTRAKILL's picture: " + FrameOverlay.stats());
				log("over");
				return false;
			}
			default -> {
				// turning: right in A and E, left in B and F (back where it was)
				if ((at > 120 && at < 200) || (at > 560 && at < 640)) {
					InputForwarder.mouse(at % 80 < 40 ? TURN : -TURN, 0.0);
				} else if ((at > 220 && at < 300) || (at > 660 && at < 740)) {
					InputForwarder.mouse(at % 80 < 40 ? -TURN : TURN, 0.0);
				}
			}
		}

		return true;
	}

	/**
	 * Demo 49 (round 35, the user's second report: the blood still shifted with Picture Sync on, ULTRAKILL at 30 and 60 fps): how far the
	 * blood shown is off where it lies ({@link StainProbe}: each picture traced back through the camera the world was drawn from, against
	 * the blood as seen standing still), while V1 turns back and forth and strafes back and forth with the blood in view, the old way and
	 * the new, at 30 and 60 fps, and standing still again.
	 */
	static boolean run49(final Minecraft minecraft, final int at) {
		IntegratedServer server = minecraft.getSingleplayerServer();
		if (server == null || minecraft.player == null) {
			return false;
		}

		if (at == 0) {
			return run(minecraft, 0);
		}

		int x = base == null ? 0 : base.getX(), y = base == null ? 0 : base.getY(), z = base == null ? 0 : base.getZ();
		int phase = (at - 140) / 100;
		int in = (at - 140) % 100;
		String[] labels = {"R the blood as it lies, standing still", "A old way, 30 fps, turning", "B new way, 30 fps, turning", "C new way, 30 fps, strafing",
			"D old way, 30 fps, strafing", "E new way, 60 fps, turning", "F old way, 60 fps, turning", "G new way, 30 fps, standing still",
			"H a grey square on the floor in ULTRAKILL's picture, standing still", "I the grey square, new way, 30 fps, turning",
			"J the grey square, new way, 30 fps, strafing",
			"K the grey square, new way, 30 fps, strafing, ULTRAKILL's overlay camera drawn by Unity with the others (before round 35's second fix)"};
		boolean[] sync = {true, false, true, true, false, true, false, true, true, true, true, true};
		switch (at) {
			case 20 -> {
				command(server, String.format(Locale.ROOT, "summon minecraft:husk %d.5 %d %d.5 {NoAI:1b,PersistenceRequired:1b}", x + 5, y, z));
				// a few plants beside the blood, for the screenshots (the stain mask on grass)
				command(server, String.format(Locale.ROOT, "fill %d %d %d %d %d %d minecraft:short_grass", x + 3, y, z - 3, x + 7, y, z - 2));
			}
			case 40 -> {
				JsonObject m = UkLink.type("debug");
				m.addProperty("what", "weapon");
				m.addProperty("slot", 1);
				m.addProperty("variation", 0);
				UkLink.get().send(m);
			}
			case 60, 64, 68, 72, 76 -> InputForwarder.button(1, true);
			case 61, 65, 69, 73, 77 -> InputForwarder.button(1, false);
			case 110 -> {
				debug("fps", "cap", 30);
				debug("probecamera", "on", 1);
				log("ULTRAKILL held to 30 fps");
			}
			// the floor's top, and the blood's area ahead (7 blocks deep, 6.5 across, well inside the view while V1 turns and strafes)
			case 140 -> StainProbe.record(new double[] {y, x + 1.0, z - 3.0, x + 8.0, z + 3.5}, false);
			case 140 + 99 -> StainProbe.compare();
			case 140 + 500 -> {
				debug("fps", "cap", 60);
				log("ULTRAKILL held to 60 fps");
			}
			case 140 + 700 -> {
				debug("fps", "cap", 30);
				log("ULTRAKILL held to 30 fps");
			}
			// the rest is about ULTRAKILL's picture itself: a flat grey square on the floor, 2 blocks across, ahead and to the left
			case 140 + 790 -> {
				JsonObject m = UkLink.type("debug");
				m.addProperty("what", "marker");
				JsonArray p3 = new JsonArray();
				p3.add(x + 6.5);
				p3.add(y + 0.03);
				p3.add(z - 1.5);
				m.add("p", p3);
				m.addProperty("size", 2.0);
				m.addProperty("flat", true);
				UkLink.get().send(m);
			}
			case 140 + 800 -> StainProbe.record(new double[] {y + 0.04, x + 4.5, z - 3.5, x + 8.5, z + 0.5}, true);
			case 140 + 899 -> StainProbe.compare();
			case 140 + 1100 -> overlayAtEnd(false);
			case 140 + 1200 -> {
				overlayAtEnd(true);
				JsonObject m = UkLink.type("debug");
				m.addProperty("what", "marker");
				UkLink.get().send(m);
				StainProbe.stop();
				FrameOverlay.syncCamera = true;
				debug("fps", "cap", 0);
				// round 35's drowning report: V1 in a pool 5 deep for 30 s (Steve's air runs out after 15)
				String me = minecraft.player.getName().getString();
				command(server, String.format(Locale.ROOT, "tp %s %d.5 %d %d.5 -90 0", me, x, y, z));
				command(server, String.format(Locale.ROOT, "fill %d %d %d %d %d %d minecraft:glass hollow", x - 3, y - 1, z - 3, x + 3, y + 5, z + 3));
				command(server, String.format(Locale.ROOT, "fill %d %d %d %d %d %d minecraft:water", x - 2, y, z - 2, x + 2, y + 4, z + 2));
				log("V1 in a pool of water 5 deep");
			}
			case 140 + 1300, 140 + 1400, 140 + 1500, 140 + 1600, 140 + 1700, 140 + 1800 -> {
				net.minecraft.server.level.ServerPlayer sp = server.getPlayerList().getPlayers().getFirst();
				log(String.format(Locale.ROOT, "under water %d s: the player's eyes in water %b, air %d of %d (the server's %d), health %.1f", (at - 1340) / 20,
					minecraft.player.isEyeInFluid(net.minecraft.tags.FluidTags.WATER), minecraft.player.getAirSupply(), minecraft.player.getMaxAirSupply(), sp.getAirSupply(),
					sp.getHealth()));
			}
			case 140 + 1820 -> {
				log("over");
				return false;
			}
			default -> {
			}
		}

		if (at < 140 || phase >= labels.length) {
			return true;
		}

		if (in == 0) {
			FrameOverlay.syncCamera = sync[phase];
			FrameOverlay.takeSlip();
			if (phase > 0 && phase != 8) {
				StainProbe.take();
			}
		} else if (in == 98) {
			log(labels[phase] + ": " + (phase > 0 && phase != 8 ? StainProbe.take() + "; " : "") + FrameOverlay.takeSlip());
		} else if (in == 50) {
			shot(minecraft, "S" + phase + " " + labels[phase]);
		}

		boolean strafing = phase == 3 || phase == 4 || phase == 10 || phase == 11;
		if (phase == 0 || phase == 7 || phase == 8 || in < 10 || in > 90) {
			// still (and the first and last half second of each part, to settle)
			InputForwarder.key(InputConstants.KEY_A, false);
			InputForwarder.key(InputConstants.KEY_D, false);
		} else if (strafing) {
			boolean right = (in - 10) % 8 < 4;
			InputForwarder.key(InputConstants.KEY_D, right);
			InputForwarder.key(InputConstants.KEY_A, !right);
		} else {
			// about 12 degrees each way
			InputForwarder.mouse((in - 10) % 20 < 10 ? 12.0 : -12.0, 0.0);
		}

		return true;
	}

	/** Demo 49: ULTRAKILL's overlay camera drawn at the end of the frame (round 35), or by Unity with the others (the old way). */
	private static void overlayAtEnd(final boolean on) {
		JsonObject m = UkLink.type("debug");
		m.addProperty("what", "overlayatend");
		m.addProperty("on", on ? 1 : 0);
		UkLink.get().send(m);
	}

	/**
	 * Demo 50 (round 35c, the user's report: "sometimes when the player shoots a nailgun magnet it would teleport to them"): the Attractor
	 * nailgun's magnets into a stone wall before any mob has bled (so the Sandbox checkpoint's room is the only gore zone a magnet can hang
	 * from), one with the checkpoint's rooms moved along with it as before ({"t":"debug","what":"checkpointrooms","on":0}) while V1 strafes
	 * one way, one with them kept in place while V1 strafes back, with where each magnet is and what holds it ({"t":"debug","what":"magnets"}
	 * in ULTRAKILL's log) every second.
	 */
	static boolean run50(final Minecraft minecraft, final int at) {
		IntegratedServer server = minecraft.getSingleplayerServer();
		if (server == null || minecraft.player == null) {
			return false;
		}

		if (at == 0) {
			return run(minecraft, 0);
		}

		int x = base == null ? 0 : base.getX(), y = base == null ? 0 : base.getY(), z = base == null ? 0 : base.getZ();
		aimTick();
		if (at >= 140 && at <= 440 && at % 20 == 0) {
			magnets(at);
		}

		switch (at) {
			case 20 -> {
				command(server, String.format(Locale.ROOT, "fill %d %d %d %d %d %d minecraft:stone", x + 12, y, z - 40, x + 12, y + 6, z + 40));
				JsonObject m = UkLink.type("debug");
				m.addProperty("what", "weapon");
				m.addProperty("slot", 3);
				// the blue (Attractor) one, nailgun or sawblade launcher: both throw the magnets
				m.addProperty("variation", 0);
				UkLink.get().send(m);
				checkpointRooms(false);
				log("a stone wall 12 ahead; the Attractor nailgun out; the checkpoint's rooms move with it (the old way)");
			}
			// first along the wall, where the checkpoint's room is the nearest gore zone
			case 40 -> InputForwarder.key(InputConstants.KEY_D, true);
			case 100 -> InputForwarder.key(InputConstants.KEY_D, false);
			case 110, 260 -> aimAt = new net.minecraft.world.phys.Vec3(x + 12.0, y + 2.5, minecraft.player.getZ());
			case 160, 300 -> InputForwarder.button(3, true);
			case 164, 304 -> InputForwarder.button(3, false);
			case 161 -> log("a magnet at the wall (the old way)");
			case 180, 320 -> {
				aimAt = null;
				InputForwarder.key(at == 180 ? InputConstants.KEY_A : InputConstants.KEY_D, true);
			}
			case 240, 380 -> InputForwarder.key(at == 240 ? InputConstants.KEY_A : InputConstants.KEY_D, false);
			case 250 -> {
				checkpointRooms(true);
				log("the checkpoint's rooms kept in place (the new way)");
			}
			case 301 -> log("a magnet at the wall (the new way)");
			case 460 -> {
				log("over");
				return false;
			}
			default -> {
			}
		}

		return true;
	}

	private static void checkpointRooms(final boolean kept) {
		JsonObject m = UkLink.type("debug");
		m.addProperty("what", "checkpointrooms");
		m.addProperty("on", kept ? 1 : 0);
		UkLink.get().send(m);
	}

	/** Demo 50: V1's look turned towards {@link #aimAt}, a little each tick. */
	private static void aimTick() {
		V1State.Pose p = V1State.live();
		if (aimAt == null || p == null) {
			return;
		}

		double dx = aimAt.x - p.x(), dy = aimAt.y - p.y(), dz = aimAt.z - p.z();
		double yaw = Math.toDegrees(Math.atan2(-dx, dz));
		double pitch = -Math.toDegrees(Math.atan2(dy, Math.hypot(dx, dz)));
		double perDegree = 300.0 / 34.5;
		InputForwarder.mouse(net.minecraft.util.Mth.wrapDegrees(yaw - p.yaw()) * perDegree * 0.6, (pitch - p.pitch()) * perDegree * 0.6);
	}

	private static void magnets(final int at) {
		JsonObject m = UkLink.type("debug");
		m.addProperty("what", "magnets");
		UkLink.get().send(m);
		log("magnets probe asked (" + at + ")");
	}

	private static void start(final String label, final boolean sync) {
		FrameOverlay.syncCamera = sync;
		FrameOverlay.takeSlip();
		log(label + ": starts (" + (sync ? "the world drawn from the picture's camera" : "the world drawn from ULTRAKILL's newest camera") + ")");
	}

	private static void end(final String label) {
		log(label + ": " + FrameOverlay.takeSlip());
	}

	private static void spawn(final String name, final double x, final double y, final double z) {
		JsonObject m = UkLink.type("debug");
		m.addProperty("what", "spawn");
		m.addProperty("name", name);
		JsonArray at = new JsonArray();
		at.add(x);
		at.add(y);
		at.add(z);
		m.add("p", at);
		m.addProperty("yaw", 270.0F);
		m.addProperty("still", true);
		UkLink.get().send(m);
	}

	private static void debug(final String what, final String key, final int value) {
		JsonObject m = UkLink.type("debug");
		m.addProperty("what", what);
		m.addProperty(key, value);
		UkLink.get().send(m);
	}

	private static void shot(final Minecraft minecraft, final String label) {
		log("shot " + label);
		minecraft.keyboardHandler.keyPress(minecraft.getWindow().handle(), InputConstants.PRESS, new net.minecraft.client.input.KeyEvent(InputConstants.KEY_F2, 0, 0));
		minecraft.keyboardHandler.keyPress(minecraft.getWindow().handle(), InputConstants.RELEASE, new net.minecraft.client.input.KeyEvent(InputConstants.KEY_F2, 0, 0));
	}

	private static void command(final IntegratedServer server, final String command) {
		server.execute(() -> server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), command));
	}

	private static void log(final String what) {
		V1State.Pose p = V1State.live();
		UKPassthrough.LOG.info("demo 48+ {}: V1 {}", what, p == null ? "-" : String.format(Locale.ROOT, "feet %.2f %.2f %.2f yaw %.1f", p.fx(), p.fy(), p.fz(), p.yaw()));
	}
}
