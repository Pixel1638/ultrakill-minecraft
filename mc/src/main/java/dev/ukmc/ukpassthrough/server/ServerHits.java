package dev.ukmc.ukpassthrough.server;

import com.google.gson.JsonObject;
import dev.ukmc.ukpassthrough.Knocked;
import dev.ukmc.ukpassthrough.MeleeWindups;
import dev.ukmc.ukpassthrough.UKPassthrough;
import dev.ukmc.ukpassthrough.UkEnemy;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Locale;
import java.util.Map;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

public final class ServerHits {
	static final float PVP_SHARE = 0.2F;
	private static final float V1_PER_HEALTH = 5.0F;
	private static final int BURN_TICKS = 30;
	private static final double PULL_SPEED = 1.5;
	private static final float STRENGTH_PER_LEVEL = 0.3F;
	private static final float WEAKNESS_PER_LEVEL = 0.25F;
	private static final int FOLLOW_TICKS = 40;
	private static final Map<Integer, Integer> SYNCING = new HashMap<>();
	public static boolean weaponHit;
	public static volatile boolean launchesFollowed = true;

	private ServerHits() {
	}

	static void onHit(final ServerPlayer player, final JsonObject m) {
		int hitId = m.get("h").getAsInt();
		int id = m.get("id").getAsInt();
		boolean explosion = flag(m, "explosion");
		boolean fire = flag(m, "fire");
		boolean parry = flag(m, "parry");
		Integer by = flag(m, "enemy") ? Integer.valueOf(m.has("by") ? m.get("by").getAsInt() : 0) : null;
		float base = m.get("dmg").getAsFloat();
		Vec3 push = m.has("push") ? ServerLink.vec(m.getAsJsonArray("push")) : Vec3.ZERO;
		float v1 = m.has("v1") ? m.get("v1").getAsFloat() : 0.0F;
		apply(player, hitId, id, base, explosion, fire, parry, push, by, v1);
	}

	static boolean flag(final JsonObject m, final String key) {
		return m.has(key) && m.get(key).getAsBoolean();
	}

	private static void apply(final ServerPlayer player, final int hitId, final int id, final float base, final boolean explosion, final boolean fire, final boolean parry,
		final Vec3 push, final Integer by, final float v1) {
		ServerLevel level = player.serverLevel();
		Entity entity = level.getEntity(id);
		if (parry) {
			UKPassthrough.LOG.info("V1 parried mob {}: {}", id, MeleeWindups.parried(id) ? "its hit won't land" : "its hit had already landed");
		}

		float damage = by != null ? base : base * attackFactor(player);
		UkEnemy attacker = by != null ? ServerUkEnemies.byUkId(player, by) : null;
		JsonObject result = ServerLink.type("hitres");
		result.addProperty("h", hitId);
		result.addProperty("id", id);
		if (entity instanceof ServerPlayer target && target != player && target.isAlive()) {
			hitPlayer(player, target, level, damage, explosion, fire, push, attacker, by != null, v1, result);
		} else if (entity instanceof UkEnemy enemy && by == null && enemy.isAlive()) {
			ServerUkEnemies.playerHit(player, enemy, damage, explosion, push, result);
		} else if (entity instanceof LivingEntity living && !(entity instanceof Player) && living.isAlive()) {
			living.invulnerableTime = 0;
			DamageSource source;
			if (by != null) {
				source = attacker == null ? level.damageSources().generic() : explosion ? level.damageSources().explosion(attacker, attacker) : level.damageSources().mobAttack(attacker);
			} else if (fire) {
				source = new DamageSource(level.registryAccess().lookupOrThrow(Registries.DAMAGE_TYPE).getOrThrow(DamageTypes.ON_FIRE), player);
				if (!living.fireImmune()) {
					living.setRemainingFireTicks(BURN_TICKS);
				}
			} else {
				source = explosion ? level.damageSources().explosion(player, player) : level.damageSources().playerAttack(player);
			}

			living.hurt(source, damage);
			if (push.lengthSqr() > 1.0E-4 && (by == null || explosion || attacker == null)) {
				living.push(push.x, push.y, push.z);
				if (by == null) {
					Knocked.pushed(living, push, level.getServer().getTickCount(), player);
				}
			}

			if (by != null) {
				UKPassthrough.LOG.info("ULTRAKILL enemy {} hit mob {} ({}) for {}{}", by, id, living.getType().toShortString(), String.format(Locale.ROOT, "%.1f", damage),
					attacker == null ? " (no entity for it here: nothing to fight back at)" : living.isDeadOrDying() ? ", killed it" : "");
			}

			result.addProperty("hp", living.getHealth());
			result.addProperty("dead", living.isDeadOrDying());
		} else {
			result.addProperty("hp", 0.0F);
			result.addProperty("dead", true);
		}

		ServerLink.send(player, result);
	}

	private static void hitPlayer(final ServerPlayer player, final ServerPlayer target, final ServerLevel level, final float damage, final boolean explosion, final boolean fire,
		final Vec3 push, final UkEnemy attacker, final boolean enemy, final float v1, final JsonObject result) {
		DamageSource source;
		if (enemy) {
			source = attacker == null ? level.damageSources().generic() : explosion ? level.damageSources().explosion(attacker, attacker) : level.damageSources().mobAttack(attacker);
		} else if (fire) {
			source = new DamageSource(level.registryAccess().lookupOrThrow(Registries.DAMAGE_TYPE).getOrThrow(DamageTypes.ON_FIRE), player);
		} else {
			source = explosion ? level.damageSources().explosion(player, player) : level.damageSources().playerAttack(player);
		}

		target.invulnerableTime = 0;
		weaponHit = V1Players.driving(target);
		float amount = enemy && v1 > 0.0F ? v1 / V1_PER_HEALTH : damage * PVP_SHARE;
		boolean hurt;
		try {
			hurt = target.hurt(source, amount);
		} finally {
			weaponHit = false;
		}

		if (hurt && push.lengthSqr() > 1.0E-4) {
			if (V1Players.driving(target)) {
				pushV1(target, push, "a hit from " + player.getName().getString() + "'s V1");
			} else {
				target.push(push.x, push.y, push.z);
				target.hurtMarked = true;
			}
		}

		UKPassthrough.LOG.info("{} hit player {} for {}: {}", enemy ? player.getName().getString() + "'s ULTRAKILL enemy " + (attacker != null ? attacker.ukId() : "?") : player.getName().getString() + "'s V1",
			target.getName().getString(), String.format(Locale.ROOT, "%.1f", amount), hurt ? "hurt"
				: !enemy && !V1Players.pvpBetween(player, target) ? "not hurt (PvP isn't on for both)" : "not hurt (the server's pvp rule, a team, or the hurt cooldown)");
		result.addProperty("hp", target.getHealth());
		result.addProperty("dead", target.isDeadOrDying());
		result.addProperty("player", true);
	}

	private static final float STEVE_PARRY_HEAL = 4.0F;

	static void onSteveHurt(final ServerPlayer player, final JsonObject m) {
		float v1 = m.has("amt") ? m.get("amt").getAsFloat() : 0.0F;
		if (v1 <= 0.0F || V1Players.driving(player) || !player.isAlive() || player.isCreative() || player.isSpectator()) {
			return;
		}

		ServerLevel level = player.serverLevel();
		int by = m.has("by") ? m.get("by").getAsInt() : 0;
		UkEnemy attacker = by != 0 ? ServerUkEnemies.byUkId(player, by) : null;
		boolean explosion = flag(m, "explosion");
		DamageSource source = attacker == null ? level.damageSources().generic() : explosion ? level.damageSources().explosion(attacker, attacker) : level.damageSources().mobAttack(attacker);
		float amount = v1 / V1_PER_HEALTH;
		boolean hurt = player.hurt(source, amount);
		UKPassthrough.LOG.info("{}'s ULTRAKILL enemy {} hit {} as Steve for {} ({} of V1's){}", player.getName().getString(), by, player.getName().getString(), String.format(Locale.ROOT, "%.1f", amount),
			String.format(Locale.ROOT, "%.0f", v1), hurt ? "" : ": not hurt (the hurt cooldown, a shield or armour took it)");
	}

	static void onSteveParried(final ServerPlayer player) {
		if (!V1Players.driving(player) && player.isAlive()) {
			player.heal(STEVE_PARRY_HEAL);
			UKPassthrough.LOG.info("{} parried as Steve: healed {} (health {})", player.getName().getString(), STEVE_PARRY_HEAL, String.format(Locale.ROOT, "%.1f", player.getHealth()));
		}
	}

	static float attackFactor(final LivingEntity player) {
		MobEffectInstance strength = player.getEffect(MobEffects.DAMAGE_BOOST);
		MobEffectInstance weakness = player.getEffect(MobEffects.WEAKNESS);
		float f = 1.0F + (strength == null ? 0.0F : STRENGTH_PER_LEVEL * (strength.getAmplifier() + 1)) - (weakness == null ? 0.0F : WEAKNESS_PER_LEVEL * (weakness.getAmplifier() + 1));
		return Math.max(0.25F, f);
	}

	static void onLaunch(final ServerPlayer player, final JsonObject m) {
		int id = m.get("id").getAsInt();
		Vec3 push = ServerLink.vec(m.getAsJsonArray("push"));
		long heard = m.has("heard") ? m.get("heard").getAsLong() : System.currentTimeMillis();
		if (push.lengthSqr() <= 1.0E-4 || !(player.level().getEntity(id) instanceof LivingEntity living) || living instanceof Player || living instanceof UkEnemy || !living.isAlive()) {
			return;
		}

		living.push(push.x, push.y, push.z);
		pushed(player.level().getServer(), living);
		Knocked.pushed(living, push, player.level().getServer().getTickCount(), player);
		UKPassthrough.LOG.info("mob {} launched by ULTRAKILL: {} {} {} blocks a tick (link {}, pushed {} ms later)", id, String.format(Locale.ROOT, "%.2f", push.x),
			String.format(Locale.ROOT, "%.2f", push.y), String.format(Locale.ROOT, "%.2f", push.z), heard, System.currentTimeMillis() - heard);
	}

	private static void pushed(final MinecraftServer server, final LivingEntity mob) {
		if (launchesFollowed) {
			SYNCING.put(mob.getId(), server.getTickCount() + FOLLOW_TICKS);
		}
	}

	public static void tick(final MinecraftServer server) {
		if (SYNCING.isEmpty()) {
return;
}
int now = server.getTickCount();
for (Iterator<Map.Entry<Integer, Integer>> i = SYNCING.entrySet().iterator(); i.hasNext();) {
Map.Entry<Integer, Integer> e = i.next();
Entity mob = null;
for (ServerLevel level : server.getAllLevels()) {
mob = level.getEntity(e.getKey());
if (mob != null) {
break;
}
}
if (mob == null || !mob.isAlive() || now > e.getValue()) {
i.remove();
} else {
mob.hurtMarked = true;
}
}
}
static void onPull(final ServerPlayer player, final JsonObject m) {
int id = m.get("id").getAsInt();
Vec3 target = ServerLink.vec(m.getAsJsonArray("to"));
if (!(player.level().getEntity(id) instanceof LivingEntity living) || living instanceof Player || living instanceof UkEnemy || !living.isAlive()) {
return;
}
Vec3 d = target.subtract(living.getBoundingBox().getCenter());
double distance = d.length();
double stop = living.getBbWidth() / 2.0 + 0.6;
double speed = Math.min(PULL_SPEED, Math.max(0.0, distance - stop));
living.setDeltaMovement(distance > 1.0E-3 ? d.scale(speed / distance) : Vec3.ZERO);
living.hurtMarked = true;
living.resetFallDistance();
Knocked.pulled(living, player.level().getServer().getTickCount(), player);
}
public static void windup(final ServerPlayer player, final Mob mob, final int ms) {
JsonObject m = ServerLink.type("windup");
m.addProperty("id", mob.getId());
m.addProperty("ms", ms);
ServerLink.send(player, m);
UKPassthrough.LOG.info("mob {} ({}) winds up a hit on {}'s V1: it lands in {} ms unless parried", mob.getId(), mob.getType().toShortString(), player.getName().getString(), ms);
}
public static void splatted(final ServerPlayer player, final LivingEntity mob) {
JsonObject m = ServerLink.type("splat");
m.addProperty("id", mob.getId());
ServerLink.send(player, m);
}
public static void struck(final ServerPlayer player, final LivingEntity target, final float damage, final boolean dead, final ItemStack weapon) {
String kind = weapon.is(ItemTags.SWORDS) ? "sword" : weapon.is(ItemTags.AXES) ? "axe" : "tool";
JsonObject m = ServerLink.type("strike");
m.addProperty("id", target.getId());
m.addProperty("dmg", damage);
m.addProperty("dead", dead);
m.addProperty("kind", kind);
ServerLink.send(player, m);
UKPassthrough.LOG.info("V1's {} ({}) hit mob {} for {}{}: goes to ULTRAKILL", kind, BuiltInRegistries.ITEM.getKey(weapon.getItem()), target.getId(), damage,
dead ? ", killed it" : "");
}
public static void boosted(final ServerPlayer player, final LivingEntity target, final float damage, final boolean dead) {
JsonObject m = ServerLink.type("strike");
m.addProperty("id", target.getId());
m.addProperty("dmg", damage);
m.addProperty("dead", dead);
m.addProperty("kind", "boost");
ServerLink.send(player, m);
UKPassthrough.LOG.info("a boosted projectile hit mob {} for {}{}: goes to ULTRAKILL", target.getId(), damage, dead ? ", killed it" : "");
}
public static void hurtV1(final ServerPlayer player, final float amount, final String type, final boolean explosion, final Entity source, final boolean nonlethal) {
JsonObject m = ServerLink.type("hurt");
m.addProperty("amt", amount);
m.addProperty("type", type);
m.addProperty("explosion", explosion);
m.addProperty("src", source == null ? -1 : source.getId());
if (source instanceof Projectile p) {
m.addProperty("proj", true);
m.addProperty("ptype", BuiltInRegistries.ENTITY_TYPE.getKey(p.getType()).toString());
}
if (nonlethal) {
m.addProperty("nonlethal", true);
}
ServerLink.send(player, m);
}
public static void healV1(final ServerPlayer player, final float amount) {
JsonObject m = ServerLink.type("heal");
m.addProperty("amt", amount);
ServerLink.send(player, m);
UKPassthrough.LOG.info("player healing {} goes to {}'s V1", amount, player.getName().getString());
}
public static void pushV1(final ServerPlayer player, final Vec3 v, final String why) {
JsonObject m = ServerLink.type("push");
m.add("v", ServerLink.array(v));
m.addProperty("why", why);
ServerLink.send(player, m);
}
}
