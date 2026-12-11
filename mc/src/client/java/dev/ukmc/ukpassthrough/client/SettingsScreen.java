package dev.ukmc.ukpassthrough.client;

import dev.ukmc.ukpassthrough.UKPassthrough;
import java.util.List;
import java.util.Locale;
import java.util.function.IntConsumer;
import java.util.function.IntFunction;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.Minecraft;
import net.minecraft.client.OptionInstance;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.OptionsList;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.OptionsSubScreen;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

final class SettingsScreen extends OptionsSubScreen {
	private static final String KEY = "ukpassthrough.settings.";
	private static final int FULL_WIDTH = 204;

	private OptionsList list;
	private Button openUltrakill;
	private Button loadout;
	private Button useMine;
	private int builtUkVersion;
	private boolean builtUkConnected;
	private boolean reopen;
	private double startScroll;

	SettingsScreen(final Screen lastScreen) {
		super(lastScreen, Minecraft.getInstance().options, Component.translatable(KEY + "title"));
	}

	static void register() {
		ScreenEvents.AFTER_INIT.register((minecraft, screen, width, height) -> {
			if (screen instanceof PauseScreen pause && pause.showsPauseMenu()) {
				addPauseButton(minecraft, pause);
			}
		});
	}

	private static void addPauseButton(final Minecraft minecraft, final PauseScreen pause) {
		List<AbstractWidget> widgets = Screens.getWidgets(pause);
		AbstractWidget last = null;
		for (AbstractWidget w : widgets) {
			if (w instanceof Button && w.getWidth() >= FULL_WIDTH && (last == null || w.getY() > last.getY())) {
				last = w;
			}
		}

		int x = last != null ? last.getX() : pause.width / 2 - FULL_WIDTH / 2;
		int y = last != null ? last.getY() : pause.height / 4 + 120;
		if (last != null) {
			last.setY(y + 24);
		}

		widgets.add(Button.builder(Component.translatable(KEY + "title"), b -> minecraft.setScreen(new SettingsScreen(pause)))
			.bounds(x, y, last != null ? last.getWidth() : FULL_WIDTH, 20).build());
	}

	@Override
	protected void init() {
		this.builtUkVersion = ModSettings.ukVersion();
		this.builtUkConnected = !Double.isNaN(ModSettings.uk("vol"));
		ModSettings.Values v = ModSettings.get();

		this.list = new OptionsList(this.minecraft, this.width, this.height, 32, this.height - 32, 25);

		this.openUltrakill = Button.builder(Component.translatable(KEY + "open_ultrakill"), b -> this.openUltrakill())
			.bounds(this.width / 2 - 155, 0, 310, 20)
			.tooltip(Tooltip.create(Component.translatable(KEY + "open_ultrakill.tooltip"))).build();
		this.openUltrakill.active = Control.driving();

		this.list.addSmall(new OptionInstance<?>[] {
			toggle("potato", v.potato == Potato.LIGHT, on -> this.setPotato(on ? Potato.LIGHT : Potato.OFF)),
			toggle("super_potato", v.potato == Potato.SUPER, on -> this.setPotato(on ? Potato.SUPER : Potato.OFF)),
			toggle("all_weapons", v.allWeapons, on -> this.setWeapons(on ? WeaponMode.GIVE : null, v.allWeapons && !on)),
			toggle("remove_weapons", v.removeWeapons, on -> this.setWeapons(on ? WeaponMode.REMOVE : null, v.removeWeapons && !on)),
			toggle("progression", v.progression, on -> this.setWeapons(on ? WeaponMode.PROGRESSION : null, v.progression && !on)),
			toggle("blood_stains", v.bloodStains, on -> v.bloodStains = on),
			toggle("cheats", v.cheatsInSurvival, on -> v.cheatsInSurvival = on),
			toggle("safe_building", v.safeBuilding, on -> v.safeBuilding = on),
			this.ukOption("vol", "volume", 0, 100, 100.0, n -> n + "%"),
			this.ukOption("sens", "sensitivity", 0, 100, 1.0, n -> Integer.toString(n)),
			this.ukOption("fov", "fov", 60, 160, 1.0, n -> Integer.toString(n)),
			this.ukOption("shake", "shake", 0, 100, 100.0, n -> n + "%"),
			slider("explosions", 0, 30, (int) Math.round(v.explosionStrength * 10), n -> n == 0 ? off() : (n * 10) + "%", n -> v.explosionStrength = n / 10.0),
			toggle("slam", v.slamBreaks, on -> v.slamBreaks = on),
			toggle("glass", v.glassShatters, on -> v.glassShatters = on),
			slider("enemy_size", 30, 150, (int) Math.round(v.enemySize * 100), n -> n + "%", n -> v.enemySize = n / 100.0),
			toggle("fights", v.fights, on -> v.fights = on),
			slider("v1_damage", 25, 400, (int) Math.round(v.v1Damage * 100), n -> n + "%", n -> v.v1Damage = n / 100.0),
			slider("damage_taken", 25, 400, (int) Math.round(v.damageTaken * 100), n -> n + "%", n -> v.damageTaken = n / 100.0),
			toggle("pvp", v.pvp, on -> v.pvp = on),
			toggle("coin_players", v.coinsAtPlayers, on -> v.coinsAtPlayers = on),
			slider("back", 0, 60, (int) Math.round(v.shoulderBack * 10), SettingsScreen::blocks, n -> v.shoulderBack = n / 10.0),
			slider("right", -20, 20, (int) Math.round(v.shoulderRight * 10), n -> n == 0 ? "Middle" : n > 0 ? "Right " + blocks(n) : "Left " + blocks(-n),
				n -> v.shoulderRight = n / 10.0),
			slider("up", -10, 20, (int) Math.round(v.shoulderUp * 10), SettingsScreen::blocks, n -> v.shoulderUp = n / 10.0),
			slider("front", 5, 60, (int) Math.round(v.frontDistance * 10), SettingsScreen::blocks, n -> v.frontDistance = n / 10.0),
			toggle("status_line", v.statusLine, on -> v.statusLine = on),
			toggle("light", v.minecraftLight, on -> v.minecraftLight = on),
			toggle("sync", v.pictureSync, on -> v.pictureSync = on)
		});

		this.addWidget(this.list);

		int topY = 6;
		this.openUltrakill.setX(this.width / 2 - 155);
		this.openUltrakill.setY(topY);
		this.openUltrakill.setWidth(100);
		this.addRenderableWidget(this.openUltrakill);

		this.addRenderableWidget(Button.builder(Component.translatable(KEY + "controls"), b -> this.minecraft.setScreen(new ControlsScreen(this)))
			.bounds(this.width / 2 - 50, topY, 100, 20)
			.tooltip(Tooltip.create(Component.translatable(KEY + "controls.tooltip"))).build());

		this.addRenderableWidget(Button.builder(Component.translatable(KEY + "balance"), b -> this.minecraft.setScreen(new BalanceScreen(this)))
			.bounds(this.width / 2 + 55, topY, 100, 20)
			.tooltip(Tooltip.create(Component.translatable(KEY + "balance.tooltip"))).build());

		this.loadout = Button.builder(Component.translatable(KEY + "loadout"), b -> this.openTerminal())
			.bounds(this.width / 2 - 155, this.height - 27, 74, 20)
			.tooltip(Tooltip.create(Component.translatable(v.removeWeapons ? KEY + "loadout.removed" : KEY + "loadout.tooltip"))).build();
		this.loadout.active = Control.driving() && !v.removeWeapons;
		this.addRenderableWidget(this.loadout);

		this.useMine = Button.builder(Component.translatable(KEY + "loadout_mine"), b -> {
			ModSettings.clearLoadout();
			b.active = false;
		}).bounds(this.width / 2 - 78, this.height - 27, 74, 20)
			.tooltip(Tooltip.create(Component.translatable(KEY + "loadout_mine.tooltip"))).build();
		this.useMine.active = ModSettings.customLoadout();
		this.addRenderableWidget(this.useMine);

		this.addRenderableWidget(Button.builder(Component.translatable(KEY + "reset"), b -> this.confirmReset())
			.bounds(this.width / 2 + 4, this.height - 27, 74, 20)
			.tooltip(Tooltip.create(Component.translatable(KEY + "reset.tooltip"))).build());

		this.addRenderableWidget(Button.builder(Component.translatable("gui.done"), b -> this.onClose())
			.bounds(this.width / 2 + 81, this.height - 27, 74, 20).build());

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

	void scroll(final double amount) {
		if (this.list != null) {
			this.list.setScrollAmount(amount);
		}
	}

	void reopenSoon() {
		this.reopen = true;
	}

	Button openUltrakillButton() {
		return this.openUltrakill;
	}

	@Override
	public void tick() {
		super.tick();
		if (this.openUltrakill != null) {
			this.openUltrakill.active = Control.driving();
		}

		if (this.loadout != null) {
			this.loadout.active = Control.driving() && !ModSettings.get().removeWeapons;
			this.useMine.active = ModSettings.customLoadout();
		}

		if (this.reopen || ModSettings.ukVersion() != this.builtUkVersion || Double.isNaN(ModSettings.uk("vol")) == this.builtUkConnected) {
			this.reopen = false;
			this.reopen();
		}
	}

	private void reopen() {
		SettingsScreen next = new SettingsScreen(this.lastScreen);
		next.startScroll = this.list == null ? 0.0 : this.list.getScrollAmount();
		this.minecraft.setScreen(next);
	}

	@Override
	public void removed() {
		super.removed();
		ModSettings.flush();
	}

	private void setPotato(final int level) {
		int was = ModSettings.get().potato;
		ModSettings.setPotato(level);
		if (was != Potato.OFF && level != Potato.OFF) {
			this.reopen = true;
		}
	}

	private enum WeaponMode {
		GIVE, REMOVE, PROGRESSION
	}

	private void setWeapons(final WeaponMode mode, final boolean off) {
		ModSettings.Values v = ModSettings.get();
		int was = (v.allWeapons ? 1 : 0) + (v.removeWeapons ? 1 : 0) + (v.progression ? 1 : 0);
		if (mode == null && !off) {
			return;
		}

		v.allWeapons = mode == WeaponMode.GIVE;
		v.removeWeapons = mode == WeaponMode.REMOVE;
		v.progression = mode == WeaponMode.PROGRESSION;
		if (mode != null && was > 0) {
			this.reopen = true;
		}
	}

	private void openTerminal() {
		this.minecraft.setScreen(null);
		UkLink.get().send(UkLink.type("terminal"));
		UKPassthrough.LOG.info("settings: ULTRAKILL's shop terminal asked for");
	}

private void openUltrakill() {
this.minecraft.setScreen(null);
UkLink.get().send(UkLink.type("ukoptions"));
UKPassthrough.LOG.info("settings: ULTRAKILL's own settings asked for");
}
private void confirmReset() {
this.minecraft.setScreen(new ConfirmScreen(yes -> {
if (yes) {
ModSettings.reset();
}
this.minecraft.setScreen(new SettingsScreen(this.lastScreen));
}, Component.translatable(KEY + "reset.question"), Component.translatable(KEY + "reset.detail")));
}
private OptionInstance ukOption(final String name, final String key, final int min, final int max, final double scale, final IntFunction label) {
double value = ModSettings.uk(name);
if (Double.isNaN(value)) {
return slider(key, min, max, min, n -> Component.translatable(KEY + "not_connected").getString(), i -> {
});
}
int n = Mth.clamp((int) Math.round(value * scale), min, max);
return slider(key, min, max, n, label, i -> ModSettings.setUk(name, i / scale));
}
static OptionInstance toggle(final String key, final boolean value, final BooleanSetter set) {
return OptionInstance.createBoolean(KEY + key, OptionInstance.cachedConstantTooltip(Component.translatable(KEY + key + ".tooltip")), value, on -> {
set.set(on);
ModSettings.changed();
});
}
static OptionInstance slider(final String key, final int min, final int max, final int value, final IntFunction label, final IntConsumer set) {
return new OptionInstance<>(KEY + key, OptionInstance.cachedConstantTooltip(Component.translatable(KEY + key + ".tooltip")),
(caption, n) -> Component.translatable("options.generic_value", caption, Component.literal(label.apply(n))),
new OptionInstance.IntRange(min, max),
Mth.clamp(value, min, max), n -> {
set.accept(n);
ModSettings.changed();
});
}
private static String blocks(final int tenths) {
return String.format(Locale.ROOT, "%.1f", tenths / 10.0);
}
private static String off() {
return Component.translatable("options.off").getString();
}
@FunctionalInterface
interface BooleanSetter {
void set(boolean on);
}
}
