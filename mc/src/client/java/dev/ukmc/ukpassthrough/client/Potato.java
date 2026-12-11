package dev.ukmc.ukpassthrough.client;

import com.google.gson.JsonElement;
import com.mojang.serialization.JsonOps;
import dev.ukmc.ukpassthrough.UKPassthrough;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;
import java.util.function.UnaryOperator;
import net.minecraft.client.CloudStatus;
import net.minecraft.client.GraphicsStatus;
import net.minecraft.client.Minecraft;
import net.minecraft.client.OptionInstance;
import net.minecraft.client.Options;
import net.minecraft.client.ParticleStatus;

final class Potato {
	static final int OFF = 0;
	static final int LIGHT = 1;
	static final int SUPER = 2;

	private record Option<T>(String name, Function<Options, OptionInstance<T>> option, UnaryOperator<T> light, UnaryOperator<T> full) {
	}

	private static final List<Option<?>> OPTIONS = List.of(
		new Option<>("renderDistance", Options::renderDistance, v -> Math.min(v, 10), v -> Math.min(v, 6)),
		new Option<>("simulationDistance", Options::simulationDistance, v -> Math.min(v, 8), v -> Math.min(v, 5)),
		new Option<>("entityDistanceScaling", Options::entityDistanceScaling, v -> Math.min(v, 1.0), v -> Math.min(v, 0.75)),
		new Option<>("cloudStatus", Options::cloudStatus, v -> v == CloudStatus.FANCY ? CloudStatus.FAST : v, v -> CloudStatus.OFF),
		new Option<>("particles", Options::particles, v -> v == ParticleStatus.ALL ? ParticleStatus.DECREASED : v, v -> ParticleStatus.MINIMAL),
		new Option<>("entityShadows", Options::entityShadows, v -> false, v -> false),
		new Option<>("biomeBlendRadius", Options::biomeBlendRadius, v -> Math.min(v, 1), v -> 0),
		new Option<>("ambientOcclusion", Options::ambientOcclusion, v -> v, v -> false)
	);

	private static final String PRESET = "graphicsMode";

	private Potato() {
	}

	static String name(final int level) {
		return level == SUPER ? "super" : level == LIGHT ? "on" : "off";
	}

	static String describe(final Options options) {
		StringBuilder sb = new StringBuilder();
		for (Option<?> o : OPTIONS) {
			sb.append(o.name()).append('=').append(encode(o.option().apply(options))).append(' ');
		}

		return sb.append(PRESET).append('=').append(encode(options.graphicsMode())).toString();
	}

	static void change(final ModSettings.Values values, final int level) {
		Options options = Minecraft.getInstance().options;
		int restored = restore(options, values);
		int lowered = 0;
		if (level != OFF) {
			JsonElement preset = encode(options.graphicsMode());
			for (Option<?> o : OPTIONS) {
				lowered += lower(options, o, level, values);
			}

			if (level == SUPER && options.graphicsMode().get() == GraphicsStatus.FABULOUS) {
				options.graphicsMode().set(GraphicsStatus.FAST);
				lowered++;
			} else if (level == LIGHT && options.graphicsMode().get() == GraphicsStatus.FABULOUS) {
				options.graphicsMode().set(GraphicsStatus.FANCY);
				lowered++;
			}

			if (lowered > 0) {
				values.potatoBefore.put(PRESET, preset);
				values.potatoSet.put(PRESET, encode(options.graphicsMode()));
			}
		}

		options.save();
		UKPassthrough.LOG.info("potato mode {}: {} of Minecraft's options put back, {} lowered", name(level), restored, lowered);
	}

	private static <T> int lower(final Options options, final Option<T> o, final int level, final ModSettings.Values values) {
		OptionInstance<T> option = o.option().apply(options);
		T now = option.get();
		T wanted = (level == SUPER ? o.full() : o.light()).apply(now);
		T valid = wanted; if (Objects.equals(valid, now)) return 0; option.set(valid);
		if (valid.isEmpty() || Objects.equals(valid.get(), now)) {
			return 0;
		}

		JsonElement before = encode(option);
		option.set(valid.get());
		values.potatoBefore.put(o.name(), before);
		values.potatoSet.put(o.name(), encode(option));
		return 1;
	}

	private static int restore(final Options options, final ModSettings.Values values) {
		int n = 0, changed = 0;
		for (Option<?> o : OPTIONS) {
			changed += values.potatoBefore.containsKey(o.name()) ? 1 : 0;
			n += restore(o.option().apply(options), o.name(), values) ? 1 : 0;
		}

		if (n == changed) {
			restore(options.graphicsMode(), PRESET, values);
		}
		values.potatoBefore.clear();
		values.potatoSet.clear();
		return n;
	}

	private static <T> boolean restore(final OptionInstance<T> option, final String name, final ModSettings.Values values) {
		Map<String, JsonElement> before = values.potatoBefore, set = values.potatoSet;
		if (!before.containsKey(name) || !Objects.equals(encode(option), set.get(name))) {
			return false;
		}

		Optional<T> old = option.codec().parse(JsonOps.INSTANCE, before.get(name)).result();
		if (old.isEmpty()) {
			return false;
		}

		option.set(old.get());
		return true;
	}

	private static <T> JsonElement encode(final OptionInstance<T> option) {
		return option.codec().encodeStart(JsonOps.INSTANCE, option.get()).result().orElse(null);
	}
}
