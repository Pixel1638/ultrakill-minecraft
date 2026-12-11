package dev.ukmc.ukpassthrough.client;

import com.google.gson.JsonObject;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.util.FastColor;

public final class Oil {
	private static final float[] OILED = {0.58F, 0.44F, 0.22F};
	private static final Map<Integer, Float> FUEL = new ConcurrentHashMap<>();

	private Oil() {
	}

	static void onOil(final JsonObject m) {
		int id = m.get("id").getAsInt();
		float fuel = m.get("f").getAsFloat();
		if (fuel > 0.0F) {
			FUEL.put(id, fuel);
		} else {
			FUEL.remove(id);
		}
	}

	public static float amount(final int id) {
		Float fuel = FUEL.get(id);
		return fuel == null ? 0.0F : Math.min(1.0F, 0.45F + 0.55F * fuel / 5.0F);
	}

	public static int tint(final int color, final float amount) {
		return FastColor.ARGB32.color(FastColor.ARGB32.alpha(color),
			Math.round(FastColor.ARGB32.red(color) * (1.0F + (OILED[0] - 1.0F) * amount)),
			Math.round(FastColor.ARGB32.green(color) * (1.0F + (OILED[1] - 1.0F) * amount)),
			Math.round(FastColor.ARGB32.blue(color) * (1.0F + (OILED[2] - 1.0F) * amount)));
	}

	static void clear() {
		FUEL.clear();
	}

	public interface Tinted {
		float ukpassthrough$oil();

		void ukpassthrough$setOil(float amount);
	}
}
