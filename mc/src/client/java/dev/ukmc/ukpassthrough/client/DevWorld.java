package dev.ukmc.ukpassthrough.client;

import dev.ukmc.ukpassthrough.UKPassthrough;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;

final class DevWorld {
	private static final String NAME = System.getProperty("ukpassthrough.devWorld");
	private static final long SEED = 20261003L;
	private static boolean requested;

	private DevWorld() {
	}

	static void reopen() {
		requested = false;
	}

	static void tick(final Minecraft minecraft) {
		if (NAME == null || requested || minecraft.level != null || !(minecraft.screen instanceof TitleScreen)) {
			return;
		}

		requested = true;
		if (minecraft.getLevelSource().levelExists(NAME)) {
			UKPassthrough.LOG.info("dev: opening world {}", NAME);
			minecraft.createWorldOpenFlows().openWorld(NAME, () -> minecraft.setScreen(new TitleScreen()));
		} else {
			UKPassthrough.LOG.info("dev: creating world {}", NAME);
			LevelSettings settings = new LevelSettings(NAME, GameType.SURVIVAL, false, Difficulty.NORMAL, true, new GameRules(), WorldDataConfiguration.DEFAULT);
			minecraft.createWorldOpenFlows().createFreshLevel(NAME, settings, new WorldOptions(SEED, true, false), WorldPresets::createNormalWorldDimensions, minecraft.screen);
		}
	}
}
