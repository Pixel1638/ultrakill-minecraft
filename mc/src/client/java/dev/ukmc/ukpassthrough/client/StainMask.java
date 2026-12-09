package dev.ukmc.ukpassthrough.client;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import dev.ukmc.ukpassthrough.UKPassthrough;
import net.minecraft.client.Minecraft;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

public final class StainMask {
	private static int terrainDepthTex;
	private static int cutoutDepthTex;
	private static int sceneDepthTex;
	private static int heldDepthTex;
	private static int copyFbo;
	private static int curWidth;
	private static int curHeight;
	private static boolean terrainDrawn;
	private static boolean groundOnly = true;

	private StainMask() {
	}

	static void init() {
		UKPassthrough.LOG.debug("stain mask initialized (1.20.1 GL depth mode)");
	}

	public static boolean groundOnly() {
		return groundOnly;
	}

	static void groundOnly(final boolean on) {
		groundOnly = on;
		UKPassthrough.LOG.info("stain mask: the depth copy {}", on ? "without grass, flowers and other cut-out blocks" : "with the cut-out blocks (before round 29c)");
	}

	public static boolean active() {
		return Control.picture() && (ModSettings.get().bloodStains || FrameOverlay.oilShowing());
	}

	public static void beginFrame() {
		terrainDrawn = false;
	}

	public static void terrainDrawn(final RenderTarget main) {
		ensureTextures(main.width, main.height);
		copyDepth(main, terrainDepthTex);
		terrainDrawn = true;
	}

	public static void cutoutDrawn(final RenderTarget main) {
		ensureTextures(main.width, main.height);
		copyDepth(main, cutoutDepthTex);
	}

	static void compose() {
	}

	public static boolean takeTerrainDrawn() {
		boolean drawn = terrainDrawn;
		terrainDrawn = false;
		return drawn;
	}

	public static void sceneDrawn(final RenderTarget main) {
		if (active()) {
			ensureTextures(main.width, main.height);
			copyDepth(main, sceneDepthTex);
		}
	}

	public static void heldItemDrawn(final int depthTextureId) {
		if (!Control.picture()) {
			return;
		}
		RenderTarget main = Minecraft.getInstance().getMainRenderTarget();
		ensureTextures(main.width, main.height);
		copyTextureDepth(depthTextureId, heldDepthTex, main.width, main.height);
	}

	static int terrainTex() {
		return terrainDepthTex;
	}

	static int heldTex() {
		return heldDepthTex;
	}

	static int sceneTex() {
		return sceneDepthTex;
	}

	private static void copyDepth(final RenderTarget from, final int toTex) {
		if (from == null || toTex == 0) {
			return;
		}
		GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, from.frameBufferId);
		GL11.glBindTexture(GL11.GL_TEXTURE_2D, toTex);
		GL11.glCopyTexSubImage2D(GL11.GL_TEXTURE_2D, 0, 0, 0, 0, 0, from.width, from.height);
		GL11.glBindTexture(GL11.GL_TEXTURE_2D, 0);
		GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, 0);
	}

	private static void copyTextureDepth(final int fromTex, final int toTex, final int w, final int h) {
		if (fromTex == 0 || toTex == 0) {
			return;
		}
		if (copyFbo == 0) {
			copyFbo = GL30.glGenFramebuffers();
		}
		GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, copyFbo);
		GL30.glFramebufferTexture2D(GL30.GL_READ_FRAMEBUFFER, GL30.GL_DEPTH_ATTACHMENT, GL11.GL_TEXTURE_2D, fromTex, 0);
		GL11.glBindTexture(GL11.GL_TEXTURE_2D, toTex);
		GL11.glCopyTexSubImage2D(GL11.GL_TEXTURE_2D, 0, 0, 0, 0, 0, w, h);
		GL11.glBindTexture(GL11.GL_TEXTURE_2D, 0);
		GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, 0);
	}

	private static void ensureTextures(final int w, final int h) {
		if (w <= 0 || h <= 0) {
			return;
		}
		if (terrainDepthTex != 0 && curWidth == w && curHeight == h) {
			return;
		}
		deleteTex(terrainDepthTex);
		deleteTex(cutoutDepthTex);
		deleteTex(sceneDepthTex);
		deleteTex(heldDepthTex);

		terrainDepthTex = createDepthTex(w, h);
		cutoutDepthTex = createDepthTex(w, h);
		sceneDepthTex = createDepthTex(w, h);
		heldDepthTex = createDepthTex(w, h);
		curWidth = w;
		curHeight = h;
	}

	private static int createDepthTex(final int w, final int h) {
		int tex = GL11.glGenTextures();
		GL11.glBindTexture(GL11.GL_TEXTURE_2D, tex);
		GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL30.GL_DEPTH_COMPONENT24, w, h, 0, GL11.GL_DEPTH_COMPONENT, GL11.GL_FLOAT, 0L);
		GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST);
		GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);
		GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL30.GL_CLAMP_TO_EDGE);
		GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL30.GL_CLAMP_TO_EDGE);
		GL11.glBindTexture(GL11.GL_TEXTURE_2D, 0);
		return tex;
	}

	private static void deleteTex(final int tex) {
		if (tex != 0) {
			GL11.glDeleteTextures(tex);
		}
	}
}
