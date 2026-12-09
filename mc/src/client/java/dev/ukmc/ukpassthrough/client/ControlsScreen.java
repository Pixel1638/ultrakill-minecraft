package dev.ukmc.ukpassthrough.client;

import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;

final class ControlsScreen extends Screen {
	private static final int TEXT_WIDTH = 340;
	private static volatile JsonObject keys;
	private static volatile int keysVersion;

	private final Screen lastScreen;
	private final List<Entry> entries = new ArrayList<>();
	private int builtVersion;
	private boolean asked;
	private double scrollAmount;
	private int totalHeight;

	private record Entry(FormattedCharSequence line, int extraSpace) {
	}

	ControlsScreen(final Screen lastScreen) {
		super(Component.literal("Controls Guide"));
		this.lastScreen = lastScreen;
	}

	static void onBinds(final JsonObject m) {
		keys = m.getAsJsonObject("k");
		keysVersion++;
	}

	@Override
	protected void init() {
		this.builtVersion = keysVersion;
		this.entries.clear();
		UkLink link = UkLink.get();
		if (link != null && link.connected() && !this.asked) {
			link.send(UkLink.type("askbinds"));
		}

		boolean known = link != null && link.connected() && keys != null && keys.size() > 0;

		this.header("Playing as V1");
		if (!known) {
			this.note("Start ULTRAKILL to see your own keys here; until then they're called \"ULTRAKILL's key\". You change them in ULTRAKILL's options (Controls).");
		}

		this.line(uk("move", known), "move");
		this.line(uk("jump", known), "jump; next to a wall, wall jump");
		this.line(uk("dash", known), "dash");
		this.line(uk("slide", known), "slide; in the air, ground slam (it cracks dirt and other soft blocks and breaks glass and ice under you, from 20 blocks up it breaks them at once)");
		this.line(uk("fire1", known) + " / " + uk("fire2", known), "fire / the weapon's other fire");
		this.line(uk("slot1", known) + " to " + uk("slot5", known), "revolver, shotgun, nailgun, railcannon, rocket launcher (again: its next variant)");
		this.line(uk("fire1", known) + " with the Jackhammer", "a strike at a block within 4 blocks mines it at once, as an iron pickaxe would (stone, ores, wood, dirt; not obsidian)");
		this.line(uk("variation", known), "the next variant of the weapon you hold");
		this.line(uk("slot6", known), "the Sandbox arm: spawn ULTRAKILL's enemies (its menu takes your mouse), destroy, move (in creative, or with Cheats in Survival on)");
		this.line(uk("feedbacker", known), "punch with the blue arm (Feedbacker): parries arrows, fireballs and other projectiles, and a mob's hit while it flashes yellow; uses doors, levers, chests and the like; right after you shoot an arrow, boosts it");
		this.line(uk("knuckleblaster", known), "punch with the red arm (Knuckleblaster): breaks blocks you could break by hand (dirt at once, wood in three punches); held, its blast breaks a small hole");
		this.line(uk("changefist", known), "change arm");
		this.line(uk("whiplash", known), "Whiplash: pulls small mobs to you and you to big ones");
		this.line("R", "when V1 is dead: come back where Minecraft would respawn you (a click works too); your items dropped where V1 died, as in Minecraft");
		this.line("Home or `", "ULTRAKILL's cheats menu, and its cheat keys: only in creative, unless Cheats in Survival is on");

		this.header("Minecraft's keys while you're V1");
		this.line("F7", "switch between V1 and Steve");
		this.line("Tab", "open and close the inventory");
		this.line(this.minecraft.options.keyTogglePerspective.getTranslatedKeyMessage().getString(), "first person, behind V1, in front of V1");
		this.line("Esc", "Minecraft's pause menu, with ULTRAKILL x Minecraft Settings in it");
		this.line("T and /", "chat and commands");
		this.line("F1 to F12", "Minecraft's own (F2: screenshot, F3: debug screen)");

		this.header("The inventory and V1's blue hand");
		this.line("Click an item", "the inventory closes and V1 holds it in its blue hand (a block like a skull, anything else on the left like Minecraft's offhand)");
		this.line("Hold and drag", "move an item to another slot; let go outside the inventory window to throw it");
		this.line(uk("feedbacker", known), "use what V1 holds as Steve would: place blocks, swing swords and axes, mine while held, eat, fill and pour buckets, draw a bow (let go to shoot); parries still work");
		this.line(uk("knuckleblaster", known) + " or " + uk("changefist", known), "empty V1's hand (the item stays in your inventory)");

		this.header("ULTRAKILL's own menus");
		this.line("Mouse", "in the Sandbox arm's spawn menu and in ULTRAKILL's settings (Esc, ULTRAKILL x Minecraft Settings, Open ULTRAKILL Settings) your cursor points and clicks");
		this.line("Esc", "close ULTRAKILL's menu and play again");
		this.line("Change Loadout...", "(in ULTRAKILL x Minecraft Settings) ULTRAKILL's shop terminal opens as a menu: click its buttons with your mouse; Esc closes it");

		this.header("Commands");
		this.line("/uk", "whether ULTRAKILL is connected, and where V1 is");
		this.line("/uk ping", "how fast the two games talk");
		this.line("/uk say <text>", "show the text in ULTRAKILL's corner");

		this.header("In ULTRAKILL's own window (only if you click into it)");
		this.line("F8", "say hello to Minecraft's chat");
		this.line("F9", "show or hide the grey blocks while V1 mode is off");

		this.totalHeight = 10;
		for (Entry e : this.entries) {
			this.totalHeight += e.extraSpace() + 11;
		}

		this.addRenderableWidget(Button.builder(Component.translatable("gui.done"), b -> this.onClose())
			.bounds(this.width / 2 - 100, this.height - 28, 200, 20).build());
	}

	@Override
	public void render(final GuiGraphics graphics, final int mouseX, final int mouseY, final float partialTick) {
		this.renderBackground(graphics);
		graphics.drawCenteredString(this.font, this.title, this.width / 2, 12, 0xFFFFFF);

		int top = 30;
		int bottom = this.height - 34;
		graphics.enableScissor(0, top, this.width, bottom);
		int x = Math.max(12, (this.width - TEXT_WIDTH) / 2);
		int y = (int) (top + 4 - this.scrollAmount);
		for (Entry e : this.entries) {
			y += e.extraSpace();
			if (y + 11 >= top && y <= bottom) {
				graphics.drawString(this.font, e.line(), x, y, 0xFFFFFF);
			}
			y += 11;
		}
		graphics.disableScissor();

		super.render(graphics, mouseX, mouseY, partialTick);
	}

	@Override
	public boolean mouseScrolled(final double mouseX, final double mouseY, final double delta) {
		int viewHeight = Math.max(1, this.height - 64);
		double maxScroll = Math.max(0, this.totalHeight - viewHeight);
		this.scrollAmount = Mth.clamp(this.scrollAmount - delta * 18.0, 0.0, maxScroll);
		return true;
	}

	@Override
	public void tick() {
		super.tick();
		if (keysVersion != this.builtVersion) {
			ControlsScreen next = new ControlsScreen(this.lastScreen);
			next.asked = true;
			this.minecraft.gui.setScreen(next);
		}
	}

	@Override
	public void onClose() {
		this.minecraft.gui.setScreen(this.lastScreen);
	}

	private static String uk(final String action, final boolean known) {
		JsonObject k = keys;
		if (!known || k == null || !k.has(action)) {
			return "ULTRAKILL's key";
		}

		if (k.get(action).getAsString().isBlank()) {
			return "(no key)";
		}

		return k.get(action).getAsString().replace(" | ", " or ");
	}

	private void header(final String text) {
		Component c = Component.literal(text).withStyle(ChatFormatting.BOLD, ChatFormatting.GOLD);
		for (FormattedCharSequence line : this.font.split(c, TEXT_WIDTH)) {
			this.entries.add(new Entry(line, 6));
		}
	}

	private void note(final String text) {
		Component c = Component.literal(text).withStyle(ChatFormatting.GRAY);
		for (FormattedCharSequence line : this.font.split(c, TEXT_WIDTH)) {
			this.entries.add(new Entry(line, 2));
		}
	}

	private void line(final String key, final String what) {
		Component c = Component.literal(key).withStyle(ChatFormatting.YELLOW).append(Component.literal(": " + what).withStyle(ChatFormatting.WHITE));
		boolean first = true;
		for (FormattedCharSequence line : this.font.split(c, TEXT_WIDTH)) {
			this.entries.add(new Entry(line, first ? 2 : 0));
			first = false;
		}
	}

	void scroll(final double amount) {
		this.mouseScrolled(this.width / 2.0, this.height / 2.0, -amount);
	}
}
