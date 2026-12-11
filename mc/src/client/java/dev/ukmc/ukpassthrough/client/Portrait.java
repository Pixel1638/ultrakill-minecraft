package dev.ukmc.ukpassthrough.client;

import com.google.gson.JsonObject;
import com.mojang.blaze3d.systems.RenderSystem;
import dev.ukmc.ukpassthrough.UKPassthrough;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.ValueLayout;
import java.lang.invoke.VarHandle;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;

public final class Portrait {
	private static final int MAX = 512;
	private static final int SLOTS = 3;
	private static final long BYTES = MAX * MAX * 4L;
	static final long REGION_BYTES = 256L + SLOTS * BYTES;
	private static final long OFFSET = FrameOverlay.PORTRAIT_OFFSET;
	private static final long CLOSED_NANOS = 250_000_000L;
	private static final long ASK_NANOS = 10_000_000L;
	private static final long REMIND_NANOS = 1_000_000_000L;
	private static final ResourceLocation ID = new ResourceLocation(UKPassthrough.ID, "v1_portrait");

	private static DynamicTexture texture;
	private static int width;
	private static int height;
	private static boolean showing;
	private static long lastPublished = -1L;
	private static int request;
	private static boolean asked;
	private static int askedGeneration = -1;
	private static long lastDraw;
	private static long lastAsk;
	private static int askedW;
	private static int askedH;
	private static int askedScale;
	private static float askedMx;
	private static float askedMy;
	private static int received;

	private Portrait() {
	}

	public static boolean draw(final GuiGraphics graphics, final int x0, final int y0, final int x1, final int y1, final int size, final float lift, final float mouseX,
		final float mouseY, final LivingEntity entity) {
		Minecraft minecraft = Minecraft.getInstance();
		if (!Control.driving() || entity != minecraft.player || x1 <= x0 || y1 <= y0) {
			return false;
		}

		long now = System.nanoTime();
		lastDraw = now;
		int scale = (int) minecraft.getWindow().getGuiScale();
		float mx = (float) Math.atan(((x0 + x1) / 2.0F - mouseX) / 40.0F);
		float my = (float) Math.atan(((y0 + y1) / 2.0F - mouseY) / 40.0F);
		ask(now, (x1 - x0) * scale, (y1 - y0) * scale, size * scale, lift, mx, my);
		update();
		if (showing && width > 0 && height > 0) {
			RenderSystem.enableBlend();
			graphics.blit(ID, x0, y0, x1 - x0, y1 - y0, 0.0F, 0.0F, width, height, width, height);
		}

		return true;
	}

	private static void ask(final long now, final int w, final int h, final int pixelsPerBlock, final float lift, final float mx, final float my) {
		UkLink link = UkLink.get();
		boolean fresh = !asked;
		if (fresh) {
			request++;
			showing = false;
			received = 0;
			UKPassthrough.LOG.info("V1's portrait: inventory {} open, {}x{} pixels, {} per block", request, w, h, pixelsPerBlock);
		}

		boolean changed = w != askedW || h != askedH || pixelsPerBlock != askedScale || Math.abs(mx - askedMx) > 1.0E-4F || Math.abs(my - askedMy) > 1.0E-4F;
		if (!fresh && link.generation() == askedGeneration && !(changed && now - lastAsk >= ASK_NANOS) && now - lastAsk < REMIND_NANOS) {
			return;
		}

		asked = true;
		askedGeneration = link.generation();
		lastAsk = now;
		askedW = w;
		askedH = h;
		askedScale = pixelsPerBlock;
		askedMx = mx;
		askedMy = my;
		JsonObject m = UkLink.type("portrait");
		m.addProperty("on", true);
		m.addProperty("n", request);
		m.addProperty("w", w);
		m.addProperty("h", h);
		m.addProperty("s", pixelsPerBlock);
		m.addProperty("y", lift);
		m.addProperty("mx", mx);
		m.addProperty("my", my);
		link.send(m);
	}

	static void tick() {
		if (asked && (System.nanoTime() - lastDraw > CLOSED_NANOS || !Control.driving())) {
			asked = false;
			showing = false;
			JsonObject m = UkLink.type("portrait");
			m.addProperty("on", false);
			UkLink.get().send(m);
			UKPassthrough.LOG.info("V1's portrait: inventory {} closed ({} pictures of V1 shown)", request, received);
		}
	}

	private static void update() {
		MemorySegment m = FrameOverlay.memory();
		if (m == null || m.get(ValueLayout.JAVA_INT_UNALIGNED, 0L) != FrameOverlay.MAGIC || m.get(ValueLayout.JAVA_INT_UNALIGNED, 4L) != FrameOverlay.VERSION
			|| m.get(ValueLayout.JAVA_INT_UNALIGNED, 12L) != FrameOverlay.SLOT_BYTES) {
			return;
		}

		long published = m.get(ValueLayout.JAVA_LONG_UNALIGNED, OFFSET);
		if (published == lastPublished) {
			return;
		}

		VarHandle.acquireFence();
		int slot = m.get(ValueLayout.JAVA_INT_UNALIGNED, OFFSET + 8L);
		if (slot < 0 || slot >= SLOTS) {
			lastPublished = published;
			return;
		}

		long header = OFFSET + 64L + 32L * slot;
		long seq = m.get(ValueLayout.JAVA_LONG_UNALIGNED, header);
		if ((seq & 1L) != 0L) {
			return;
		}

		VarHandle.acquireFence();
		int w = m.get(ValueLayout.JAVA_INT_UNALIGNED, header + 8L);
		int h = m.get(ValueLayout.JAVA_INT_UNALIGNED, header + 12L);
		int n = m.get(ValueLayout.JAVA_INT_UNALIGNED, header + 16L);
		boolean bottomUp = (m.get(ValueLayout.JAVA_INT_UNALIGNED, header + 20L) & 1) != 0;
		if (n != request || w <= 0 || h <= 0 || w > MAX || h > MAX) {
			lastPublished = published;
			return;
		}

		if (texture == null || w != width || h != height) {
			texture = new DynamicTexture(w, h, false);
			Minecraft.getInstance().getTextureManager().register(ID, texture);
			width = w;
			height = h;
		}

		long row = w * 4L;
		NativeImage dst = texture.getPixels();
if (dst != null) {
	for (int y = 0; y < h; y++) {
		long srcRow = OFFSET + 256L + slot * BYTES + (bottomUp ? h - 1 - y : y) * row;
		for (int x = 0; x < w; x++) {
			dst.setPixelRGBA(x, y, m.get(ValueLayout.JAVA_INT_UNALIGNED, srcRow + x * 4L));
		}
	}
}


		VarHandle.acquireFence();
		if (m.get(ValueLayout.JAVA_LONG_UNALIGNED, header) != seq) {
			return;
		}

		texture.upload();
		lastPublished = published;
		showing = true;
		received++;
	}
}
