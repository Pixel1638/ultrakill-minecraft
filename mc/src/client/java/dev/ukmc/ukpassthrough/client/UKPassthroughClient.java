package dev.ukmc.ukpassthrough.client;

import static net.fabricmc.fabric.api.client.command.v2.ClientCommandManager.argument;
import static net.fabricmc.fabric.api.client.command.v2.ClientCommandManager.literal;

import com.google.gson.JsonObject;
import com.mojang.brigadier.arguments.StringArgumentType;
import dev.ukmc.ukpassthrough.UKPassthrough;
import dev.ukmc.ukpassthrough.UkEnemy;
import dev.ukmc.ukpassthrough.client.mixin.BossHealthOverlayAccessor;
import java.util.Locale;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.NoopRenderer;
import net.minecraft.network.chat.Component;

public class UKPassthroughClient implements ClientModInitializer {
	private static final int GREEN = 0xFF55FF55;
	private static final int GOLD = 0xFFFFAA00;

	@Override
	public void onInitializeClient() {
		ModSettings.load();
		UkLink.launch();
		ServerLink.register();
		FrameOverlay.init();
		SettingsScreen.register();
		ClientLifecycleEvents.CLIENT_STOPPING.register(minecraft -> ModSettings.flush());
		EntityRendererRegistry.register(UkEnemy.type(), NoopRenderer::new);

		ClientTickEvents.END_CLIENT_TICK.register(minecraft -> {
			Lag.tickStart();
			HitStops.frame(minecraft);
			Launches.clientTick(minecraft);
			UkLink.get().tick();
			Teleports.tick();
			Control.tick(minecraft);
			Lag.mark("link and controls");
			BlockStream.tick(minecraft);
			Lag.mark("blocks");
			MobStream.tick(minecraft);
			Lag.mark("mobs");
			Projectiles.tick(minecraft);
			V1Light.tick(minecraft);
			PlayerRules.tick(minecraft);
			Fires.tick(minecraft);
			V1Hand.tick(minecraft);
			Portrait.tick();
			Lag.mark("projectiles, light, rules, hand");
			ModSettings.tick();
			Progression.tick(minecraft);
			GameSpeed.tick(minecraft);
			ServerLink.tick(minecraft);
			Lag.mark("settings, progression and the server");
			DevWorld.tick(minecraft);
			DevDemo.tick(minecraft);
			Lag.mark("demo");
		});

		HudRenderCallback.EVENT.register((graphics, partialTick) -> {
			FrameOverlay.render(graphics, partialTick);
			UkLink link = UkLink.get();
			Minecraft minecraft = Minecraft.getInstance();
			Launches.frame();
			HitStops.frame(minecraft);
			Lag.frame();
			DevDemo.frame(minecraft, partialTick);
			if (!ModSettings.get().statusLine) {
				return;
			}

			String mode = !Control.v1Mode() ? " · Steve (F7: V1)" : Control.driving() ? " · V1 (F7: Steve)" : " · V1 coming…";
			int players = ServerLink.players();
			String server = (minecraft.getConnection() != null && players > 1 ? " · " + players + " players" : "") + ServerLink.status();
			String text = link.connected()
				? String.format(Locale.ROOT, "ULTRAKILL: connected · %.1f ms", Math.max(0.0, link.rttMillis())) + mode + server
				: "ULTRAKILL: waiting (127.0.0.1:" + link.getPort() + ")";
			int bosses = ((BossHealthOverlayAccessor) minecraft.gui.getBossOverlay()).ukpassthrough$events().size();
			graphics.drawString(minecraft.font, text, 4, 4 + 19 * bosses, link.connected() ? GREEN : GOLD, true);
		});

		ClientCommandRegistrationCallback.EVENT.register((dispatcher, context) -> dispatcher.register(
			literal("uk")
				.executes(c -> {
					UkLink link = UkLink.get();
					c.getSource().sendFeedback(Component.literal(link.connected()
						? "ULTRAKILL is connected (" + link.peerInfo() + "), " + BlockStream.sentCount() + " block sections sent"
							+ (V1State.fresh() ? String.format(Locale.ROOT, ", V1 at %.1f %.1f %.1f", V1State.x(), V1State.y(), V1State.z()) : "")
							+ (Progression.active() ? String.format(Locale.ROOT, ", Progression Mode: %,d P", Progression.p()) : "")
						: "ULTRAKILL isn't connected. Start it with BepInEx and the UKPassthrough plugin installed."));
					return 1;
				})
				.then(literal("ping").executes(c -> {
					UkLink link = UkLink.get();
					if (!link.connected()) {
						c.getSource().sendError(Component.literal("ULTRAKILL isn't connected"));
						return 0;
					}

					link.ping(rtt -> UkLink.chat(rtt < 0.0
						? "§cULTRAKILL didn't answer within 2 seconds"
						: String.format(Locale.ROOT, "§aULTRAKILL answered in %.1f ms", rtt)));
					return 1;
				}))
				.then(literal("say").then(argument("text", StringArgumentType.greedyString()).executes(c -> {
					UkLink link = UkLink.get();
					if (!link.connected()) {
						c.getSource().sendError(Component.literal("ULTRAKILL isn't connected"));
						return 0;
					}

					JsonObject m = UkLink.type("say");
					m.addProperty("text", StringArgumentType.getString(c, "text"));
					link.send(m);
					c.getSource().sendFeedback(Component.literal("Sent to ULTRAKILL"));
					return 1;
				})))
		));
	}
}
