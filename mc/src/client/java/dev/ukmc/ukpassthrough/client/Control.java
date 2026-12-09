package dev.ukmc.ukpassthrough.client;

import com.google.gson.JsonObject;
import com.mojang.blaze3d.platform.InputConstants;
import dev.ukmc.ukpassthrough.UKPassthrough;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;

public final class Control {
	private static boolean v1Mode = true;
	private static boolean v1ModeOffHere;
	private static int announcedGeneration = -1;
	private static int viewWidth;
	private static int viewHeight;
	private static boolean inputWasOurs;
	private static int sentPerspective = -1;
	private static float sentDistance = -1f;
	private static volatile boolean pointerWanted;
	private static boolean pointerShown;
	private static volatile boolean ultrakillPaused;
	private static final long EYE_EVERY_NANOS = 4_000_000L;
	private static int eyeNumber;
	private static long eyeSentAt;

	private Control() {
	}

	public static boolean v1Mode() {
		return v1Mode;
	}

	public static boolean driving() {
		Minecraft minecraft = Minecraft.getInstance();
		UkLink link = UkLink.get();
		return v1Mode && link != null && link.connected() && minecraft.level != null && minecraft.player != null && V1State.live() != null;
	}

	public static boolean watching() {
		Minecraft minecraft = Minecraft.getInstance();
		UkLink link = UkLink.get();
		return !v1Mode && link != null && link.connected() && minecraft.level != null && minecraft.player != null;
	}

	public static boolean picture() {
		return driving() || watching();
	}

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

	public static void steveClicked() {
		if (watching()) {
			UkLink.get().send(UkLink.type("steveparry"));
		}
	}

	public static int eyeNumber() {
		return eyeNumber;
	}

	public static boolean inputToUltrakill() {
		Minecraft minecraft = Minecraft.getInstance();
		return driving() && minecraft.gui.screen() == null && minecraft.isWindowActive() && (minecraft.mouseHandler.isMouseGrabbed() || pointerShown);
	}

	public static boolean pointer() {
		return pointerShown;
	}

	static void onPointer(final JsonObject m) {
		pointerWanted = m.get("on").getAsBoolean();
		ultrakillPaused = m.has("paused") && m.get("paused").getAsBoolean();
	}

	static boolean ultrakillSaysPaused() {
		return ultrakillPaused;
	}

	public static boolean ultrakillPaused() {
		return ultrakillPaused && pointerShown && driving();
	}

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

	public static boolean onKey(final int key, final int scancode, final int action) {
		Minecraft minecraft = Minecraft.getInstance();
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

		if (!inputToUltrakill() || reservedForMinecraft(key) || minecraft.options.keyTogglePerspective.matches(key, scancode)) {
			return false;
		}

		if (action != InputConstants.REPEAT) {
			InputForwarder.key(key, action == InputConstants.PRESS);
		}

		return true;
	}

	public static boolean perspectiveButton(final int button) {
		return Minecraft.getInstance().options.keyTogglePerspective.matchesMouse(button);
	}

	private static boolean reservedForMinecraft(final int key) {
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

	private static void steveWithoutMod() {
		if (v1Mode && ServerLink.withoutMod()) {
			v1Mode = false;
			v1ModeOffHere = true;
			sendMode();
			UkLink.chat("§6This server hasn't ULTRAKILL Passthrough§r: you play as Steve here");
		} else if (v1ModeOffHere && Minecraft.getInstance().getConnection() == null) {
			v1ModeOffHere = false;
			v1Mode = true;
			sendMode();
		}
	}

	private static void sendPerspective(final Minecraft minecraft, final UkLink link) {
		CameraType type = minecraft.options.getCameraType();
		int perspective = type.isFirstPerson() ? 0 : type.isMirrored() ? 2 : 1;
		float distance = 4f;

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
