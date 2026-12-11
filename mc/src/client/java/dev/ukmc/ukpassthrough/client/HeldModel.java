package dev.ukmc.ukpassthrough.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.ukmc.ukpassthrough.client.mixin.SpriteContentsAccessor;
import java.util.ArrayList;
import java.util.Base64;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.ItemTransform;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix4f;
import org.joml.Vector3f;

final class HeldModel {
	private HeldModel() {
	}

	static BakedModel resolve(final Minecraft minecraft, final ItemStack stack) {
		return minecraft.getItemRenderer().getModel(stack, minecraft.level, minecraft.player, 0);
	}

	static boolean isBlock(final BakedModel model) {
		return model != null && !model.isCustomRenderer() && model.isGui3d();
	}

	static JsonObject write(final BakedModel model, final ItemStack stack) {
		List<TextureAtlasSprite> sprites = new ArrayList<>();
		Map<TextureAtlasSprite, Integer> index = new IdentityHashMap<>();
		JsonArray quads = new JsonArray();
		RandomSource random = RandomSource.create(42L);

		PoseStack poseStack = new PoseStack();
		ItemTransform transform = model.getTransforms().getTransform(ItemDisplayContext.FIRST_PERSON_LEFT_HAND);
		transform.apply(true, poseStack);
		Matrix4f matrix = poseStack.last().pose();

		List<BakedQuad> allQuads = new ArrayList<>();
		for (Direction dir : Direction.values()) {
			random.setSeed(42L);
			allQuads.addAll(model.getQuads(null, dir, random));
		}
		random.setSeed(42L);
		allQuads.addAll(model.getQuads(null, null, random));

		for (BakedQuad quad : allQuads) {
			TextureAtlasSprite sprite = quad.getSprite();
			int tex = index.computeIfAbsent(sprite, s -> {
				sprites.add(s);
				return sprites.size() - 1;
			});
			int tint = quad.isTinted() ? Minecraft.getInstance().getBlockColors().getColor(net.minecraft.world.level.block.Block.byItem(stack.getItem()).defaultBlockState(), null, null, quad.getTintIndex()) : -1;
			JsonArray a = new JsonArray();
			a.add(tex);
			a.add(quad.getDirection().ordinal());
			a.add(tint);

			int[] verts = quad.getVertices();
			int step = verts.length / 4;
			Vector3f p = new Vector3f();
			for (int v = 0; v < 4; v++) {
				int off = v * step;
				float vx = Float.intBitsToFloat(verts[off]);
				float vy = Float.intBitsToFloat(verts[off + 1]);
				float vz = Float.intBitsToFloat(verts[off + 2]);
				float vu = Float.intBitsToFloat(verts[off + 4]);
				float vv = Float.intBitsToFloat(verts[off + 5]);
				matrix.transformPosition(p.set(vx, vy, vz));
				addVertex(a, p.x, p.y, p.z, local(vu, sprite.getU0(), sprite.getU1()), local(vv, sprite.getV0(), sprite.getV1()));
			}

			quads.add(a);
		}

		if (quads.isEmpty()) {
			TextureAtlasSprite particle = model.getParticleIcon();
			if (particle != null) {
				sprites.add(particle);
				cube(quads);
			}
		}

		JsonArray textures = new JsonArray();
		for (TextureAtlasSprite sprite : sprites) {
			textures.add(texture(sprite.contents()));
		}

		JsonObject m = new JsonObject();
		m.add("tex", textures);
		m.add("q", quads);
		return m;
	}

	private static float local(final float atlas, final float from, final float to) {
		return to == from ? 0.0F : (atlas - from) / (to - from);
	}

	private static void addVertex(final JsonArray a, final float x, final float y, final float z, final float u, final float v) {
		for (float f : new float[] {x, y, z, u, v}) {
			a.add(Math.round(f * 10000.0F) / 10000.0F);
		}
	}

	private static void cube(final JsonArray quads) {
		float[][][] faces = {
			{{0, 0, 1}, {0, 0, 0}, {1, 0, 0}, {1, 0, 1}},
			{{0, 1, 0}, {0, 1, 1}, {1, 1, 1}, {1, 1, 0}},
			{{1, 1, 0}, {1, 0, 0}, {0, 0, 0}, {0, 1, 0}},
			{{0, 1, 1}, {0, 0, 1}, {1, 0, 1}, {1, 1, 1}},
			{{0, 1, 0}, {0, 0, 0}, {0, 0, 1}, {0, 1, 1}},
			{{1, 1, 1}, {1, 0, 1}, {1, 0, 0}, {1, 1, 0}},
		};
		float[][] uvs = {{0, 0}, {0, 1}, {1, 1}, {1, 0}};
		for (Direction d : Direction.values()) {
			JsonArray a = new JsonArray();
			a.add(0);
			a.add(d.ordinal());
			a.add(-1);
			for (int v = 0; v < 4; v++) {
				float[] p = faces[d.ordinal()][v];
				addVertex(a, p[0], p[1], p[2], uvs[v][0], uvs[v][1]);
			}

			quads.add(a);
		}
	}

	private static JsonObject texture(final SpriteContents contents) {
		NativeImage image = ((SpriteContentsAccessor) contents).ukpassthrough$originalImage();
		int w = Math.min(contents.width(), image.getWidth());
		int h = Math.min(contents.height(), image.getHeight());
		byte[] px = new byte[w * h * 4];
		for (int y = 0; y < h; y++) {
			for (int x = 0; x < w; x++) {
				int argb = image.getPixelRGBA(x, y);
				int i = (y * w + x) * 4;
				px[i] = (byte) (argb & 0xFF);
				px[i + 1] = (byte) ((argb >> 8) & 0xFF);
				px[i + 2] = (byte) ((argb >> 16) & 0xFF);
				px[i + 3] = (byte) ((argb >>> 24) & 0xFF);
			}
		}

		JsonObject t = new JsonObject();
		t.addProperty("n", contents.name().toString());
		t.addProperty("w", w);
		t.addProperty("h", h);
		t.addProperty("px", Base64.getEncoder().encodeToString(px));
		return t;
	}
}
