package dev.ukmc.ukpassthrough.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.ukmc.ukpassthrough.UKPassthrough;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.phys.Vec3;

public final class PlayerRules {
	private static String sent = "";
	private static int quietTicks;

	private PlayerRules() {
	}

	static void tick(final Minecraft minecraft) {
		LocalPlayer p = minecraft.player;
		if (p == null || !Control.driving()) {
			sent = "";
			return;
		}

		double speed = p.getAttributeValue(Attributes.MOVEMENT_SPEED);
		if (p.isSprinting()) {
			speed /= 1.3;
		}

		MobEffectInstance levitation = p.getEffect(MobEffects.LEVITATION);
		int soulSpeed = net.minecraft.world.item.enchantment.EnchantmentHelper.getEnchantmentLevel(net.minecraft.world.item.enchantment.Enchantments.SOUL_SPEED, p);
		double eff = soulSpeed > 0 ? Math.min(1.0, soulSpeed * 0.35) : 0.0;

		JsonObject m = UkLink.type("body");
		m.addProperty("spd", round(speed / 0.1));
		m.addProperty("jmp", round((0.42 + p.getJumpBoostPower()) / 0.42));
		m.addProperty("grav", 1.0);
		m.addProperty("eff", round(eff));
		m.addProperty("lev", levitation == null ? 0 : levitation.getAmplifier() + 1);
		m.addProperty("slowfall", p.hasEffect(MobEffects.SLOW_FALLING));
		m.addProperty("totem", p.getMainHandItem().is(Items.TOTEM_OF_UNDYING) || p.getOffhandItem().is(Items.TOTEM_OF_UNDYING));
		if (minecraft.gameMode != null) {
			m.addProperty("gm", minecraft.gameMode.getPlayerMode().getSerializedName());
		}

		String text = m.toString();
		if (text.equals(sent) && ++quietTicks < 20) {
			return;
		}

		if (!text.equals(sent)) {
			UKPassthrough.LOG.info("player's rules for V1: {}", text);
		}

		sent = text;
		quietTicks = 0;
		UkLink.get().send(m);
	}

	private static double round(final double v) {
		return Math.round(v * 1000.0) / 1000.0;
	}

	static void healV1(final float amount) {
		JsonObject m = UkLink.type("heal");
		m.addProperty("hp", Math.max(1, Math.round(amount * MobHits.V1_DAMAGE)));
		UkLink.get().send(m);
		UKPassthrough.LOG.info("player healing {} goes to V1", amount);
	}

	static void onTotem(final JsonObject m) {
		ServerLink.send(UkLink.type("totem"));
	}

	static void push(final Vec3 v, final String why) {
		JsonObject m = UkLink.type("push");
		JsonArray a = new JsonArray();
		a.add(Math.round(v.x * 1000.0) / 1000.0);
		a.add(Math.round(v.y * 1000.0) / 1000.0);
		a.add(Math.round(v.z * 1000.0) / 1000.0);
		m.add("v", a);
		UkLink.get().send(m);
		UKPassthrough.LOG.info(String.format(Locale.ROOT, "%s (%.2f %.2f %.2f): goes to V1", why, v.x, v.y, v.z));
	}
}
