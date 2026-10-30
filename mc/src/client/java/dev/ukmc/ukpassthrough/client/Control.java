package dev.ukmc.ukpassthrough.client;

import com.google.gson.JsonObject;
import com.mojang.blaze3d.platform.InputConstants;
import dev.ukmc.ukpassthrough.UKPassthrough;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.Vec3;

/**
 * Who has the controls. In V1 mode (the default; F7 toggles it) ULTRAKILL moves the player and the camera and
 * gets the keyboard and mouse; Minecraft keeps Esc, T, / and F1-F12, its perspective key wherever it's bound, and Tab for the
 * inventory ({@link V1Inventory}).
 * With V1 mode off you are plain Steve, and V1 waits in ULTRAKILL until it comes back on at Steve's spot (since round 36 it waits
 * at Steve's feet, unseen and unhurt, and ULTRAKILL's picture is still shown, drawn from Steve's camera: {@link #watching}). Client
 * thread.
 * <p>
 * Minecraft's perspective (first person, third person behind or in front) goes to ULTRAKILL, which draws its picture
 * from there: {"t":"persp","p":0|1|2,"d":blocks back}, on a change and for each new connection.
 * <p>
 * While one of ULTRAKILL's own menus wants a pointer ({"t":"pointer","on":true}, round 17: the Sandbox arm's spawn menu,
 * the alter menu, the cheats menu), Minecraft lets go of the mouse: its cursor shows over the window, which shows ULTRAKILL's
 * picture, and goes to ULTRAKILL as the pointer (MouseHandlerMixin), with the buttons, wheel and keys as before, and Esc
 * (which closes ULTRAKILL's menu). When the menu closes, Minecraft takes the mouse again.
 */
public final class Control {
	private static boolean v1Mode = true;
	/** V1 mode went off by itself on a server without the mod (comes back on leaving it). */
	private static boolean v1ModeOffHere;
	private static int announcedGeneration = -1;
	private static int viewWidth;
	private static int viewHeight;
	private static boolean inputWasOurs;
	private static int sentPerspective = -1;
	private static float sentDistance = -1f;
	/** ULTRAKILL said one of its menus wants a pointer (link thread), and Minecraft's cursor is it now (client thread). */
	private static volatile boolean pointerWanted;
	private static boolean pointerShown;
	/** ULTRAKILL's pause menu is open (round 25: the settings menu opens ULTRAKILL's options there): Minecraft pauses too. */
	private static volatile boolean ultrakillPaused;
	/** Minecraft's camera goes to ULTRAKILL at most this often while Steve watches (round 36), and the last one's number and time. */
	private static final long EYE_EVERY_NANOS = 4_000_000L;
	private static int eyeNumber;
	private static long eyeSentAt;

	private Control() {
	}

	public static boolean v1Mode() {
		return v1Mode;
	}

	/** V1 moves the player and the camera: linked, in a world, V1 mode on, and ULTRAKILL sending its camera. */
	public static boolean driving() {
		Minecraft minecraft = Minecraft.getInstance();
		UkLink link = UkLink.get();
		return v1Mode && link != null && link.connected() && minecraft.level != null && minecraft.player != null && V1State.live() != null;
	}

	/**
	 * Steve has the controls (V1 mode off) while ULTRAKILL is linked and in a world (round 36, the user's request: "the player who is steve
	 * should still be able to see all the ultrakill stuff and see the other player as v1"): Minecraft's camera goes to ULTRAKILL every
	 * frame ({@link #sendEye}), which draws its picture from there without V1's arms and HUD, and the picture is shown over Minecraft's
	 * world as while V1 drives (FrameOverlay).
	 */
	public static boolean watching() {
		Minecraft minecraft = Minecraft.getInstance();
		UkLink link = UkLink.get();
		return !v1Mode && link != null && link.connected() && minecraft.level != null && minecraft.player != null;
	}

	/** ULTRAKILL's picture goes over Minecraft's world: V1 drives, or Steve watches ({@link #watching}). */
	public static boolean picture() {
		return driving() || watching();
	}

	/**
	 * CameraMixin, each frame while Steve watches: Minecraft's own camera for this frame ({"t":"eye","n":number,"p":[x,y,z],"r":[yaw,
	 * pitch,roll],"fov":vertical degrees,"pl":[Steve's feet],"look":[yaw,pitch]}), at most 250 a second. ULTRAKILL draws its picture from it
	 * and sends the number back with the picture ({@link FrameOverlay#beforeWorld}). Since round 37 the camera has Minecraft's view bob and
	 * hurt tilt in it ({@code camera}: {x, y, z, yaw, pitch, roll}, SteveCamera), and the V1 waiting at Steve's feet in ULTRAKILL stands
	 * there and looks where he looks (without the bob): ULTRAKILL's enemies hit it for him, and it parries for his left click.
	 */
	public static void sendEye(final double[] camera, final float fov, final Vec3 feet, final float lookYaw, final float lookPitch) {
		long now = System.nanoTime();
		if (now - eyeSentAt < EYE_EVERY_NANOS) {
			return;
		}

		eyeSentAt = now;
		int n = ++eyeNumber;
		JsonObject m = UkLink.type("eye");
		m.addProperty("n", n);
		com.google.gson.JsonArray p = new com.google.gson.JsonArray();
		p.add(camera[0]);
		p.add(camera[1]);
		p.add(camera[2]);
		m.add("p", p);
		com.google.gson.JsonArray r = new com.google.gson.JsonArray();
		r.add((float) camera[3]);
		r.add((float) camera[4]);
		r.add((float) camera[5]);
		m.add("r", r);
		m.addProperty("fov", fov);
		if (feet != null) {
			com.google.gson.JsonArray f = new com.google.gson.JsonArray();
			f.add(Math.round(feet.x * 1000.0) / 1000.0);
			f.add(Math.round(feet.y * 1000.0) / 1000.0);
			f.add(Math.round(feet.z * 1000.0) / 1000.0);
			m.add("pl", f);
		}

		com.google.gson.JsonArray look = new com.google.gson.JsonArray();
		look.add(lookYaw);
		look.add(lookPitch);
		m.add("look", look);
		UkLink.get().send(m);
	}

	/**
	 * MinecraftMixin: Steve's left click (round 37). While he watches it's a parry in ULTRAKILL too ({"t":"steveparry"}: the V1 standing in
	 * for him punches with the Feedbacker, which only parries; uk/src/SteveParry.cs).
	 */
	public static void steveClicked() {
		if (watching()) {
			UkLink.get().send(UkLink.type("steveparry"));
		}
	}

	/** The number of the newest camera sent to ULTRAKILL while Steve watches. */
	public static int eyeNumber() {
		return eyeNumber;
	}

	/**
	 * The keyboard and mouse go to ULTRAKILL: driving, no screen (chat, inventory, pause) open, window focused and
	 * the mouse captured, or Minecraft's cursor being the pointer for one of ULTRAKILL's menus. Until Minecraft has the
	 * mouse again (after Alt-Tab) the click that recaptures it is its own.
	 */
	public static boolean inputToUltrakill() {
		Minecraft minecraft = Minecraft.getInstance();
		return driving() && minecraft.gui.screen() == null && minecraft.isWindowActive() && (minecraft.mouseHandler.isMouseGrabbed() || pointerShown);
	}

	/** Minecraft's cursor is the pointer for one of ULTRAKILL's menus. */
	public static boolean pointer() {
		return pointerShown;
	}

	/** From the link thread: {"t":"pointer","on":bool,"paused":bool}. */
	static void onPointer(final JsonObject m) {
		pointerWanted = m.get("on").getAsBoolean();
		ultrakillPaused = m.has("paused") && m.get("paused").getAsBoolean();
	}

	/** Development (the dev demo, whose window never shows the pointer): ULTRAKILL said it's paused. */
	static boolean ultrakillSaysPaused() {
		return ultrakillPaused;
	}

	/** ULTRAKILL's pause menu is up over Minecraft's picture: Minecraft's world pauses with it (GuiMixin), so nothing hurts V1 meanwhile. */
	public static boolean ultrakillPaused() {
		return ultrakillPaused && pointerShown && driving();
	}

	/** Every client tick: the mouse let go while ULTRAKILL's menu wants a pointer (again, if a screen took it meanwhile), taken back after. */
	private static void followPointer(final Minecraft minecraft, final boolean driving) {
		boolean want = pointerWanted && driving && minecraft.gui.screen() == null && minecraft.isWindowActive();
		if (want) {
			if (!pointerShown || minecraft.mouseHandler.isMouseGrabbed()) {
				minecraft.mouseHandler.releaseMouse();
			}

			if (!pointerShown) {
				pointerShown = true;
				UKPassthrough.LOG.info("an ULTRAKILL menu wants the pointer: Minecraft's cursor is it");
			}
		} else if (pointerShown) {
			pointerShown = false;
			if (driving && minecraft.gui.screen() == null && minecraft.isWindowActive()) {
				minecraft.mouseHandler.grabMouse();
			}

			UKPassthrough.LOG.info("the ULTRAKILL menu closed: Minecraft has the mouse again");
		}
	}

	/** A key event from Minecraft's keyboard handler; true when it was used here (Minecraft must ignore it). */
	public static boolean onKey(final KeyEvent event, final int action) {
		Minecraft minecraft = Minecraft.getInstance();
		int key = event.key();
		if (key == InputConstants.KEY_F7) {
			if (action == InputConstants.PRESS && minecraft.level != null && minecraft.gui.screen() == null && UkLink.get().connected()) {
				toggle();
				return true;
			}

			return false;
		}

		if (key == InputConstants.KEY_TAB && V1Inventory.onTab(minecraft, action)) {
			return true;
		}

		if (!inputToUltrakill() || reservedForMinecraft(key) || minecraft.options.keyTogglePerspective.matches(event)) {
			return false;
		}

		if (action != InputConstants.REPEAT) {
			InputForwarder.key(key, action == InputConstants.PRESS);
		}

		return true;
	}

	/** A mouse button bound to Minecraft's perspective key stays Minecraft's. */
	public static boolean perspectiveButton(final int button) {
		return Minecraft.getInstance().options.keyTogglePerspective.matches(InputConstants.Type.MOUSE.getOrCreate(button));
	}

	private static boolean reservedForMinecraft(final int key) {
		// while one of ULTRAKILL's menus has the pointer, Esc is ULTRAKILL's: it closes that menu
		return (key == InputConstants.KEY_ESCAPE && !pointerShown) || key == InputConstants.KEY_T || key == InputConstants.KEY_SLASH
			|| (key >= InputConstants.KEY_F1 && key <= InputConstants.KEY_F12);
	}

	private static void toggle() {
		if (!v1Mode && ServerLink.withoutMod()) {
			UkLink.chat("§6This server hasn't ULTRAKILL Passthrough§r: V1 can't play here, you stay Steve");
			return;
		}

		v1Mode = !v1Mode;
		sendMode();
		UkLink.chat(v1Mode ? "§aV1 mode on§r: ULTRAKILL has the controls (F7 for Steve)" : "§6V1 mode off§r: you're Steve (F7 for V1)");
	}

	/**
	 * On a server without the mod (round 34) V1's hits, damage and explosions would reach nothing, and the server would pull its
	 * dashes back as moving too fast: V1 mode goes off there, as F7 would, until the next world.
	 */
	private static void steveWithoutMod() {
		if (v1Mode && ServerLink.withoutMod()) {
			v1Mode = false;
			v1ModeOffHere = true;
			sendMode();
			UkLink.chat("§6This server hasn't ULTRAKILL Passthrough§r: you play as Steve here");
		} else if (v1ModeOffHere && Minecraft.getInstance().getConnection() == null) {
			// out of that world: V1 mode as it was
			v1ModeOffHere = false;
			v1Mode = true;
			sendMode();
		}
	}

	/**
	 * Minecraft's perspective and how far back its camera goes (the player's scale times its camera distance attribute,
	 * 4 blocks normally), as Camera.alignWithEntity works it out.
	 */
	private static void sendPerspective(final Minecraft minecraft, final UkLink link) {
		CameraType type = minecraft.options.getCameraType();
		int perspective = type.isFirstPerson() ? 0 : type.isMirrored() ? 2 : 1;
		float distance = 4f;
		if (minecraft.player != null) {
			distance = minecraft.player.getScale() * (float) minecraft.player.getAttributeValue(Attributes.CAMERA_DISTANCE);
		}

		if (!link.connected() || (perspective == sentPerspective && Math.abs(distance - sentDistance) < 0.01f)) {
			return;
		}

		sentPerspective = perspective;
		sentDistance = distance;
		JsonObject m = UkLink.type("persp");
		m.addProperty("p", perspective);
		m.addProperty("d", distance);
		link.send(m);
	}

	private static void sendMode() {
		JsonObject m = UkLink.type("mode");
		m.addProperty("v1", v1Mode);
		UkLink.get().send(m);
	}

	/** Every client tick. */
	static void tick(final Minecraft minecraft) {
		UkLink link = UkLink.get();
		int w = minecraft.getWindow().getWidth();
		int h = minecraft.getWindow().getHeight();
		if (link.connected() && link.generation() != announcedGeneration) {
			sentPerspective = -1;
		}

		if (link.connected() && (link.generation() != announcedGeneration || w != viewWidth || h != viewHeight)) {
			announcedGeneration = link.generation();
			viewWidth = w;
			viewHeight = h;
			sendMode();
			// ULTRAKILL renders its picture at the same shape (the field of view only matches at the same aspect)
			JsonObject view = UkLink.type("view");
			view.addProperty("w", w);
			view.addProperty("h", h);
			link.send(view);
		}

		sendPerspective(minecraft, link);
		steveWithoutMod();
		boolean driving = driving();
		UKPassthrough.v1Driving = driving;
		if (!link.connected()) {
			pointerWanted = false;
			ultrakillPaused = false;
		}

		followPointer(minecraft, driving);
		boolean ours = inputToUltrakill();
		if (ours && !inputWasOurs) {
			// whatever Minecraft thought was held (W from walking as Steve) is let go: V1 has the keys now
			KeyMapping.releaseAll();
		} else if (!ours && inputWasOurs) {
			InputForwarder.reset();
		}

		inputWasOurs = ours;
		if (ours) {
			InputForwarder.flush();
		}
	}
}
