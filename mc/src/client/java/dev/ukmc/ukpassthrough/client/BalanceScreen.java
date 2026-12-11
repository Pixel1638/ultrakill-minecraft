package dev.ukmc.ukpassthrough.client;

import java.util.Locale;
import java.util.function.IntConsumer;
import java.util.function.IntFunction;
import net.minecraft.client.Minecraft;
import net.minecraft.client.OptionInstance;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.OptionsList;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.OptionsSubScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

final class BalanceScreen extends OptionsSubScreen {
	private static final String KEY = "ukpassthrough.settings.balance.";
	private static final String[] BREAKS = {"Nothing", "Soft Blocks", "Stone", "Iron Ore", "Diamond Ore", "Obsidian", "Like TNT"};
	private static final String[] PICKAXES = {"Off", "Wooden", "Stone", "Iron", "Diamond", "Netherite"};

	private OptionsList list;
	private double startScroll;

	BalanceScreen(final Screen lastScreen) {
		super(lastScreen, Minecraft.getInstance().options, Component.translatable(KEY + "title"));
	}

	static String breaksName(final int breaks) {
		return BREAKS[Mth.clamp(breaks, 0, BREAKS.length - 1)];
	}

	@Override
	protected void init() {
		ModSettings.Values v = ModSettings.get();
		this.list = new OptionsList(this.minecraft, this.width, this.height, 32, this.height - 32, 25);

		java.util.List<OptionInstance<?>> opts = new java.util.ArrayList<>();
		opts.add(slider("p_per_xp", 0, 100, v.pPerXp / 20, n -> String.format(Locale.ROOT, "%,d P", n * 20), n -> v.pPerXp = n * 20));
		opts.add(slider("gun_prices", 1, 50, (int) Math.round(v.gunPrices * 10), BalanceScreen::tenths, n -> v.gunPrices = n / 10.0));

		for (Explosions.Kind kind : Explosions.Kind.values()) {
			String k = kind.key();
			opts.add(slider("size." + k, 0, 60, (int) Math.round(v.boomSize(kind) * 20), n -> n == 0 ? off() : (n * 5) + "%", n -> v.boomSize.put(k, n / 20.0)));
			opts.add(slider("breaks." + k, Explosions.NOTHING, Explosions.LIKE_TNT, v.boomBreaks(kind), BalanceScreen::breaksName, n -> v.boomBreaks.put(k, n)));
		}

		opts.add(slider("slam_height", 0, 60, (int) Math.round(v.slamHeight), n -> n == 0 ? "Any" : n + " blocks", n -> v.slamHeight = n));
		opts.add(slider("slam_size", 1, 30, (int) Math.round(v.slamSize * 10), BalanceScreen::tenths, n -> v.slamSize = n / 10.0));
		opts.add(slider("punch_digging", 1, 20, (int) Math.round(v.punchDigging * 4), n -> (n * 25) + "%", n -> v.punchDigging = n / 4.0));
		opts.add(slider("jackhammer", 0, PICKAXES.length - 1, v.jackhammer, n -> PICKAXES[n], n -> v.jackhammer = n));
		opts.add(slider("parry_damage", 0, 40, (int) Math.round(v.parryDamage * 10), BalanceScreen::tenths, n -> v.parryDamage = n / 10.0));
		opts.add(slider("knockback", 0, 30, (int) Math.round(v.knockback * 10), BalanceScreen::tenths, n -> v.knockback = n / 10.0));
		opts.add(slider("windup", 0, 20, v.windupTicks, n -> String.format(Locale.ROOT, "%.2f s", n / 20.0), n -> v.windupTicks = n));
		opts.add(slider("mob_reach", 1, 15, (int) Math.round(v.mobReach * 10), BalanceScreen::tenths, n -> v.mobReach = n / 10.0));
		opts.add(slider("enemy_damage", 0, 40, (int) Math.round(v.enemyDamage * 10), BalanceScreen::tenths, n -> v.enemyDamage = n / 10.0));
		opts.add(slider("mobs_on_enemies", 0, 40, (int) Math.round(v.mobsOnEnemies * 10), BalanceScreen::tenths, n -> v.mobsOnEnemies = n / 10.0));

		this.list.addSmall(opts.toArray(new OptionInstance<?>[0]));
		this.addWidget(this.list);

		this.addRenderableWidget(Button.builder(Component.translatable(KEY + "reset"), b -> this.confirmReset())
			.bounds(this.width / 2 - 155, this.height - 27, 150, 20)
			.tooltip(Tooltip.create(Component.translatable(KEY + "reset.tooltip"))).build());
		this.addRenderableWidget(Button.builder(Component.translatable("gui.done"), b -> this.onClose())
			.bounds(this.width / 2 + 5, this.height - 27, 150, 20).build());

		if (this.startScroll > 0.0) {
			this.list.setScrollAmount(this.startScroll);
		}
	}

	@Override
	public void render(final GuiGraphics graphics, final int mouseX, final int mouseY, final float partialTick) {
		this.renderBackground(graphics);
		this.list.render(graphics, mouseX, mouseY, partialTick);
		graphics.drawCenteredString(this.font, this.title, this.width / 2, 12, 0xFFFFFF);
		super.render(graphics, mouseX, mouseY, partialTick);
	}

	@Override
	public void removed() {
		super.removed();
		ModSettings.flush();
	}

	void scroll(final double amount) {
		if (this.list != null) {
			this.list.setScrollAmount(amount);
		}
	}

	private void confirmReset() {
		double scroll = this.list == null ? 0.0 : this.list.getScrollAmount();
		this.minecraft.setScreen(new ConfirmScreen(yes -> {
			if (yes) {
				ModSettings.resetBalance();
			}

			BalanceScreen next = new BalanceScreen(this.lastScreen);
			next.startScroll = scroll;
			this.minecraft.setScreen(next);
		}, Component.translatable(KEY + "reset.question"), Component.translatable(KEY + "reset.detail")));
	}

	private static OptionInstance<Integer> slider(final String key, final int min, final int max, final int value, final IntFunction<String> label, final IntConsumer set) {
		return SettingsScreen.slider("balance." + key, min, max, value, label, set);
	}

	private static String tenths(final int n) {
		return (n * 10) + "%";
	}

	private static String off() {
		return Component.translatable("options.off").getString();
	}
}
