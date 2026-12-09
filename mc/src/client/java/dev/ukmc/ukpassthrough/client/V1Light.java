package dev.ukmc.ukpassthrough.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.level.LightLayer;
import org.joml.Vector3f;

final class V1Light {
	private static final float STEP = 1.0F / 255.0F;
	private static final Vector3f sent = new Vector3f(-1.0F);
	private static int quietTicks;

	private V1Light() {
	}

	static void tick(final Minecraft minecraft) {
		V1State.Pose p = V1State.live();
		boolean watching = Control.watching() && minecraft.player != null;
		if (((!Control.driving() || p == null) && !watching) || minecraft.level == null) {
			sent.set(-1.0F);
			return;
		}

		BlockPos at = watching ? BlockPos.containing(minecraft.player.getEyePosition()) : BlockPos.containing(p.x(), p.y(), p.z());
		int block = Math.max(minecraft.level.getBrightness(LightLayer.BLOCK, at), minecraft.level.getBrightness(LightLayer.BLOCK, at.above()));
		int sky = Math.max(minecraft.level.getBrightness(LightLayer.SKY, at), minecraft.level.getBrightness(LightLayer.SKY, at.above()));
		Vector3f c = color(minecraft, block, sky);
		quietTicks++;
		if (Math.abs(c.x - sent.x) < STEP && Math.abs(c.y - sent.y) < STEP && Math.abs(c.z - sent.z) < STEP && quietTicks < 20) {
			return;
		}

		sent.set(c);
		quietTicks = 0;
		JsonObject m = UkLink.type("light");
		JsonArray rgb = new JsonArray();
		rgb.add(Math.round(c.x * 1000.0F) / 1000.0F);
		rgb.add(Math.round(c.y * 1000.0F) / 1000.0F);
		rgb.add(Math.round(c.z * 1000.0F) / 1000.0F);
		m.add("c", rgb);
		m.addProperty("block", block);
		m.addProperty("sky", sky);
		UkLink.get().send(m);
	}

	static void onLightAt(final JsonObject m) {
		JsonArray p = m.getAsJsonArray("p");
		Minecraft minecraft = Minecraft.getInstance();
		if (p == null) {
			return;
		}

		minecraft.execute(() -> {
			if (minecraft.level == null) {
				return;
			}

			JsonArray c = new JsonArray();
			for (int i = 0; i + 3 < p.size(); i += 4) {
				BlockPos at = BlockPos.containing(p.get(i + 1).getAsDouble(), p.get(i + 2).getAsDouble(), p.get(i + 3).getAsDouble());
				int block = 0;
				int sky = 0;
				for (BlockPos b : new BlockPos[] {at, at.above(), at.below()}) {
					block = Math.max(block, minecraft.level.getBrightness(LightLayer.BLOCK, b));
					sky = Math.max(sky, minecraft.level.getBrightness(LightLayer.SKY, b));
				}

				Vector3f col = color(minecraft, block, sky);
				c.add(p.get(i));
				c.add(Math.round(col.x * 1000.0F) / 1000.0F);
				c.add(Math.round(col.y * 1000.0F) / 1000.0F);
				c.add(Math.round(col.z * 1000.0F) / 1000.0F);
			}

			JsonObject reply = UkLink.type("lightat");
			reply.add("c", c);
			UkLink.get().send(reply);
		});
	}

	static Vector3f color(final Minecraft minecraft, final int blockLight, final int skyLight) {
		ClientLevel level = minecraft.level;
		if (level == null) {
			return new Vector3f(1.0F, 1.0F, 1.0F);
		}

		float skyDarken = level.getSkyDarken(1.0F);
		float blockLevel = blockLight / 15.0F;
		float skyLevel = (skyLight / 15.0F) * skyDarken;
		float blockBrightness = brightness(blockLevel);
		float skyBrightness = brightness(skyLevel);

		float r = 0.05F + skyBrightness * 0.95F + blockBrightness * 1.0F;
		float g = 0.05F + skyBrightness * 0.95F + blockBrightness * 0.85F;
		float b = 0.08F + skyBrightness * 1.0F + blockBrightness * 0.65F;

		if (minecraft.player != null && minecraft.player.hasEffect(MobEffects.NIGHT_VISION)) {
			r = Math.max(r, 0.85F);
			g = Math.max(g, 0.85F);
			b = Math.max(b, 0.85F);
		}

		float gamma = minecraft.options.gamma().get().floatValue();
		r = clamp(r + gamma * 0.15F);
		g = clamp(g + gamma * 0.15F);
		b = clamp(b + gamma * 0.15F);
		return new Vector3f(r, g, b);
	}

	private static float brightness(final float level) {
		return level / (4.0F - 3.0F * level);
	}

	private static float clamp(final float v) {
		return Math.max(0.0F, Math.min(1.0F, v));
	}
}
