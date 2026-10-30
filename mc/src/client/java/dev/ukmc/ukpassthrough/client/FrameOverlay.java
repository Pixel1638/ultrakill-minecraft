package dev.ukmc.ukpassthrough.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.device.GpuDevice;
import com.mojang.renderpearl.api.pipeline.BlendFactor;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuSampler;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import dev.ukmc.ukpassthrough.UKPassthrough;
import dev.ukmc.ukpassthrough.client.mixin.GuiGraphicsExtractorAccessor;
import dev.ukmc.ukpassthrough.client.mixin.RenderPipelinesAccessor;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.ValueLayout;
import java.lang.invoke.VarHandle;
import java.nio.ByteBuffer;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.state.gui.BlitRenderState;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import org.joml.Matrix3x2f;

/**
 * ULTRAKILL's picture over Minecraft's frame while V1 drives (and since round 36 while Steve watches, without V1's arms and HUD:
 * {@link Control#watching}): V1's arms and weapons, shots, explosions and ULTRAKILL's HUD, and blood stains on Minecraft's blocks (multiplied into the frame, so they're lit like the block). The plugin writes each frame to the shared memory "Local\UKPassthroughFrame" (layout in
 * uk/src/SharedFrame.cs): the picture, the stains as a plane of their own, and the Firestarter's gasoline, while there is any. Things behind Minecraft's blocks are already hidden there, because ULTRAKILL has
 * invisible copies of the blocks in its depth buffer, so here the picture only goes on top, with its alpha
 * premultiplied (glows add light, solid things cover). V1's picture for the inventory comes through the same shared memory
 * ({@link Portrait}). Render thread only.
 */
public final class FrameOverlay {
	/** With another link port (two games on one PC, for testing round 34's multiplayer) the memory is that port's own. */
	private static final String NAME = "Local\\UKPassthroughFrame" + (Integer.getInteger("ukpassthrough.port", 25600) == 25600 ? "" : "-" + Integer.getInteger("ukpassthrough.port", 25600));
	static final int MAGIC = 0x46504B55;
	static final int VERSION = 4;
	private static final int SLOTS = 3;
	private static final long STAIN_OFFSET = 1920L * 1080L * 4L;
	private static final long OIL_OFFSET = 1920L * 1080L * 5L;
	static final long SLOT_BYTES = 1920L * 1080L * 6L;
	private static final long HEADER_BYTES = 256L;
	/** Where V1's portraits for the inventory start, after the frame slots ({@link Portrait}). */
	static final long PORTRAIT_OFFSET = HEADER_BYTES + SLOTS * SLOT_BYTES;
	private static final Identifier ID = Identifier.fromNamespaceAndPath(UKPassthrough.ID, "ultrakill_picture");
	/**
	 * Minecraft's premultiplied GUI pipeline with our own fragment shader (ultrakill_picture.fsh): Minecraft's drops
	 * every pixel with alpha 0, which are ULTRAKILL's glows. Sampler1 and Sampler2 are the {@link StainMask} depth
	 * copies (only the mask debug view reads them here).
	 */
	static final RenderPipeline PIPELINE = RenderPipelinesAccessor.ukpassthrough$register(maskDebug(RenderPipeline.builder(RenderPipelinesAccessor.ukpassthrough$guiTexturedSnippet()))
		.withLocation(Identifier.fromNamespaceAndPath(UKPassthrough.ID, "pipeline/ultrakill_picture"))
		.withFragmentShader(Identifier.fromNamespaceAndPath(UKPassthrough.ID, "core/ultrakill_picture"))
		.withBindGroupLayout(BindGroupLayouts.SAMPLER1)
		.withBindGroupLayout(BindGroupLayouts.SAMPLER2)
		.withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT_PREMULTIPLIED_ALPHA))
		.build());
	/**
	 * The picture while Steve watches (round 37, the user: "enemies were showing through steves hand"): as {@link #PIPELINE}, left out where
	 * Minecraft drew Steve's hand this frame (Sampler1, StainMask.heldView: the hand is drawn after the world, against a depth of its own,
	 * so ULTRAKILL has nothing of it, and the picture went over it).
	 */
	static final RenderPipeline PIPELINE_HAND = RenderPipelinesAccessor.ukpassthrough$register(RenderPipeline.builder(RenderPipelinesAccessor.ukpassthrough$guiTexturedSnippet())
		.withLocation(Identifier.fromNamespaceAndPath(UKPassthrough.ID, "pipeline/ultrakill_picture_hand"))
		.withFragmentShader(Identifier.fromNamespaceAndPath(UKPassthrough.ID, "core/ultrakill_picture"))
		.withShaderDefine("HAND_MASK")
		.withBindGroupLayout(BindGroupLayouts.SAMPLER1)
		.withBindGroupLayout(BindGroupLayouts.SAMPLER2)
		.withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT_PREMULTIPLIED_ALPHA))
		.build());
	/**
	 * The stain plane, multiplied into Minecraft's frame (colour = frame x shader output, alpha kept), so the blood
	 * darkens whatever block it lies on with that block's own lighting: dark at night, red on stone, darker red on
	 * netherrack. Sampler1 says how much of it each pixel takes ({@link StainMask#compose}: none on mobs, some on grass).
	 */
	private static final RenderPipeline STAINS = RenderPipelinesAccessor.ukpassthrough$register(RenderPipeline.builder(RenderPipelinesAccessor.ukpassthrough$guiTexturedSnippet())
		.withLocation(Identifier.fromNamespaceAndPath(UKPassthrough.ID, "pipeline/ultrakill_stains"))
		.withFragmentShader(Identifier.fromNamespaceAndPath(UKPassthrough.ID, "core/ultrakill_picture"))
		.withShaderDefine("STAIN_PASS")
		.withBindGroupLayout(BindGroupLayouts.SAMPLER1)
		.withBindGroupLayout(BindGroupLayouts.SAMPLER2)
		.withColorTargetState(new ColorTargetState(new BlendFunction(BlendFactor.DST_COLOR, BlendFactor.ZERO, BlendFactor.ZERO, BlendFactor.ONE)))
		.build());
	/**
	 * The gasoline plane, multiplied in the same way: ULTRAKILL's own colour for it (nearly black, with a blue and purple
	 * edge), over Minecraft's lit blocks. Half the picture's size, filtered smoothly.
	 */
	private static final RenderPipeline OIL = RenderPipelinesAccessor.ukpassthrough$register(RenderPipeline.builder(RenderPipelinesAccessor.ukpassthrough$guiTexturedSnippet())
		.withLocation(Identifier.fromNamespaceAndPath(UKPassthrough.ID, "pipeline/ultrakill_gasoline"))
		.withFragmentShader(Identifier.fromNamespaceAndPath(UKPassthrough.ID, "core/ultrakill_picture"))
		.withShaderDefine("OIL_PASS")
		.withBindGroupLayout(BindGroupLayouts.SAMPLER1)
		.withBindGroupLayout(BindGroupLayouts.SAMPLER2)
		.withColorTargetState(new ColorTargetState(new BlendFunction(BlendFactor.DST_COLOR, BlendFactor.ZERO, BlendFactor.ZERO, BlendFactor.ONE)))
		.build());

	private static SharedMemory memory;
	private static boolean failed;
	private static boolean wrongVersion;
	private static DynamicTexture texture;
	/** The stain plane: one byte a pixel, the picture's size. */
	private static GpuTexture stains;
	private static GpuTextureView stainsView;
	/** The stain plane on its way to {@link #stains}, rows turned top-down. */
	private static ByteBuffer stainPixels;
	/** The gasoline plane: RGBA, half the picture's size (rounded up). */
	private static GpuTexture oil;
	private static GpuTextureView oilView;
	private static ByteBuffer oilPixels;
	/** The newest frame had gasoline. */
	private static boolean showingOil;
	private static int width;
	private static int height;
	private static long lastPublished = -1L;
	/** The texture holds a frame worth showing. */
	private static boolean showing;
	/** ULTRAKILL's frame number (Time.frameCount) of the picture in the texture, -1 if none. */
	private static int shownFrame = -1;
	/** This Minecraft frame's picture was already picked, before the camera was set ({@link #beforeWorld}). */
	private static boolean picked;
	/** Development (demo 54's before-and-after): false draws the picture over Steve's hand, as before round 37. */
	static volatile boolean handMask = true;
	/** Development (demo 48's before-and-after): false is the old way, the world drawn from ULTRAKILL's newest camera. */
	public static volatile boolean syncCamera = true;
	/** The stain mask is to be worked out before the GUI is drawn ({@link #beforeGui}). */
	private static boolean composeKeep;
	/** Development (demo 49's before-and-after): false works the stain mask out as the GUI is gathered, from the frame before's depth. */
	static volatile boolean keepLate = true;
	/** A new picture was copied this Minecraft frame (for {@link StainProbe}). */
	private static boolean fresh;
	/** How many frames the camera came from the shown picture's pose, and how many it couldn't (no pose kept for it). */
	private static long synced;
	private static long unsynced;
	/** The shown picture's camera (Minecraft coordinates and degrees, as its slot says), for {@link #noteSlip} and Steve's view. */
	private static double shownX, shownY, shownZ;
	private static float shownYaw, shownPitch, shownRoll, shownFov;
	/**
	 * The shown picture was drawn from Minecraft's own camera while Steve watches (round 36, its slot's flag 8; its frame number is then the
	 * camera's from {@link Control#sendEye}), not from V1's.
	 */
	private static boolean shownEye;
	/** A picture from a camera sent this many cameras before the newest is too old to draw the world from. */
	private static final int EYE_STALE = 60;
	/** Development: frames shown while Steve watched, how many were drawn from the picture's camera, and how many cameras old the pictures were. */
	private static long eyeFrames, eyeSynced, eyeAgeSum;
	private static int eyeAgeMost;
	private static int slipFrames;
	private static float slipTurn, slipTurnMost;
	private static double slipMoved, slipMovedMost;
	/** How much older the camera used was than ULTRAKILL's newest (ms): what drawing from the picture's camera adds. */
	private static double slipAge, slipAgeMost;
	private static long copies;
	private static long copyNanos;

	private FrameOverlay() {
	}

	/** Development: with UKPASSTHROUGH_MASK_DEBUG=1 the picture shows the stain mask instead (see ultrakill_picture.fsh). */
	private static RenderPipeline.Builder maskDebug(final RenderPipeline.Builder builder) {
		return "1".equals(System.getenv("UKPASSTHROUGH_MASK_DEBUG")) ? builder.withShaderDefine("MASK_DEBUG") : builder;
	}

	/** At start-up, so the pipeline is registered before the shaders load (and gets compiled with Minecraft's). */
	static void init() {
		UKPassthrough.LOG.debug("ULTRAKILL picture pipelines: {}, {}, {}, {}", PIPELINE.getLocation(), PIPELINE_HAND.getLocation(), STAINS.getLocation(), OIL.getLocation());
		StainMask.init();
	}

	/** ULTRAKILL's gasoline is in the newest picture (its plane is drawn). */
	static boolean oilShowing() {
		return showing() && showingOil;
	}

	/**
	 * The texture holds a picture to show now: one drawn from V1's camera while V1 drives, or from Minecraft's while Steve watches (round 36:
	 * the last of the other kind stays in the shared memory for a moment after F7).
	 */
	private static boolean showing() {
		return showing && shownEye == Control.watching();
	}

	/**
	 * CameraMixin, as Minecraft sets its camera for the frame (before it draws the world): the newest picture is taken now, and the
	 * camera is the one it was drawn from (round 35), so the world and the picture over it come from the same place. Until round 35
	 * the world was drawn from ULTRAKILL's newest camera and the picture was a few of ULTRAKILL's frames older: at a low frame rate
	 * there, blood stains and ULTRAKILL's enemies slid over Minecraft's world while V1 turned or moved. Null: draw from the newest.
	 */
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
			// Steve watches (round 36): the picture was drawn from a camera this Minecraft sent (Control.sendEye), which its slot carries
			// back; the world is drawn from it too, unless it's from too long ago (ULTRAKILL stalled)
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
		if (fresh && used != null && StainProbe.active()) {
			StainProbe.measure(used, shownFrame, stainPixels, MemorySegment.ofAddress(texture.getPixels().getPointer()).reinterpret((long) width * height * 4L).asByteBuffer(), width, height);
		}

		fresh = false;
		return p;
	}

	/** Development: how far the camera the world is drawn from is off the one the shown picture was drawn from (degrees, blocks). */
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

	/** Development: the camera's slip off the picture since the last call (mean and most, degrees and blocks), and starts again. */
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

	/** GameRendererMixin, after the world (and the item V1 holds) is drawn and before the GUI is: the stain mask from this frame's depth. */
	public static void beforeGui() {
		if (composeKeep) {
			composeKeep = false;
			StainMask.compose();
		}
	}

	/** A HUD element, drawn just above Minecraft's own screen overlays (vignette, pumpkin, portal). */
	static void extract(final GuiGraphicsExtractor graphics, final DeltaTracker delta) {
		if (!Control.picture()) {
			picked = false;
			return;
		}

		// the picture the world's camera was set for (a newer one now would sit on the world drawn from an older camera)
		if (!picked) {
			update();
		}

		picked = false;
		if (showing()) {
			GpuSampler nearest = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST);
			GpuTextureView terrain = StainMask.terrainView();
			GpuTextureView scene = StainMask.sceneView();
			boolean blood = ModSettings.get().bloodStains;
			if (showingOil || blood) {
				// how much of them each pixel takes (none on mobs, some on grass near the ground), from this frame's depth: in 26.3 the GUI
				// is gathered before the world is drawn, so it's worked out once the world is (beforeGui), and before round 35 it was done
				// here, from the frame before's depth: blood went by where mobs and plants had been
				if (keepLate) {
					composeKeep = true;
				} else {
					StainMask.compose();
				}
			}

			GpuTextureView keep = StainMask.keepView();
			// the stains first, then the picture over them (V1's gun in front of a stain covers it). No scissor: the whole
			// screen, as the HUD has. A full-screen element goes on a layer above the one before it, so they draw in this order.
			// Gasoline and blood both multiply, so between those two the order doesn't matter.
			if (showingOil) {
				blit(graphics, OIL, new TextureSetup(oilView, keep, scene, RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR), nearest, nearest));
			}

			if (blood) {
				blit(graphics, STAINS, new TextureSetup(stainsView, keep, scene, nearest, nearest, nearest));
			}

			if (Control.watching() && handMask) {
				blit(graphics, PIPELINE_HAND, new TextureSetup(texture.getTextureView(), StainMask.heldView(), scene, texture.getSampler(), nearest, nearest));
			} else {
				blit(graphics, PIPELINE, new TextureSetup(texture.getTextureView(), terrain, scene, texture.getSampler(), nearest, nearest));
			}
		}
	}

	private static void blit(final GuiGraphicsExtractor graphics, final RenderPipeline pipeline, final TextureSetup textures) {
		((GuiGraphicsExtractorAccessor) graphics).ukpassthrough$guiRenderState().addGuiElement(new BlitRenderState(pipeline, textures, new Matrix3x2f(graphics.pose()), 0, 0,
			graphics.guiWidth(), graphics.guiHeight(), 0.0F, 1.0F, 0.0F, 1.0F, -1, null));
	}

	/** Copies the newest frame into the textures, if there is a new one. */
	private static void update() {
		MemorySegment m = memory();
		if (m == null || m.get(ValueLayout.JAVA_INT_UNALIGNED, 0L) != MAGIC) {
			showing = false;
			return;
		}

		if (m.get(ValueLayout.JAVA_INT_UNALIGNED, 4L) != VERSION || m.get(ValueLayout.JAVA_INT_UNALIGNED, 12L) != SLOT_BYTES) {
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

		VarHandle.acquireFence();
		int slot = m.get(ValueLayout.JAVA_INT_UNALIGNED, 16L);
		if (slot < 0 || slot >= SLOTS) {
			// ULTRAKILL stopped sending (V1 mode off there, or it's loading)
			lastPublished = published;
			showing = false;
			return;
		}

		long header = 64L + 64L * slot;
		long seq = m.get(ValueLayout.JAVA_LONG_UNALIGNED, header);
		if ((seq & 1L) != 0L) {
			return;
		}

		VarHandle.acquireFence();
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
		if (w <= 0 || h <= 0 || (long)w * h * 4L > STAIN_OFFSET || (flags & 2) == 0) {
			return;
		}

		if (texture == null || w != width || h != height) {
			resize(w, h);
		}

		long start = System.nanoTime();
		long row = w * 4L;
		long base = HEADER_BYTES + slot * SLOT_BYTES;
		boolean hasOil = (flags & 4) != 0;
		int ow = oilSize(w);
		int oh = oilSize(h);
		copyRows(m.asSlice(base, row * h), MemorySegment.ofAddress(texture.getPixels().getPointer()).reinterpret(row * h), row, h, bottomUp);
		copyRows(m.asSlice(base + STAIN_OFFSET, (long)w * h), MemorySegment.ofBuffer(stainPixels), w, h, bottomUp);
		if (hasOil) {
			copyRows(m.asSlice(base + OIL_OFFSET, ow * 4L * oh), MemorySegment.ofBuffer(oilPixels), ow * 4L, oh, bottomUp);
		}

		VarHandle.acquireFence();
		if (m.get(ValueLayout.JAVA_LONG_UNALIGNED, header) != seq) {
			// overwritten while copying: the next frame comes in a moment
			return;
		}

		texture.upload();
		RenderSystem.getDevice().createCommandEncoder().writeToTexture(stains, stainPixels, 0, 0, 0, 0, w, h);
		if (hasOil) {
			RenderSystem.getDevice().createCommandEncoder().writeToTexture(oil, oilPixels, 0, 0, 0, 0, ow, oh);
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

	private static void copyRows(final MemorySegment from, final MemorySegment to, final long row, final int rows, final boolean flip) {
		if (flip) {
			for (int y = 0; y < rows; y++) {
				MemorySegment.copy(from, (rows - 1 - y) * row, to, y * row, row);
			}
		} else {
			MemorySegment.copy(from, 0L, to, 0L, row * rows);
		}
	}

	/** The gasoline plane's width or height for a picture's (SharedFrame.OilSize). */
	private static int oilSize(final int pictureSize) {
		return (pictureSize + 1) / 2;
	}

	/** The picture's, the stains' and the gasoline's textures at a new size. */
	private static void resize(final int w, final int h) {
		texture = new DynamicTexture(() -> "ULTRAKILL picture", w, h, false);
		// replaces (and closes) the previous size's texture
		Minecraft.getInstance().getTextureManager().register(ID, texture);
		if (stains != null) {
			stainsView.close();
			stains.close();
		}

		GpuDevice device = RenderSystem.getDevice();
		stains = device.createTexture(() -> "ULTRAKILL stains", GpuTexture.USAGE_COPY_DST | GpuTexture.USAGE_TEXTURE_BINDING, GpuFormat.R8_UNORM, w, h, 1, 1);
		stainsView = device.createTextureView(stains);
		stainPixels = ByteBuffer.allocateDirect(w * h);
		if (oil != null) {
			oilView.close();
			oil.close();
		}

		oil = device.createTexture(() -> "ULTRAKILL gasoline", GpuTexture.USAGE_COPY_DST | GpuTexture.USAGE_TEXTURE_BINDING, GpuFormat.RGBA8_UNORM, oilSize(w), oilSize(h), 1, 1);
		oilView = device.createTextureView(oil);
		oilPixels = ByteBuffer.allocateDirect(oilSize(w) * oilSize(h) * 4);
		showingOil = false;
		width = w;
		height = h;
	}

	/** How many frames were taken over and what that cost per frame on the render thread, for the dev demo's log. */
	static String stats() {
		return String.format(java.util.Locale.ROOT, "%d frames %dx%d, %.2f ms each to copy and upload; the world drawn from the picture's camera %d times, from the newest %d", copies, width,
			height, copies == 0 ? 0.0 : copyNanos / 1.0e6 / copies, synced, unsynced);
	}

	/** Development (demo 52): Steve's view since the last call, and starts again. */
	static String takeSteveStats() {
		String s = String.format(java.util.Locale.ROOT, "%d frames shown while Steve watched, %d drawn from the picture's camera; the picture %.1f of Minecraft's cameras old on average (most %d)",
			eyeFrames, eyeSynced, eyeFrames == 0 ? 0.0 : (double) eyeAgeSum / eyeFrames, eyeAgeMost);
		eyeFrames = eyeSynced = eyeAgeSum = 0;
		eyeAgeMost = 0;
		return s;
	}

	/** ULTRAKILL's frame number of the picture shown now (while Steve watches, its camera's number), or -1. */
	static int shownFrame() {
		return showing() ? shownFrame : -1;
	}

	/** The shared memory, opened the first time it's asked for, or null if it can't be. */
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

		return memory == null ? null : memory.segment;
	}
}
