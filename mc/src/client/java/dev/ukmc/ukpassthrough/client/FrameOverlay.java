package dev.ukmc.ukpassthrough.client;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.ukmc.ukpassthrough.UKPassthrough;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.ValueLayout;
import java.nio.ByteBuffer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import org.joml.Matrix4f;

public final class FrameOverlay {
	private static final String NAME = "Local\\UKPassthroughFrame" + (Integer.getInteger("ukpassthrough.port", 25600) == 25600 ? "" : "-" + Integer.getInteger("ukpassthrough.port", 25600));
	static final int MAGIC = 0x46504B55;
	static final int VERSION = 4;
	private static final int SLOTS = 3;
	private static final long STAIN_OFFSET = 1920L * 1080L * 4L;
	private static final long OIL_OFFSET = 1920L * 1080L * 5L;
	static final long SLOT_BYTES = 1920L * 1080L * 6L;
	private static final long HEADER_BYTES = 256L;
	static final long PORTRAIT_OFFSET = HEADER_BYTES + SLOTS * SLOT_BYTES;
	private static final ResourceLocation ID = new ResourceLocation(UKPassthrough.ID, "ultrakill_picture");
	private static final ResourceLocation STAIN_ID = new ResourceLocation(UKPassthrough.ID, "ultrakill_stains");
	private static final ResourceLocation OIL_ID = new ResourceLocation(UKPassthrough.ID, "ultrakill_oil");

	private static SharedMemory memory;
	private static boolean failed;
	private static boolean wrongVersion;
	private static DynamicTexture texture;
	private static DynamicTexture stainTexture;
	private static DynamicTexture oilTexture;
	private static ByteBuffer stainPixels;
	private static ByteBuffer oilPixels;
	private static boolean showingOil;
	private static int width;
	private static int height;
	private static long lastPublished = -1L;
	private static boolean showing;
	private static int shownFrame = -1;
	private static boolean picked;
	static volatile boolean handMask = true;
	public static volatile boolean syncCamera = true;
	private static boolean composeKeep;
	static volatile boolean keepLate = true;
	private static boolean fresh;
	private static long synced;
	private static long unsynced;
	private static double shownX, shownY, shownZ;
	private static float shownYaw, shownPitch, shownRoll, shownFov;
	private static boolean shownEye;
	private static final int EYE_STALE = 60;
	private static long eyeFrames, eyeSynced, eyeAgeSum;
	private static int eyeAgeMost;
	private static int slipFrames;
	private static float slipTurn, slipTurnMost;
	private static double slipMoved, slipMovedMost;
	private static double slipAge, slipAgeMost;
	private static long copies;
	private static long copyNanos;

	private FrameOverlay() {
	}

	static void init() {
		StainMask.init();
	}

	static boolean oilShowing() {
		return showing() && showingOil;
	}

	private static boolean showing() {
		return showing && shownEye == Control.watching();
	}

	public static V1State.Pose beforeWorld() {
		if (!Control.picture()) {
			return null;
		}

		update();
		picked = true;
		if (!showing()) {
			return null;
		}

		if (shownEye) {
			int age = Control.eyeNumber() - shownFrame;
			boolean use = syncCamera && ModSettings.get().pictureSync && age <= EYE_STALE;
			eyeFrames++;
			eyeSynced += use ? 1 : 0;
			eyeAgeSum += age;
			eyeAgeMost = Math.max(eyeAgeMost, age);
			return use
				? new V1State.Pose(shownX, shownY, shownZ, shownYaw, shownPitch, shownRoll, shownFov, shownX, shownY, shownZ, 0.0, 0.0, 0.0, shownX, shownY, shownZ, shownYaw,
					shownPitch, shownRoll, shownFrame, System.nanoTime(), null)
				: null;
		}

		V1State.Pose p = syncCamera && ModSettings.get().pictureSync ? V1State.forFrame(shownFrame) : null;
		if (p != null) {
			synced++;
		} else {
			unsynced++;
		}

		V1State.Pose used = p != null ? p : V1State.live();
		noteSlip(used);
		fresh = false;
		return p;
	}

	private static void noteSlip(final V1State.Pose used) {
		if (used == null) {
			return;
		}

		float yaw = Math.abs(net.minecraft.util.Mth.wrapDegrees(used.cyaw() - shownYaw));
		float turn = (float) Math.sqrt(yaw * yaw + (used.cpitch() - shownPitch) * (used.cpitch() - shownPitch));
		double moved = Math.sqrt((used.cx() - shownX) * (used.cx() - shownX) + (used.cy() - shownY) * (used.cy() - shownY) + (used.cz() - shownZ) * (used.cz() - shownZ));
		slipFrames++;
		slipTurn += turn;
		slipTurnMost = Math.max(slipTurnMost, turn);
		slipMoved += moved;
		slipMovedMost = Math.max(slipMovedMost, moved);
		V1State.Pose newest = V1State.live();
		double age = newest == null ? 0.0 : Math.max(0L, newest.receivedNanos() - used.receivedNanos()) / 1.0e6;
		slipAge += age;
		slipAgeMost = Math.max(slipAgeMost, age);
	}

	static String takeSlip() {
		String s = String.format(java.util.Locale.ROOT, "%d frames: turned %.2f degrees on average (most %.2f), moved %.3f blocks (most %.3f) away from the picture's camera; "
			+ "the camera used %.1f ms older than ULTRAKILL's newest on average (most %.1f)", slipFrames, slipFrames == 0 ? 0.0 : slipTurn / slipFrames, slipTurnMost,
			slipFrames == 0 ? 0.0 : slipMoved / slipFrames, slipMovedMost, slipFrames == 0 ? 0.0 : slipAge / slipFrames, slipAgeMost);
		slipFrames = 0;
		slipTurn = slipTurnMost = 0.0F;
		slipMoved = slipMovedMost = 0.0;
		slipAge = slipAgeMost = 0.0;
		return s;
	}

	public static void beforeGui() {
		if (composeKeep) {
			composeKeep = false;
			StainMask.compose();
		}
	}

	static void render(final GuiGraphics graphics, final float partialTick) {
		if (!Control.picture()) {
			picked = false;
			return;
		}

		if (!picked) {
			update();
		}

		picked = false;
		if (!showing() || texture == null) {
			return;
		}

		int guiW = graphics.guiWidth();
		int guiH = graphics.guiHeight();
		Matrix4f pose = graphics.pose().last().pose();

		RenderSystem.disableDepthTest();
		RenderSystem.depthMask(false);
		RenderSystem.enableBlend();
		RenderSystem.setShader(GameRenderer::getPositionTexShader);
		RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);

		if (showingOil && oilTexture != null) {
			RenderSystem.blendFuncSeparate(GlStateManager.SourceFactor.DST_COLOR, GlStateManager.DestFactor.ZERO, GlStateManager.SourceFactor.ZERO, GlStateManager.DestFactor.ONE);
			RenderSystem.setShaderTexture(0, OIL_ID);
			drawQuad(pose, guiW, guiH);
		}

		if (ModSettings.get().bloodStains && stainTexture != null) {
			RenderSystem.blendFuncSeparate(GlStateManager.SourceFactor.DST_COLOR, GlStateManager.DestFactor.ZERO, GlStateManager.SourceFactor.ZERO, GlStateManager.DestFactor.ONE);
			RenderSystem.setShaderTexture(0, STAIN_ID);
			drawQuad(pose, guiW, guiH);
		}

		RenderSystem.blendFuncSeparate(GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA, GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
		RenderSystem.setShaderTexture(0, ID);
		drawQuad(pose, guiW, guiH);

		RenderSystem.defaultBlendFunc();
		RenderSystem.depthMask(true);
		RenderSystem.enableDepthTest();
	}

	private static void drawQuad(final Matrix4f pose, final int w, final int h) {
		Tesselator tesselator = Tesselator.getInstance();
		BufferBuilder buffer = tesselator.getBuilder();
		buffer.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
		buffer.vertex(pose, 0.0F, h, 0.0F).uv(0.0F, 1.0F).endVertex();
		buffer.vertex(pose, w, h, 0.0F).uv(1.0F, 1.0F).endVertex();
		buffer.vertex(pose, w, 0.0F, 0.0F).uv(1.0F, 0.0F).endVertex();
		buffer.vertex(pose, 0.0F, 0.0F, 0.0F).uv(0.0F, 0.0F).endVertex();
		tesselator.end();
	}

	private static void update() {
		MemorySegment m = memory();
		if (m == null || m.get(ValueLayout.JAVA_INT_UNALIGNED, 0L) != MAGIC) {
			showing = false;
			return;
		}

		if (m.get(ValueLayout.JAVA_INT_UNALIGNED, 4L) != VERSION || m.get(ValueLayout.JAVA_LONG_UNALIGNED, 12L) != SLOT_BYTES) {
			if (!wrongVersion) {
				wrongVersion = true;
				UKPassthrough.LOG.error("ULTRAKILL's picture comes in layout version {}, this mod reads {}: install both halves from the same build", m.get(ValueLayout.JAVA_INT_UNALIGNED, 4L), VERSION);
				UkLink.chat("§cULTRAKILL's plugin and this mod are from different builds: install both again");
			}

			showing = false;
			return;
		}

		long published = m.get(ValueLayout.JAVA_LONG_UNALIGNED, 24L);
		if (published == lastPublished) {
			return;
		}

		int slot = m.get(ValueLayout.JAVA_INT_UNALIGNED, 16L);
		if (slot < 0 || slot >= SLOTS) {
			lastPublished = published;
			showing = false;
			return;
		}

		long header = 64L + 64L * slot;
		long seq = m.get(ValueLayout.JAVA_LONG_UNALIGNED, header);
		if ((seq & 1L) != 0L) {
			return;
		}

		int w = m.get(ValueLayout.JAVA_INT_UNALIGNED, header + 8L);
		int h = m.get(ValueLayout.JAVA_INT_UNALIGNED, header + 12L);
		int frame = m.get(ValueLayout.JAVA_INT_UNALIGNED, header + 16L);
		int flags = m.get(ValueLayout.JAVA_INT_UNALIGNED, header + 20L);
		double px = m.get(ValueLayout.JAVA_DOUBLE_UNALIGNED, header + 24L);
		double py = m.get(ValueLayout.JAVA_DOUBLE_UNALIGNED, header + 32L);
		double pz = m.get(ValueLayout.JAVA_DOUBLE_UNALIGNED, header + 40L);
		float pyaw = m.get(ValueLayout.JAVA_FLOAT_UNALIGNED, header + 48L);
		float ppitch = m.get(ValueLayout.JAVA_FLOAT_UNALIGNED, header + 52L);
		float proll = m.get(ValueLayout.JAVA_FLOAT_UNALIGNED, header + 56L);
		float pfov = m.get(ValueLayout.JAVA_FLOAT_UNALIGNED, header + 60L);
		boolean bottomUp = (flags & 1) != 0;
		if (w <= 0 || h <= 0 || (long) w * h * 4L > STAIN_OFFSET || (flags & 2) == 0) {
			return;
		}

		if (texture == null || w != width || h != height) {
			resize(w, h);
		}

		long start = System.nanoTime();
int row = w * 4;
long base = HEADER_BYTES + slot * SLOT_BYTES;
boolean hasOil = (flags & 4) != 0;
int ow = oilSize(w);
int oh = oilSize(h);
NativeImage img = texture.getPixels();
if (img != null) {
copyRowsToNative(m, base, img, row, h, bottomUp);
}
NativeImage stainImg = stainTexture.getPixels();
if (stainImg != null) {
copyStainToNative(m, base + STAIN_OFFSET, stainImg, w, h, bottomUp);
}
if (hasOil) {
NativeImage oilImg = oilTexture.getPixels();
if (oilImg != null) {
copyRowsToNative(m, base + OIL_OFFSET, oilImg, ow * 4, oh, bottomUp);
}
}
if (m.get(ValueLayout.JAVA_LONG_UNALIGNED, header) != seq) {
return;
}
texture.upload();
stainTexture.upload();
if (hasOil) {
oilTexture.upload();
}
showingOil = hasOil;
lastPublished = published;
showing = true;
fresh = true;
shownFrame = frame;
shownEye = (flags & 8) != 0;
shownX = px;
shownY = py;
shownZ = pz;
shownYaw = pyaw;
shownPitch = ppitch;
shownRoll = proll;
shownFov = pfov;
copies++;
copyNanos += System.nanoTime() - start;
}
private static void copyRowsToNative(final MemorySegment m, final long srcBase, final NativeImage dst, final int rowBytes, final int rows, final boolean flip) {
for (int y = 0; y < rows; y++) {
int srcY = flip ? (rows - 1 - y) : y;
long srcRow = srcBase + (long) srcY * rowBytes;
for (int x = 0; x < rowBytes / 4; x++) {
int abgr = m.get(ValueLayout.JAVA_INT_UNALIGNED, srcRow + x * 4L);
dst.setPixelRGBA(x, y, abgr);
}
}
}
private static void copyStainToNative(final MemorySegment m, final long srcBase, final NativeImage dst, final int w, final int h, final boolean flip) {
for (int y = 0; y < h; y++) {
int srcY = flip ? (h - 1 - y) : y;
long srcRow = srcBase + (long) srcY * w;
for (int x = 0; x < w; x++) {
int s = m.get(ValueLayout.JAVA_BYTE, srcRow + x) & 0xFF;
int v = 255 - s;
int rgba = (0xFF << 24) | (v << 16) | (v << 8) | 255;
dst.setPixelRGBA(x, y, rgba);
}
}
}
private static int oilSize(final int pictureSize) {
return (pictureSize + 1) / 2;
}
private static void resize(final int w, final int h) {
texture = new DynamicTexture(w, h, false);
Minecraft.getInstance().getTextureManager().register(ID, texture);
stainTexture = new DynamicTexture(w, h, false);
Minecraft.getInstance().getTextureManager().register(STAIN_ID, stainTexture);
stainPixels = ByteBuffer.allocateDirect(w * h);
oilTexture = new DynamicTexture(oilSize(w), oilSize(h), false);
Minecraft.getInstance().getTextureManager().register(OIL_ID, oilTexture);
oilPixels = ByteBuffer.allocateDirect(oilSize(w) * oilSize(h) * 4);
showingOil = false;
width = w;
height = h;
}
static String stats() {
return String.format(java.util.Locale.ROOT, "%d frames %dx%d, %.2f ms each to copy and upload; the world drawn from the picture's camera %d times, from the newest %d", copies, width,
height, copies == 0 ? 0.0 : copyNanos / 1.0e6 / copies, synced, unsynced);
}
static String takeSteveStats() {
String s = String.format(java.util.Locale.ROOT, "%d frames shown while Steve watched, %d drawn from the picture's camera; the picture %.1f of Minecraft's cameras old on average (most %d)",
eyeFrames, eyeSynced, eyeFrames == 0 ? 0.0 : (double) eyeAgeSum / eyeFrames, eyeAgeMost);
eyeFrames = eyeSynced = eyeAgeSum = 0;
eyeAgeMost = 0;
return s;
}
static int shownFrame() {
return showing() ? shownFrame : -1;
}
static MemorySegment memory() {
if (memory == null && !failed) {
try {
memory = SharedMemory.open(NAME, PORTRAIT_OFFSET + Portrait.REGION_BYTES);
} catch (Throwable e) {
failed = true;
UKPassthrough.LOG.error("no shared memory for ULTRAKILL's picture", e);
UkLink.chat("§cULTRAKILL's picture can't reach Minecraft (shared memory failed, see the log)");
}
}
return memory == null ? null : memory.segment();
}
}
