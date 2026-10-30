package dev.ukmc.ukpassthrough.client;

import com.mojang.blaze3d.platform.InputConstants;
import dev.ukmc.ukpassthrough.UKPassthrough;
import dev.ukmc.ukpassthrough.server.V1Players;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.zombie.Husk;
import net.minecraft.world.phys.Vec3;

/**
 * Demo 46 (round 34, online multiplayer), the host's side: this dev client's world is opened to others as Open to LAN does it (which
 * is what Essential and e4mc build on), on port {@link #LAN_PORT}, and waits for a second Minecraft to join it (tools\fake_guest.py
 * plays its ULTRAKILL). Then the guest is put 5 blocks east of V1, facing it; screenshots of the guest's V1 as ULTRAKILL draws it,
 * first person and third; V1's revolver at the guest (players may hurt each other here); a husk beside the guest (its hits go to the
 * guest's V1, the guest's shots kill it); what the server has of each player's V1 along the way. The guest's side of the test is in
 * fake_guest.py's own log; Minecraft's log here has the server's ("demo 46" lines and everything the server says of the guest).
 * <p>
 * Demo 51 (round 35c) sets the world up the same way, then only shoots ({@link #shots}): fake_guest.py --shots sends back what it got of
 * this ULTRAKILL's shots 3 blocks further south, as the guest's own, which this ULTRAKILL then draws beside its own.
 */
final class DevMultiplayer {
	/** The LAN port the demo opens the world on (a fixed one, so the guest knows where to go). */
	static final int LAN_PORT = 25570;
	/** How long the demo waits for the guest to join (ticks). */
	private static final int WAIT_TICKS = 20 * 240;

	private static int joinedAt = -1;
	private static int waited;
	private static String guest;
	private static BlockPos base;
	private static Vec3 aimAt;
	/** Demo 51: the shots only ({@link #shots}). */
	static boolean shotsOnly;
	/** Demo 52 and 53 (round 36): PvP, coins, Steve's view and enemies handed over ({@link #round36}); the guest has PvP on. */
	static boolean round36;
	/** Demo 54 and 55 (round 37): Steve fights ULTRAKILL's enemies ({@link #round37}). */
	static boolean round37;
	/** Demo 56 (round 38, alone): Steve's hits leaving enemies in the air, his kills' bodies, his punch on the floor ({@link #round38}). */
	static boolean round38;

	private DevMultiplayer() {
	}

	/** Every tick while the demo runs; {@code at} counts ticks from its start. False once it's over. */
	static boolean host(final Minecraft minecraft, final int at) {
		IntegratedServer server = minecraft.getSingleplayerServer();
		V1State.Pose p = V1State.live();
		if (server == null || minecraft.player == null) {
			return false;
		}

		aimTick();
		if (at == 0) {
			String me = minecraft.player.getName().getString();
			command(server, "gamemode survival " + me);
			command(server, "time set noon");
			command(server, "weather clear");
			command(server, "difficulty normal");
			command(server, "gamerule pvp true");
			command(server, "kill @e[type=!minecraft:player]");
			minecraft.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
			if (p != null) {
				base = BlockPos.containing(p.fx(), p.fy() + 0.01, p.fz());
				int x = base.getX(), y = base.getY(), z = base.getZ();
				command(server, String.format(Locale.ROOT, "fill %d %d %d %d %d %d minecraft:stone", x - 20, y - 1, z - 20, x + 20, y - 1, z + 20));
				command(server, String.format(Locale.ROOT, "fill %d %d %d %d %d %d minecraft:air", x - 20, y, z - 20, x + 20, y + 15, z + 20));
			}

			ModSettings.Values s = ModSettings.get();
			s.allWeapons = true;
			s.removeWeapons = false;
			s.progression = false;
			ModSettings.changed();
			server.execute(() -> {
				// the guest is an offline test player (no Microsoft account): this world doesn't ask Mojang about it. Essential's and e4mc's
				// players sign in as themselves, so the host's world keeps asking there.
				server.setUsesAuthentication(false);
				boolean opened = server.publishServer(net.minecraft.server.MinecraftServer.MultiplayerScope.LAN, true, LAN_PORT);
				log("the world opened to LAN on port " + LAN_PORT + ": " + (opened ? "yes" : "NO") + "; waiting for the guest (tools\\fake_guest.py and a second Minecraft)");
			});
			return true;
		}

		if (joinedAt < 0 && round37 && (round38 || System.getenv("UKPASSTHROUGH_SOLO") != null)) {
			// demo 54 alone (UKPASSTHROUGH_SOLO=1): the Steve parts without a guest
			joinedAt = at;
			guest = "nobody";
			log("round 37 alone: no guest");
		}

		if (joinedAt < 0) {
			List<ServerPlayer> players = server.getPlayerList().getPlayers();
			if (players.size() >= 2) {
				joinedAt = at;
				guest = players.stream().filter(sp -> !sp.getUUID().equals(minecraft.player.getUUID())).findFirst().map(ServerPlayer::getPlainTextName).orElse("?");
				log("the guest joined: " + guest);
			} else if (++waited > WAIT_TICKS) {
				log("no guest joined in " + WAIT_TICKS / 20 + " s: over");
				return false;
			}

			if (at % 200 == 0) {
				log("still waiting for the guest (" + players.size() + " players on)");
			}

			return true;
		}

		int t = at - joinedAt;
		int x = base == null ? 0 : base.getX(), y = base == null ? 0 : base.getY(), z = base == null ? 0 : base.getZ();
		if (shotsOnly) {
			return shots(minecraft, server, t, x, y, z);
		}

		if (round36) {
			return round36(minecraft, server, t, x, y, z);
		}

		if (round38) {
			return round38(minecraft, server, t, x, y, z);
		}

		if (round37) {
			return round37(minecraft, server, t, x, y, z);
		}

		switch (t) {
			case 20 -> {
				String me = minecraft.player.getName().getString();
				command(server, String.format(Locale.ROOT, "tp %s %d.5 %d %d.5 -90 0", me, x, y, z));
				command(server, String.format(Locale.ROOT, "tp %s %d.5 %d %d.5 90 0", guest, x + 5, y, z));
				log("V1 at the middle facing east, the guest 5 blocks east facing west");
			}
			case 60 -> aimAt = new Vec3(x + 5.5, y + 1.2, z + 0.5);
			case 100 -> {
				state(minecraft, "M0 both on");
				shot(minecraft, "M1 first person: the guest's V1 as ULTRAKILL draws it, 5 blocks east");
			}
			case 110 -> minecraft.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK);
			case 140 -> shot(minecraft, "M2 third person behind: this V1 and the guest's");
			case 145 -> minecraft.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
			// V1's revolver at the guest: three shots
			case 160 -> debug("weapon", "slot", 1, "variation", 0);
			case 200, 220, 240 -> InputForwarder.button(1, true);
			case 202, 222, 242 -> InputForwarder.button(1, false);
			case 260 -> state(minecraft, "M3 after three revolver shots at the guest, and the guest's at V1");
			// the hits knocked both about: back where they were
			case 270 -> {
				String me = minecraft.player.getName().getString();
				command(server, String.format(Locale.ROOT, "tp %s %d.5 %d %d.5 -90 0", me, x, y, z));
				command(server, String.format(Locale.ROOT, "tp %s %d.5 %d %d.5 90 0", guest, x + 4, y, z));
			}
			case 320 -> shot(minecraft, "M3b first person: the guest's V1 4 blocks east after the fight");
			// a husk beside the guest: its hits go to the guest's V1; the guest's ULTRAKILL shoots it (fake_guest.py)
			case 340 -> {
				command(server, String.format(Locale.ROOT, "summon minecraft:husk %d.5 %d %d.5 {PersistenceRequired:1b}", x + 6, y, z + 2));
				log("a husk 2 blocks from the guest");
			}
			case 380 -> shot(minecraft, "M4 the husk going for the guest");
			case 340 + 20 * 20 -> state(minecraft, "M5 20 s after the husk");
			case 760 -> {
				state(minecraft, "M6 round 34's part is over");
				aimAt = null;
			}
			// round 35: ULTRAKILL's enemies shared. Players can't hurt each other now: the guest is still listed for this ULTRAKILL's enemies
			case 800 -> {
				command(server, "gamerule pvp false");
				String me = minecraft.player.getName().getString();
				command(server, String.format(Locale.ROOT, "tp %s %d.5 %d %d.5 -90 0", me, x, y, z));
				command(server, String.format(Locale.ROOT, "tp %s %d.5 %d %d.5 90 0", guest, x + 8, y, z));
				log("round 35: pvp off, V1 at the middle facing east, the guest 8 blocks east facing west");
			}
			// a Filth 2 blocks from this V1 and 6 from the guest's: it goes for this V1 (the nearest player) until the guest shoots it
			case 840 -> {
				com.google.gson.JsonObject m = UkLink.type("debug");
				m.addProperty("what", "spawn");
				m.addProperty("name", "Filth");
				com.google.gson.JsonArray p3 = new com.google.gson.JsonArray();
				p3.add(x + 2.5);
				p3.add((double) y);
				p3.add(z + 0.5);
				m.add("p", p3);
				m.addProperty("yaw", 0.0F);
				m.addProperty("still", false);
				UkLink.get().send(m);
				log("a Filth 2 blocks east of V1, 6 from the guest");
			}
			case 900 -> shot(minecraft, "M7 this ULTRAKILL's Filth and the guest's V1");
			// the guest's own enemy (fake_guest.py makes one like this one's, 3 blocks south of the guest): aim at it, then the revolver
			case 1200 -> {
				Entity ghost = ghost(minecraft);
				log("the guest's ULTRAKILL enemy here: " + (ghost == null ? "none" : String.format(Locale.ROOT, "entity %d at %.1f %.1f %.1f", ghost.getId(), ghost.getX(), ghost.getY(), ghost.getZ())));
				if (ghost != null) {
					aimAt = ghost.getBoundingBox().getCenter();
				}
			}
			case 1260 -> shot(minecraft, "M8 the guest's enemy as this ULTRAKILL draws it");
			case 1280, 1300, 1320, 1340, 1360 -> InputForwarder.button(1, true);
			case 1282, 1302, 1322, 1342, 1362 -> InputForwarder.button(1, false);
			case 1400 -> {
				shot(minecraft, "M9 after the revolver at the guest's enemy");
				aimAt = null;
			}
			case 1600 -> state(minecraft, "M10 the end");
			case 1640 -> {
				log("over");
				return false;
			}
			default -> {
				if (t > 340 && t < 760 && t % 40 == 0) {
					logHusk(minecraft);
				}

				if (t > 840 && t < 1600 && t % 40 == 0) {
					// whom this ULTRAKILL's enemies go for (its log), and the guest as Minecraft draws it here
					debug("targets", "", 0, "", 0);
					state(minecraft, "M7+ " + t);
				}
			}
		}

		return true;
	}

	/**
	 * Demo 51 (round 35c, the user's request: "make it so the other players gun shots and explosions are visible to both players"): this
	 * V1 faces a stone wall 12 blocks east with the guest 6 blocks south, out of the way, and fires the revolver, the Attractor nailgun
	 * (and a magnet), a rocket into the floor, the shotgun and the railcannon. fake_guest.py --shots counts what reaches the guest and
	 * sends it back 1.5 s later, 3 blocks south, as the guest's own: this ULTRAKILL draws those copies (its log: "shared shots: Guest's ...
	 * is drawn here", and the counts at the end), and a screenshot catches each one alone.
	 */
	private static boolean shots(final Minecraft minecraft, final IntegratedServer server, final int t, final int x, final int y, final int z) {
		switch (t) {
			case 20 -> {
				command(server, "gamerule pvp false");
				String me = minecraft.player.getName().getString();
				command(server, String.format(Locale.ROOT, "tp %s %d.5 %d %d.5 -90 0", me, x, y, z));
				command(server, String.format(Locale.ROOT, "tp %s %d.5 %d %d.5 180 0", guest, x, y, z + 6));
				command(server, String.format(Locale.ROOT, "fill %d %d %d %d %d %d minecraft:stone", x + 12, y, z - 8, x + 12, y + 6, z + 10));
				log("V1 at the middle facing east, a stone wall 12 east, the guest 6 blocks south facing north");
			}
			case 40 -> aimAt = new Vec3(x + 12.0, y + 1.5, z + 0.5);
			case 60 -> debug("weapon", "slot", 1, "variation", 0);
			// each shot, then the guest's copy of it alone 1.5 s later (fake_guest.py waits that long)
			case 80 -> InputForwarder.button(1, true);
			case 82 -> InputForwarder.button(1, false);
			case 112 -> shot(minecraft, "S1 the guest's copy of the revolver's beam, 3 blocks south");
			case 140 -> {
				debug("weapon", "slot", 3, "variation", 0);
				debug("sharedshots", "trace", 1, "", 0);
			}
			case 160 -> InputForwarder.button(1, true);
			case 180 -> InputForwarder.button(1, false);
			case 200 -> shot(minecraft, "S2 the guest's copies of the nailgun's shots");
			case 230 -> InputForwarder.button(3, true);
			case 234 -> InputForwarder.button(3, false);
			case 270 -> shot(minecraft, "S2b the guest's copy of the magnet");
			case 280 -> {
				debug("weapon", "slot", 5, "variation", 0);
				aimAt = new Vec3(x + 6.0, y, z + 0.5);
			}
			case 300 -> InputForwarder.button(1, true);
			case 302 -> InputForwarder.button(1, false);
			case 333 -> shot(minecraft, "S3 the guest's copy of the rocket's explosion");
			case 340 -> {
				// the pump shotgun (its first, here, is the Jackhammer)
				debug("weapon", "slot", 2, "variation", 1);
				aimAt = new Vec3(x + 12.0, y + 1.5, z + 0.5);
			}
			case 360 -> InputForwarder.button(1, true);
			case 362 -> InputForwarder.button(1, false);
			case 391 -> shot(minecraft, "S4 the guest's copies of the shotgun's pellets");
			case 400 -> debug("weapon", "slot", 4, "variation", 0);
			case 410 -> InputForwarder.button(1, true);
			case 412 -> InputForwarder.button(1, false);
			case 442 -> shot(minecraft, "S5 the guest's copy of the railcannon's beam");
			case 480 -> {
				debug("sharedshots", "", 0, "", 0);
				state(minecraft, "S6 the end");
				aimAt = null;
			}
			case 520 -> {
				log("over");
				return false;
			}
			default -> {
			}
		}

		return true;
	}

	/**
	 * Demo 52 (round 36, the user's four: PvP as a setting both players turn on, an enemy that stayed when its owner died, the coin and
	 * players, Steve seeing ULTRAKILL's picture). The guest (demo 53, fake_guest.py --r36) has PvP on all along.
	 * <ol>
	 * <li>PvP: this V1's revolver at the guest with this player's PvP off (its hits stop on the guest), then on; the guest's own hits
	 * (fake_guest.py, about 6 s and 21 s after it was put here) the same.</li>
	 * <li>Coins: a coin shot with a zombie farther off than the guest: with Coins Hit Players on it goes to the guest, off to the zombie.</li>
	 * <li>Steve's view: a Filth by the guest, then V1 mode off (F7): screenshots in first and third person (the guest's V1 and the Filth in
	 * ULTRAKILL's picture over Steve's view), the head turned for a second, and how the picture kept up.</li>
	 * <li>This V1 killed and R with the world spawn 200 blocks east: first the old way (V1's restart reloads the Sandbox, and nothing is
	 * watched or handed over: the Filth is gone); then the new way with a Filth again, the world spawn here (it stays this ULTRAKILL's),
	 * and 200 blocks east (it goes to the guest's ULTRAKILL); then the guest is sent 200 blocks off and its enemy (the one it took) comes
	 * to this ULTRAKILL, with the health it had there.</li>
	 * </ol>
	 */
	private static boolean round36(final Minecraft minecraft, final IntegratedServer server, final int t, final int x, final int y, final int z) {
		String me = minecraft.player.getName().getString();
		ModSettings.Values s = ModSettings.get();
		switch (t) {
			case 20 -> {
				command(server, "gamerule pvp true");
				s.pvp = false;
				s.coinsAtPlayers = true;
				ModSettings.changed();
				command(server, String.format(Locale.ROOT, "tp %s %d.5 %d %d.5 -90 0", me, x, y, z));
				command(server, String.format(Locale.ROOT, "tp %s %d.5 %d %d.5 90 0", guest, x + 5, y, z));
				log("round 36: the server's pvp rule on, this player's PvP setting off (the guest's on); V1 at the middle facing east, the guest 5 blocks east");
			}
			case 40 -> aimAt = new Vec3(x + 5.5, y + 1.2, z + 0.5);
			case 60 -> state(minecraft, "P0 this player's PvP off, the guest's on");
			case 100 -> debug("weapon", "slot", 1, "variation", 0);
			case 140, 160, 180, 320, 340, 360 -> InputForwarder.button(1, true);
			case 142, 162, 182, 322, 342, 362 -> InputForwarder.button(1, false);
			case 200 -> state(minecraft, "P1 after three revolver shots at the guest with this player's PvP off");
			case 260 -> {
				s.pvp = true;
				ModSettings.changed();
				log("round 36: this player's PvP setting on");
			}
			case 300 -> state(minecraft, "P2 PvP on for both");
			case 380 -> state(minecraft, "P3 after three revolver shots at the guest with PvP on for both");
			case 470 -> {
				state(minecraft, "P4 after the guest's second three hits");
				command(server, String.format(Locale.ROOT, "tp %s %d.5 %d %d.5 -90 0", me, x, y, z));
				command(server, String.format(Locale.ROOT, "tp %s %d.5 %d %d.5 90 0", guest, x + 5, y, z));
				// a zombie farther off than the guest, standing still: a coin goes for the guest first
				command(server, String.format(Locale.ROOT, "summon minecraft:zombie %d.5 %d %d.5 {NoAI:1b,Silent:1b,PersistenceRequired:1b}", x + 8, y, z + 4));
			}
			case 490 -> aimAt = new Vec3(x + 6.5, y + 1.5, z + 2.0);
			case 520 -> {
				debug("coin", "", 0, "", 0);
				log("round 36: a coin, shot (Coins Hit Players on): the guest 5 blocks off, a zombie 9");
			}
			case 560 -> state(minecraft, "C1 after a coin with Coins Hit Players on");
			case 580 -> {
				s.coinsAtPlayers = false;
				ModSettings.changed();
				log("round 36: Coins Hit Players off");
			}
			case 620 -> {
				debug("coin", "", 0, "", 0);
				log("round 36: a coin, shot (Coins Hit Players off)");
			}
			case 660 -> {
				state(minecraft, "C2 after a coin with Coins Hit Players off");
				command(server, "kill @e[type=minecraft:zombie]");
				s.coinsAtPlayers = true;
				ModSettings.changed();
			}
			// Steve's view: a Filth by the guest, then V1 mode off
			case 680 -> {
				spawn("Filth", x + 4.5, y, z + 3.5);
				log("round 36: a Filth 1 block from the guest's V1");
				aimAt = null;
			}
			case 720 -> {
				key(minecraft, InputConstants.KEY_F7);
				log("round 36: F7: V1 mode off");
			}
			case 760 -> {
				log("round 36: Steve's view: watching " + Control.watching() + ", the picture shown " + FrameOverlay.shownFrame() + "; " + FrameOverlay.takeSteveStats());
				state(minecraft, "S0 Steve has the controls");
			}
			case 780 -> shot(minecraft, "S1 Steve's view, first person: the guest's V1 and the Filth in ULTRAKILL's picture");
			case 790 -> {
				minecraft.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK);
				// straight at the guest's V1, 5 blocks on: Steve stands between it and the camera
				minecraft.player.setYRot(-90.0F);
				minecraft.player.setXRot(0.0F);
			}
			case 830 -> shot(minecraft, "S2 Steve's view, third person behind: the guest's V1 straight behind Steve, hidden where he is");
			case 840 -> {
				minecraft.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
				log("round 36: Steve's view so far: " + FrameOverlay.takeSteveStats());
			}
			case 862 -> {
				log("round 36: Steve turned 90 degrees in 1 s: " + FrameOverlay.takeSteveStats());
				minecraft.player.setYRot(-90.0F);
				minecraft.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK);
			}
			// fake_guest.py plays as Steve from about here (its camera stops): Minecraft draws the guest, with a depth box in ULTRAKILL
			case 900 -> {
				shot(minecraft, "S4 Steve's view, third person: the guest as Steve (drawn by Minecraft) and the Filth");
				state(minecraft, "S3 after Steve turned");
			}
			case 905 -> minecraft.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
			case 920 -> {
				key(minecraft, InputConstants.KEY_F7);
				log("round 36: F7: V1 mode on");
			}
			// the old way first: V1's restart reloaded the Sandbox (its enemies with it), and nothing was watched or handed over
			case 980 -> {
				dev.ukmc.ukpassthrough.server.ServerUkEnemies.handovers = false;
				debug("restartreload", "on", 1, "", 0);
				command(server, String.format(Locale.ROOT, "tp %s %d.5 %d %d.5 -90 0", me, x, y, z));
				command(server, String.format(Locale.ROOT, "tp %s %d.5 %d %d.5 90 0", guest, x + 5, y, z));
				command(server, String.format(Locale.ROOT, "setworldspawn %d %d %d", x + 200, y, z));
				log("round 36: H0, the old way: the world spawn 200 blocks east");
			}
			case 1020 -> enemies(server, "H0 before this V1 dies");
			case 1040, 1060, 1320, 1340, 1540, 1560 -> command(server, "damage " + me + " 60 minecraft:generic");
			case 1100, 1380, 1600 -> InputForwarder.key(InputConstants.KEY_R, true);
			case 1102, 1382, 1602 -> {
				InputForwarder.key(InputConstants.KEY_R, false);
				log("round 36: R pressed to come back");
			}
			case 1200 -> enemies(server, "H0 the old way, 5 s after this V1 came back 200 blocks east");
			// the new way: a Filth again, then a death with the world spawn here (it stays this ULTRAKILL's), then 200 blocks east
			case 1220 -> {
				dev.ukmc.ukpassthrough.server.ServerUkEnemies.handovers = true;
				debug("restartreload", "on", 0, "", 0);
				command(server, String.format(Locale.ROOT, "setworldspawn %d %d %d", x, y, z));
				command(server, String.format(Locale.ROOT, "tp %s %d.5 %d %d.5 -90 0", me, x, y, z));
				command(server, String.format(Locale.ROOT, "tp %s %d.5 %d %d.5 90 0", guest, x + 5, y, z));
				log("round 36: N, the new way, the world spawn here");
			}
			case 1260 -> spawn("Filth", x + 4.5, y, z + 3.5);
			case 1300 -> enemies(server, "N0 before this V1 dies (the world spawn here)");
			case 1480 -> enemies(server, "N1 5 s after this V1 came back here");
			case 1500 -> {
				command(server, String.format(Locale.ROOT, "setworldspawn %d %d %d", x + 200, y, z));
				command(server, String.format(Locale.ROOT, "tp %s %d.5 %d %d.5 90 0", guest, x + 5, y, z));
				log("round 36: H1, the new way, the world spawn 200 blocks east");
			}
			case 1520 -> enemies(server, "H1 before this V1 dies");
			case 1700 -> enemies(server, "H1 the new way, 5 s after this V1 came back 200 blocks east");
			case 1720 -> command(server, String.format(Locale.ROOT, "tp %s %d.5 %d %d.5 -90 0", me, x, y, z));
			case 1800 -> {
				enemies(server, "H2 this V1 back by the guest's enemy");
				command(server, String.format(Locale.ROOT, "tp %s %d.5 %d %d.5 90 0", guest, x + 200, y + 5, z + 30));
				log("round 36: H2, the guest sent 200 blocks east");
			}
			case 1900 -> enemies(server, "H2 5 s after the guest went");
			case 1940 -> {
				command(server, String.format(Locale.ROOT, "setworldspawn %d %d %d", x, y, z));
				debug("clearenemies", "", 0, "", 0);
				state(minecraft, "R36 the end");
			}
			case 1980 -> {
				log("over");
				return false;
			}
			default -> {
				if (t > 840 && t < 860) {
					// Steve turns his head: 90 degrees in a second (the picture is drawn from Minecraft's camera, a little later)
					minecraft.player.setYRot(minecraft.player.getYRot() + 4.5F);
				}
			}
		}

		return true;
	}

	/**
	 * Demo 54 (round 37, the user: "lets actually give steve functionality with ultrakill"): this player as Steve, a diamond sword in hand,
	 * the guest (fake_guest.py --r37) 8 blocks east.
	 * <ol>
	 * <li>A Filth 3 blocks east goes for Steve and bites (his health in Minecraft), then left clicks every 6 ticks: parries.</li>
	 * <li>A still Filth 2 blocks east: Steve's sword (gameMode.attack on its entity) kills it in ULTRAKILL.</li>
	 * <li>A Stray 12 blocks north: its shots at Steve, left clicks every 4 ticks: a parried shot.</li>
	 * <li>A still Filth just in front and to the right, Steve looking down at it: shots with and without the hand mask.</li>
	 * <li>Steve walks for 2 s: the camera's shake (view bob); V1's footsteps left out.</li>
	 * <li>Third person facing the guest's V1 (the exact shape); the guest's own enemy hits Steve, Steve's sword on it goes to the guest.</li>
	 * </ol>
	 */
	private static boolean round37(final Minecraft minecraft, final IntegratedServer server, final int t, final int x, final int y, final int z) {
		String me = minecraft.player.getName().getString();
		switch (t) {
			case 20 -> {
				command(server, String.format(Locale.ROOT, "tp %s %d.5 %d %d.5 -90 0", me, x, y, z));
				command(server, String.format(Locale.ROOT, "tp %s %d.5 %d %d.5 90 0", guest, x + 8, y, z));
				server.execute(() -> {
					// in the hand Steve has out (the give command left the hotbar empty in the first runs)
					ServerPlayer sp = server.getPlayerList().getPlayerByName(me);
					if (sp != null) {
						sp.getInventory().setItem(sp.getInventory().getSelectedSlot(), new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DIAMOND_SWORD));
					}
				});
				command(server, "effect clear " + me);
				log("round 37: Steve at the middle facing east, a diamond sword; the guest 8 blocks east");
			}
			case 40 -> {
				log("round 37: Steve holds " + minecraft.player.getMainHandItem());
				key(minecraft, InputConstants.KEY_F7);
				log("round 37: F7: Steve");
			}
			case 80 -> {
				log("round 37: Steve's view " + Control.watching() + ", health " + minecraft.player.getHealth());
				state(minecraft, "T0 Steve");
			}
			case 100 -> {
				spawn("Filth", x + 3.5, y, z + 0.5);
				log("round 37: A, a Filth 3 blocks east of Steve");
			}
			case 180 -> {
				log("round 37: A, after 4 s of the Filth: Steve's health " + minecraft.player.getHealth() + "; a click whenever there's something to parry from now");
				debug("steveautoparry", "on", 1, "", 0);
			}
			case 300 -> {
				log("round 37: A, after the clicks: Steve's health " + minecraft.player.getHealth());
				debug("steveautoparry", "on", 0, "", 0);
			}
			case 310 -> {
				debug("clearenemies", "", 0, "", 0);
				command(server, String.format(Locale.ROOT, "tp %s %d.5 %d %d.5 -90 0", me, x, y, z));
				command(server, "effect give " + me + " minecraft:instant_health 1 3");
			}
			case 320 -> {
				still("Filth", x + 2.5, y, z + 0.5);
				log("round 37: B, a still Filth 2 blocks east");
			}
			case 130, 170, 260, 540, 620 -> debug("targets", "", 0, "", 0);
			case 380 -> {
				Entity enemy = ownEnemy(minecraft, 5.0);
				log("round 37: B, Steve's sword at " + (enemy == null ? "nothing (no ULTRAKILL enemy's entity within 5 blocks)" : "entity " + enemy.getId()));
				if (enemy != null) {
					minecraft.gameMode.attack(minecraft.player, enemy);
				}

				server.execute(() -> {
					ServerPlayer sp = server.getPlayerList().getPlayerByName(me);
					if (sp != null) {
						log("round 37: B, on the server Steve holds " + sp.getMainHandItem() + " (slot " + sp.getInventory().getSelectedSlot() + "), attack damage "
							+ sp.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE) + ", strength " + sp.getAttackStrengthScale(0.5F)
							+ "; the client's slot " + minecraft.player.getInventory().getSelectedSlot());
					}
				});
			}
			case 400 -> debug("targets", "", 0, "", 0);
			case 440 -> {
				state(minecraft, "T1 after Steve's sword");
				debug("clearenemies", "", 0, "", 0);
			}
			case 450 -> {
				command(server, String.format(Locale.ROOT, "tp %s %d.5 %d %d.5 180 0", me, x, y, z));
				command(server, "effect give " + me + " minecraft:instant_health 1 3");
			}
			case 460 -> {
				spawn("Stray", x + 0.5, y, z - 11.5);
				minecraft.player.setYRot(180.0F);
				log("round 37: C, a Stray 12 blocks north, Steve facing it; a click whenever there's something to parry");
				debug("steveautoparry", "on", 1, "", 0);
				// the Stray hung in the air in two runs: its ground and navmesh every second for 6 s
				debug("enemyground", "for", 6, "every", 1);
			}
			case 700 -> {
				debug("steveautoparry", "on", 0, "", 0);
				log("round 37: C, after the Stray: Steve's health " + minecraft.player.getHealth());
				debug("clearenemies", "", 0, "", 0);
			}
			case 712 -> command(server, String.format(Locale.ROOT, "tp %s %d.5 %d %d.5 -90 0", me, x, y, z));
			case 720 -> {
				minecraft.player.setYRot(-90.0F);
				minecraft.player.setXRot(0.0F);
				// 40 degrees to Steve's right and a little below his eyes: where his hand and sword are drawn
				still("Filth", x + 2.0, y, z + 2.2);
				log("round 37: D, a still Filth in front of Steve to his right, behind his hand and sword");
			}
			case 780 -> {
				FrameOverlay.handMask = false;
				log("round 37: D, the hand mask off (as before round 37)");
			}
			case 786 -> shot(minecraft, "S5a the picture over Steve's hand (without the mask)");
			case 790 -> FrameOverlay.handMask = true;
			case 796 -> shot(minecraft, "S5b Steve's hand in front of the Filth (with the mask)");
			case 810 -> {
				debug("clearenemies", "", 0, "", 0);
				minecraft.player.setXRot(0.0F);
				SteveCamera.takeStats();
				debug("stevesounds", "", 0, "", 0);
				minecraft.options.keyUp.setDown(true);
				log("round 37: E, Steve walks east for 2 s, jumping twice");
			}
			case 825, 838 -> minecraft.options.keyJump.setDown(true);
			case 829, 842 -> minecraft.options.keyJump.setDown(false);
			case 850 -> {
				minecraft.options.keyUp.setDown(false);
				log("round 37: E, " + SteveCamera.takeStats());
				debug("stevesounds", "", 0, "", 0);
			}
			case 860 -> {
				command(server, String.format(Locale.ROOT, "tp %s %d.5 %d %d.5 -90 0", me, x, y, z));
				command(server, String.format(Locale.ROOT, "tp %s %d.5 %d %d.5 90 0", guest, x + 5, y, z));
			}
			case 880 -> {
				minecraft.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK);
				minecraft.player.setYRot(-90.0F);
			}
			case 900 -> shot(minecraft, "S6 third person: the guest's V1 straight behind Steve, cut by his model as posed");
			case 905 -> minecraft.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
			// fake_guest.py --r37 lists an enemy of its own beside Steve from about 44 s after it was put here (t 900), and hits Steve with it
			case 990 -> command(server, String.format(Locale.ROOT, "tp %s %d.5 %d %d.5 -90 0", me, x, y, z));
			case 1000 -> {
				Entity enemy = ghost(minecraft);
				log("round 37: F, Steve's sword at the guest's enemy: " + (enemy == null ? "none here" : "entity " + enemy.getId()));
				if (enemy != null && minecraft.player.distanceTo(enemy) < 5.0F) {
					minecraft.gameMode.attack(minecraft.player, enemy);
				}
			}
			case 1060 -> state(minecraft, "T2 after the guest's enemy (Steve's health " + minecraft.player.getHealth() + ")");
			case 1080 -> {
				key(minecraft, InputConstants.KEY_F7);
				log("round 37: F7: V1 again");
			}
			case 1120 -> {
				log("over");
				return false;
			}
			default -> {
				// the auto clicks above stand in for a player's timing (debug steveautoparry)
			}
		}

		return true;
	}

	/**
	 * Demo 56 (round 38, alone, the user: "sometimes ultrakill enemies will get stuck in the air when hit as minecraft steve", "when the
	 * enemies are killed by minecraft steve their ragdolls dont get launched quite as far", "when steve punches like the ground or something
	 * it still makes the ultrakill punching noise"): this player as Steve, with ULTRAKILL's enemy ground trace on all along.
	 * <ol>
	 * <li>S: a left click looking down at the floor (the punch's first frame says whether the floor was in its reach and whether it hit it).</li>
	 * <li>H: a Stray and a Filth; Steve's fist (a click and a hit) on the nearer every 2 s, 8 times, from alternate sides.</li>
	 * <li>K: sword kills of a Filth (one hit) and a Stray (three), three times each, with a killing blow's own push (a tenth of a hit's for
	 * these: round 38's first runs compared the old push and others; "steve's kill: of its ... parts, the farthest ...").</li>
	 * </ol>
	 */
	private static boolean round38(final Minecraft minecraft, final IntegratedServer server, final int t, final int x, final int y, final int z) {
		String me = minecraft.player.getName().getString();
		switch (t) {
			case 20 -> {
				command(server, String.format(Locale.ROOT, "tp %s %d.5 %d %d.5 -90 0", me, x, y, z));
				server.execute(() -> {
					ServerPlayer sp = server.getPlayerList().getPlayerByName(me);
					if (sp != null) {
						sp.getInventory().setItem(0, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DIAMOND_SWORD));
					}
				});
				command(server, "effect clear " + me);
				// nothing of ULTRAKILL's hurts Steve here (resistance V): the test is the enemies'
				command(server, "effect give " + me + " minecraft:resistance 600 4 true");
				log("round 38: Steve at the middle facing east, a diamond sword in the first slot");
			}
			case 40 -> {
				minecraft.player.getInventory().setSelectedSlot(1);
				key(minecraft, InputConstants.KEY_F7);
				log("round 38: F7: Steve, an empty hand");
			}
			case 60 -> debug("enemyground", "for", 75, "every", 0.5F);
			case 66 -> minecraft.player.setXRot(60.0F);
			case 70 -> {
				log("round 38: S, a left click at the floor");
				Control.steveClicked();
			}
			case 76 -> minecraft.player.setXRot(0.0F);
			case 80 -> {
				spawn("Stray", x + 4.5, y, z + 0.5);
				spawn("Filth", x + 4.5, y, z - 2.5);
				log("round 38: H, a Stray and a Filth 4 blocks east; Steve's fist on the nearer every 2 s, 8 times");
			}
			case 470 -> {
				log("round 38: H over");
				debug("clearenemies", "", 0, "", 0);
				command(server, String.format(Locale.ROOT, "tp %s %d.5 %d %d.5 -90 0", me, x, y, z));
			}
			case 480 -> {
				minecraft.player.getInventory().setSelectedSlot(0);
				log("round 38: K, the sword; three kills each of a Filth and a Stray");
			}
			case 500, 760, 1020 -> spawn("Filth", x + 3.5, y, z + 0.5);
			// a clear and a spawn in the same tick: the clear took the new one too (round 37's lesson)
			case 590, 850, 1110 -> debug("clearenemies", "", 0, "", 0);
			case 600, 860, 1120 -> spawn("Stray", x + 3.5, y, z + 0.5);
			case 740 -> debug("clearenemies", "", 0, "", 0);
			case 1000 -> debug("clearenemies", "", 0, "", 0);
			case 1260 -> {
				log("over");
				return false;
			}
			default -> {
				// H: a hit every 40 ticks from 120 (Steve put beside the enemy 3 ticks before); K: the Filth at 40 ticks after its spawn, the Stray at
				// 40, 70 and 100
				int hit = -1;
				if (t >= 117 && t < 440) {
					hit = (t - 117) % 40 == 0 ? 0 : (t - 120) % 40 == 0 ? 1 : -1;
				} else if (t >= 537 && t < 1240) {
					int k = (t - 500) % 260;
					hit = k == 37 || k == 137 || k == 167 || k == 197 ? 0 : k == 40 || k == 140 || k == 170 || k == 200 ? 1 : -1;
				}

				if (hit == 0) {
					Entity enemy = ownEnemy(minecraft, 30.0);
					if (enemy != null) {
						boolean east = (t / 40) % 2 == 1;
						command(server, String.format(Locale.ROOT, "tp %s %.2f %d %.2f %d 0", me, enemy.getX() + (east ? 1.8 : -1.8), y, enemy.getZ(), east ? 90 : -90));
					}
				} else if (hit == 1) {
					Entity enemy = ownEnemy(minecraft, 4.5);
					log("round 38: Steve's " + (minecraft.player.getMainHandItem().isEmpty() ? "fist" : "sword") + " at " + (enemy == null
						? "nothing (no ULTRAKILL enemy within 4.5 blocks)" : "entity " + enemy.getId() + String.format(Locale.ROOT, " at %.2f %.2f %.2f", enemy.getX(), enemy.getY(), enemy.getZ())));
					// a real left click: the parry punch too
					Control.steveClicked();
					if (enemy != null) {
						minecraft.gameMode.attack(minecraft.player, enemy);
					}
				}
			}
		}

		return true;
	}

	/** This player's own ULTRAKILL enemy's entity within {@code range} blocks (not another player's), or null. */
	private static Entity ownEnemy(final Minecraft minecraft, final double range) {
		for (Entity e : minecraft.level.entitiesForRendering()) {
			if (e instanceof dev.ukmc.ukpassthrough.UkEnemy && !UkEnemies.ghost(e.getId()) && e.distanceTo(minecraft.player) < range) {
				return e;
			}
		}

		return null;
	}

	private static void still(final String name, final double x, final double y, final double z) {
		com.google.gson.JsonObject m = UkLink.type("debug");
		m.addProperty("what", "spawn");
		m.addProperty("name", name);
		com.google.gson.JsonArray p3 = new com.google.gson.JsonArray();
		p3.add(x);
		p3.add(y);
		p3.add(z);
		m.add("p", p3);
		m.addProperty("yaw", 0.0F);
		m.addProperty("still", true);
		UkLink.get().send(m);
	}

	/** Every player's ULTRAKILL enemies on the server now (whose, which, where), for the log. */
	private static void enemies(final IntegratedServer server, final String label) {
		server.execute(() -> {
			StringBuilder b = new StringBuilder(label).append(": ULTRAKILL enemies on the server:");
			int n = 0;
			for (Entity e : server.overworld().getAllEntities()) {
				if (e instanceof dev.ukmc.ukpassthrough.UkEnemy enemy && enemy.isAlive()) {
					ServerPlayer owner = enemy.owner() == null ? null : server.getPlayerList().getPlayer(enemy.owner());
					b.append(String.format(Locale.ROOT, " [entity %d, %s's enemy %d at %.1f %.1f %.1f]", e.getId(), owner == null ? "?" : owner.getPlainTextName(), enemy.ukId(), e.getX(),
						e.getY(), e.getZ()));
					n++;
				}
			}

			log(n == 0 ? b.append(" none").toString() : b.toString());
		});
		state(Minecraft.getInstance(), label);
	}

	private static void spawn(final String name, final double x, final double y, final double z) {
		com.google.gson.JsonObject m = UkLink.type("debug");
		m.addProperty("what", "spawn");
		m.addProperty("name", name);
		com.google.gson.JsonArray p3 = new com.google.gson.JsonArray();
		p3.add(x);
		p3.add(y);
		p3.add(z);
		m.add("p", p3);
		m.addProperty("yaw", 0.0F);
		m.addProperty("still", false);
		UkLink.get().send(m);
	}

	private static void key(final Minecraft minecraft, final int key) {
		minecraft.keyboardHandler.keyPress(minecraft.getWindow().handle(), InputConstants.PRESS, new net.minecraft.client.input.KeyEvent(key, 0, 0));
		minecraft.keyboardHandler.keyPress(minecraft.getWindow().handle(), InputConstants.RELEASE, new net.minecraft.client.input.KeyEvent(key, 0, 0));
	}

	/** The guest's ULTRAKILL enemy's entity as this client has it (round 35), or null. */
	private static Entity ghost(final Minecraft minecraft) {
		for (Entity e : minecraft.level.entitiesForRendering()) {
			if (e instanceof dev.ukmc.ukpassthrough.UkEnemy && UkEnemies.ghost(e.getId())) {
				return e;
			}
		}

		return null;
	}

	/**
	 * Demo 47, the guest's side (the second Minecraft, tools\start_installed.py --guest): its own F2 screenshots of what it shows (the
	 * host isn't drawn as Steve while ULTRAKILL draws its V1, and the fake ULTRAKILL here draws nothing), and what it knows of the server.
	 */
	static boolean guest(final Minecraft minecraft, final int at) {
		if (minecraft.player == null || minecraft.level == null) {
			return at < 20 * 120;
		}

		if (at == 0 && round36) {
			// demo 53 (round 36): the guest has PvP on all along; the host turns its own on halfway
			ModSettings.get().pvp = true;
			ModSettings.changed();
			log("guest: PvP setting on");
		}

		if (at % 100 == 0) {
			StringBuilder b = new StringBuilder("guest: the server ").append(ServerLink.modded() ? "has the mod" : "hasn't the mod").append(", ").append(ServerLink.players())
				.append(" players, pvp ").append(ServerLink.pvp()).append(", other V1s ").append(Others.drawnCount()).append(';');
			for (net.minecraft.world.entity.player.Player other : minecraft.level.players()) {
				if (other != minecraft.player) {
					b.append(String.format(Locale.ROOT, " %s at %.1f %.1f %.1f %s", other.getPlainTextName(), other.getX(), other.getY(), other.getZ(),
						Others.hidden(other) ? "(not drawn by Minecraft: ULTRAKILL draws its V1)" : "(drawn by Minecraft)"));
				}
			}

			log(b.toString());
		}

		if (at == 200 || at == 400 || at == 600) {
			shot(minecraft, "G" + at / 200 + " the guest's own picture");
		}

		return at < 20 * (round36 || round37 ? 200 : 150);
	}

	/** V1's look towards {@link #aimAt}, a little each tick. */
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

	/** What the server has of each player and V1 now. */
	private static void state(final Minecraft minecraft, final String label) {
		IntegratedServer server = minecraft.getSingleplayerServer();
		if (server == null) {
			return;
		}

		StringBuilder b = new StringBuilder(label).append(": ");
		for (ServerPlayer sp : server.getPlayerList().getPlayers()) {
			V1Players.V1 v1 = V1Players.find(sp);
			b.append(String.format(Locale.ROOT, "[%s at %.1f %.1f %.1f, health %.1f, V1 %s%s, feet %s] ", sp.getPlainTextName(), sp.getX(), sp.getY(), sp.getZ(), sp.getHealth(),
				v1 != null && v1.driving ? "drives" : "doesn't drive", v1 != null && v1.dead ? " (dead)" : "",
				v1 == null || v1.feet == null ? "-" : String.format(Locale.ROOT, "%.1f %.1f %.1f", v1.feet.x, v1.feet.y, v1.feet.z)));
		}

		b.append("world frozen ").append(server.tickRateManager().isFrozen()).append(", tick rate ").append(server.tickRateManager().tickrate());
		b.append(", ULTRAKILL here draws ").append(Others.drawnCount()).append(" other V1s");
		for (net.minecraft.world.entity.player.Player other : minecraft.level.players()) {
			if (other != minecraft.player) {
				b.append(", ").append(other.getPlainTextName()).append(Others.hidden(other) ? " not drawn by Minecraft (ULTRAKILL draws its V1)" : " drawn by Minecraft as Steve");
			}
		}

		Entity ghost = ghost(minecraft);
		b.append(", the guest's ULTRAKILL enemy here: ").append(ghost == null ? "none" : "entity " + ghost.getId());
		log(b.toString());
	}

	private static void logHusk(final Minecraft minecraft) {
		IntegratedServer server = minecraft.getSingleplayerServer();
		if (server == null) {
			return;
		}

		server.execute(() -> {
			for (Entity e : server.overworld().getAllEntities()) {
				if (e instanceof Husk husk) {
					LivingEntity target = husk.getTarget();
					log(String.format(Locale.ROOT, "husk %d at %.1f %.1f %.1f, health %.1f, after %s", husk.getId(), husk.getX(), husk.getY(), husk.getZ(), husk.getHealth(),
						target == null ? "nobody" : target.getPlainTextName()));
					return;
				}
			}

			log("no husk");
		});
	}

	private static void debug(final String what, final String key1, final Object value1, final String key2, final Object value2) {
		com.google.gson.JsonObject m = UkLink.type("debug");
		m.addProperty("what", what);
		if (value1 instanceof Number n) {
			m.addProperty(key1, n);
		}

		if (value2 instanceof Number n) {
			m.addProperty(key2, n);
		}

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
		UKPassthrough.LOG.info("demo {} {}: V1 {}", shotsOnly ? 51 : round36 ? 52 : round38 ? 56 : round37 ? 54 : 46, what, p == null ? "-" : String.format(Locale.ROOT, "feet %.2f %.2f %.2f yaw %.1f pitch %.1f", p.fx(), p.fy(), p.fz(), p.yaw(), p.pitch()));
	}
}
