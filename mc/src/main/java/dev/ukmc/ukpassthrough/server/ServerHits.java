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
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

/**
 * Damage between V1 and Minecraft's world on the server (round 34: the server's half of the client's MobHits, for whichever player
 * sent it):
 * <ul>
 * <li>V1's hits ({"t":"hit","h":hit id,"id":mob,"dmg":Minecraft damage,"explosion","fire","parry","push":[blocks a tick],"enemy":bool,
 * "by":ULTRAKILL enemy id}) hurt the real mob as that player's attack (drops, experience and advancements are that player's), or as
 * the attack of that player's ULTRAKILL enemy's entity here. The client has already scaled the damage and the push by its settings.
 * The answer ({"t":"hitres","h","id","hp","dead"}) goes back to that client.</li>
 * <li>Another player ({@link #PVP_SHARE}, round 34): V1's weapons hurt players too where players may hurt each other (since round 36
 * both players' PvP setting, then the pvp game rule and teams), as the player's attack; a player V1 drives takes it as V1's damage on
 * its own client ({@link #hurtV1}), and the push goes to that V1.</li>
 * <li>Pushes without damage ("launch") and the Whiplash's pull ("pull") move the mob; a launched mob's place goes out every tick for a
 * while (the client's Launches shows it at once).</li>
 * <li>What Minecraft does to a V1 goes to that player's client: damage ("hurt"), healing ("heal"), knockback ("push"), a hit of its own
 * weapon or a boosted projectile on a mob ("strike"), a mob's windup ("windup"), a splatter ("splat").</li>
 * </ul>
 * Server thread.
 */
public final class ServerHits {
	/** V1's weapons on a player: a revolver shot (10 on a mob) takes 2 of a player's health, which is 10 of a V1's 100. */
	static final float PVP_SHARE = 0.2F;
	/** A V1's hit points for one of a player's health (as the client's MobHits.V1_DAMAGE: 100 against Steve's 20). */
	private static final float V1_PER_HEALTH = 5.0F;
	/** Each fire hit keeps the mob burning this long (ULTRAKILL sends one every half second while it burns there). */
	private static final int BURN_TICKS = 30;
	/** The Whiplash pulls an enemy at 60 units a second: 30 blocks, 1.5 a tick. */
	private static final double PULL_SPEED = 1.5;
	/** Strength: each level adds this much to V1's damage; Weakness: each level takes this much off (at most down to a quarter). */
	private static final float STRENGTH_PER_LEVEL = 0.3F;
	private static final float WEAKNESS_PER_LEVEL = 0.25F;
	/** How long a launch is followed closely (ticks). */
	private static final int FOLLOW_TICKS = 40;
	/** Launched mobs by id, and the server tick until which their place is sent every tick. */
	private static final Map<Integer, Integer> SYNCING = new HashMap<>();
	/** True while one of V1's weapons hurts a player V1 drives: Minecraft's knockback is left out (LivingEntityMixin). */
	public static boolean weaponHit;
	/** For the dev demo's before-and-after: false is the old way (the push alone). */
	public static volatile boolean launchesFollowed = true;

	private ServerHits() {
	}

	static void onHit(final ServerPlayer player, final JsonObject m) {
		int hitId = m.get("h").getAsInt();
		int id = m.get("id").getAsInt();
		boolean explosion = flag(m, "explosion");
		boolean fire = flag(m, "fire");
		boolean parry = flag(m, "parry");
		// one of ULTRAKILL's own enemies (its id, or 0 if ULTRAKILL couldn't tell which)
		Integer by = flag(m, "enemy") ? Integer.valueOf(m.has("by") ? m.get("by").getAsInt() : 0) : null;
		float base = m.get("dmg").getAsFloat();
		Vec3 push = m.has("push") ? ServerLink.vec(m.getAsJsonArray("push")) : Vec3.ZERO;
		// an enemy's attack on another player's V1 (round 35): what it would do to V1 in its own ULTRAKILL
		float v1 = m.has("v1") ? m.get("v1").getAsFloat() : 0.0F;
		apply(player, hitId, id, base, explosion, fire, parry, push, by, v1);
	}

	static boolean flag(final JsonObject m, final String key) {
		return m.has(key) && m.get(key).getAsBoolean();
	}

	private static void apply(final ServerPlayer player, final int hitId, final int id, final float base, final boolean explosion, final boolean fire, final boolean parry,
		final Vec3 push, final Integer by, final float v1) {
		ServerLevel level = player.level();
		Entity entity = level.getEntity(id);
		if (parry) {
			UKPassthrough.LOG.info("V1 parried mob {}: {}", id, MeleeWindups.parried(id) ? "its hit won't land" : "its hit had already landed");
		}

		// Strength and Weakness on the player count for V1's weapons (not for ULTRAKILL's enemies')
		float damage = by != null ? base : base * attackFactor(player);
		UkEnemy attacker = by != null ? ServerUkEnemies.byUkId(player, by) : null;
		JsonObject result = ServerLink.type("hitres");
		result.addProperty("h", hitId);
		result.addProperty("id", id);
		if (entity instanceof ServerPlayer target && target != player && target.isAlive()) {
			hitPlayer(player, target, level, damage, explosion, fire, push, attacker, by != null, v1, result);
		} else if (entity instanceof UkEnemy enemy && by == null && enemy.isAlive()) {
			// another player's ULTRAKILL enemy (round 35): the hit goes on to that player's ULTRAKILL
			ServerUkEnemies.playerHit(player, enemy, damage, explosion, push, result);
		} else if (entity instanceof LivingEntity living && !(entity instanceof Player) && living.isAlive()) {
			// every hit lands: Minecraft's hurt cooldown would only let a bigger one through within half a second (in 26.3 it's
			// damageCooldownTime: until round 34 the mod reset the old field, invulnerableTime, and shotgun pellets and nails after the
			// first in a burst did nothing)
			living.damageCooldownTime = 0;
			DamageSource source;
			if (by != null) {
				// that enemy's attack: Minecraft's own knockback away from it, and the mob fights back at it (or flees)
				source = attacker == null ? level.damageSources().generic() : explosion ? level.damageSources().explosion(attacker, attacker) : level.damageSources().mobAttack(attacker);
			} else if (fire) {
				// burning, caused by the player: no knockback, nothing for mobs that don't burn, and the kill is the player's
				source = new DamageSource(level.registryAccess().lookupOrThrow(Registries.DAMAGE_TYPE).getOrThrow(DamageTypes.ON_FIRE), player);
				if (!living.fireImmune()) {
					living.igniteForTicks(BURN_TICKS);
				}
			} else {
				source = explosion ? level.damageSources().explosion(player, player) : level.damageSources().playerAttack(player);
			}

			living.hurtServer(level, source, damage);
			// ULTRAKILL's own knockback on top of Minecraft's: explosions and heavy punches launch mobs (an enemy's melee has Minecraft's)
			if (push.lengthSqr() > 1.0E-4 && (by == null || explosion || attacker == null)) {
				living.push(push.x, push.y, push.z);
				// V1's own: the mob may splatter where it lands (round 33)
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

	/**
	 * Another player hit by {@code player}'s V1 (or by its ULTRAKILL enemy): the player's attack, which Minecraft refuses where players
	 * can't hurt each other (ServerPlayer.hurtServer: the pvp rule, teams); a player V1 drives takes it as V1's damage and push.
	 */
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

		target.damageCooldownTime = 0;
		// a V1 takes only the weapon's own push (below): Minecraft's melee knockback flung it about 10 blocks a revolver shot
		weaponHit = V1Players.driving(target);
		// an enemy's attack (round 35) does to that V1 what it would do to a V1 in the enemy's own ULTRAKILL (in a player's health)
		float amount = enemy && v1 > 0.0F ? v1 / V1_PER_HEALTH : damage * PVP_SHARE;
		boolean hurt;
		try {
			hurt = target.hurtServer(level, source, amount);
		} finally {
			weaponHit = false;
		}

		if (hurt && push.lengthSqr() > 1.0E-4) {
			if (V1Players.driving(target)) {
				pushV1(target, push, "a hit from " + player.getPlainTextName() + "'s V1");
			} else {
				target.push(push.x, push.y, push.z);
				target.syncVelocity = true;
			}
		}

		UKPassthrough.LOG.info("{} hit player {} for {}: {}", enemy ? player.getPlainTextName() + "'s ULTRAKILL enemy " + (attacker != null ? attacker.ukId() : "?") : player.getPlainTextName() + "'s V1",
			target.getPlainTextName(), String.format(Locale.ROOT, "%.1f", amount), hurt ? "hurt"
				: !enemy && !V1Players.pvpBetween(player, target) ? "not hurt (PvP isn't on for both)" : "not hurt (the server's pvp rule, a team, or the hurt cooldown)");
		result.addProperty("hp", target.getHealth());
		result.addProperty("dead", target.isDeadOrDying());
		result.addProperty("player", true);
	}

	/** A player's health back for a parry as Steve (round 37): two hearts (ULTRAKILL's parry fills V1's health). */
	private static final float STEVE_PARRY_HEAL = 4.0F;

	/**
	 * {"t":"stevehurt","amt":V1's damage,"by":the enemy's id in that player's ULTRAKILL (0: unknown),"explosion":bool} (round 37, the user:
	 * "enemies should be able to attack steve"): one of {@code player}'s own ULTRAKILL enemies hit the V1 standing in for it while it plays as
	 * Steve. Minecraft's own damage on the player, from that enemy's entity (so armour, a raised shield, Resistance and a totem count, and
	 * the knockback comes from the enemy), a fifth of V1's (as an enemy's attack on another player's V1, {@link #hitPlayer}).
	 */
	static void onSteveHurt(final ServerPlayer player, final JsonObject m) {
		float v1 = m.has("amt") ? m.get("amt").getAsFloat() : 0.0F;
		if (v1 <= 0.0F || V1Players.driving(player) || !player.isAlive() || player.isCreative() || player.isSpectator()) {
			return;
		}

		ServerLevel level = player.level();
		int by = m.has("by") ? m.get("by").getAsInt() : 0;
		UkEnemy attacker = by != 0 ? ServerUkEnemies.byUkId(player, by) : null;
		boolean explosion = flag(m, "explosion");
		DamageSource source = attacker == null ? level.damageSources().generic() : explosion ? level.damageSources().explosion(attacker, attacker) : level.damageSources().mobAttack(attacker);
		float amount = v1 / V1_PER_HEALTH;
		boolean hurt = player.hurtServer(level, source, amount);
		UKPassthrough.LOG.info("{}'s ULTRAKILL enemy {} hit {} as Steve for {} ({} of V1's){}", player.getPlainTextName(), by, player.getPlainTextName(), String.format(Locale.ROOT, "%.1f", amount),
			String.format(Locale.ROOT, "%.0f", v1), hurt ? "" : ": not hurt (the hurt cooldown, a shield or armour took it)");
	}

	/** {"t":"steveparried"}: {@code player} parried as Steve (round 37): two hearts back. */
	static void onSteveParried(final ServerPlayer player) {
		if (!V1Players.driving(player) && player.isAlive()) {
			player.heal(STEVE_PARRY_HEAL);
			UKPassthrough.LOG.info("{} parried as Steve: healed {} (health {})", player.getPlainTextName(), STEVE_PARRY_HEAL, String.format(Locale.ROOT, "%.1f", player.getHealth()));
		}
	}

	/** What Strength and Weakness do to V1's damage. */
	static float attackFactor(final LivingEntity player) {
		MobEffectInstance strength = player.getEffect(MobEffects.STRENGTH);
		MobEffectInstance weakness = player.getEffect(MobEffects.WEAKNESS);
		float f = 1.0F + (strength == null ? 0.0F : STRENGTH_PER_LEVEL * (strength.getAmplifier() + 1)) - (weakness == null ? 0.0F : WEAKNESS_PER_LEVEL * (weakness.getAmplifier() + 1));
		return Math.max(0.25F, f);
	}

	/** {"t":"launch","id":mob,"push":[blocks a tick],"heard":ms}: a push without damage (the ground slam's shockwave). */
	static void onLaunch(final ServerPlayer player, final JsonObject m) {
		int id = m.get("id").getAsInt();
		Vec3 push = ServerLink.vec(m.getAsJsonArray("push"));
		long heard = m.has("heard") ? m.get("heard").getAsLong() : System.currentTimeMillis();
		// not another player's ULTRAKILL enemy (its owner's ULTRAKILL moves it)
		if (push.lengthSqr() <= 1.0E-4 || !(player.level().getEntity(id) instanceof LivingEntity living) || living instanceof Player || living instanceof UkEnemy || !living.isAlive()) {
			return;
		}

		living.push(push.x, push.y, push.z);
		pushed(player.level().getServer(), living);
		Knocked.pushed(living, push, player.level().getServer().getTickCount(), player);
		UKPassthrough.LOG.info("mob {} launched by ULTRAKILL: {} {} {} blocks a tick (link {}, pushed {} ms later)", id, String.format(Locale.ROOT, "%.2f", push.x),
			String.format(Locale.ROOT, "%.2f", push.y), String.format(Locale.ROOT, "%.2f", push.z), heard, System.currentTimeMillis() - heard);
	}

	/** Right after a launch: the mob's place goes out every tick for a while. */
	private static void pushed(final MinecraftServer server, final LivingEntity mob) {
		if (launchesFollowed) {
			SYNCING.put(mob.getId(), server.getTickCount() + FOLLOW_TICKS);
		}
	}

	/** Every server tick (after the levels'): set again for the tracker's next pass, until it's over or the mob is gone. */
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
				mob.needsSync = true;
			}
		}
	}

	/** {"t":"pull","id":mob,"to":[V1's camera]}: the Whiplash pulls a mob towards V1. */
	static void onPull(final ServerPlayer player, final JsonObject m) {
		int id = m.get("id").getAsInt();
		Vec3 target = ServerLink.vec(m.getAsJsonArray("to"));
		if (!(player.level().getEntity(id) instanceof LivingEntity living) || living instanceof Player || living instanceof UkEnemy || !living.isAlive()) {
			return;
		}

		// the mob's middle towards V1's camera, at the Whiplash's speed, slowing to a stop just short of V1 (in ULTRAKILL the pull ends
		// there). Sent faster than ticks, so each tick moves with the newest. A pull that stops early (the hook let go or blocked) leaves
		// the mob flying, as ULTRAKILL leaves its enemy.
		Vec3 d = target.subtract(living.getBoundingBox().getCenter());
		double distance = d.length();
		double stop = living.getBbWidth() / 2.0 + 0.6;
		double speed = Math.min(PULL_SPEED, Math.max(0.0, distance - stop));
		living.setDeltaMovement(distance > 1.0E-3 ? d.scale(speed / distance) : Vec3.ZERO);
		living.needsSync = true;
		// carried, not falling
		living.resetFallDistance();
		// stunned meanwhile and until it has landed, as ULTRAKILL's husks (round 33)
		Knocked.pulled(living, player.level().getServer().getTickCount(), player);
	}

	/** MeleeWindups: a mob's melee hit on {@code player}'s V1 winds up, for {@code ms}. */
	public static void windup(final ServerPlayer player, final Mob mob, final int ms) {
		JsonObject m = ServerLink.type("windup");
		m.addProperty("id", mob.getId());
		m.addProperty("ms", ms);
		ServerLink.send(player, m);
		UKPassthrough.LOG.info("mob {} ({}) winds up a hit on {}'s V1: it lands in {} ms unless parried", mob.getId(), mob.getType().toShortString(), player.getPlainTextName(), ms);
	}

	/** Knocked: a light mob {@code player}'s V1 knocked into the air landed hard and died of it: ULTRAKILL's splatter there (round 33). */
	public static void splatted(final ServerPlayer player, final LivingEntity mob) {
		JsonObject m = ServerLink.type("splat");
		m.addProperty("id", mob.getId());
		ServerLink.send(player, m);
	}

	/** LivingEntityMixin: the player's own weapon hurt a mob while V1 drives. */
	public static void struck(final ServerPlayer player, final LivingEntity target, final float damage, final boolean dead, final ItemStack weapon) {
		String kind = weapon.is(ItemTags.SWORDS) ? "sword" : weapon.is(ItemTags.AXES) ? "axe" : weapon.is(Items.MACE) ? "mace" : weapon.is(ItemTags.SPEARS) ? "spear" : "tool";
		JsonObject m = ServerLink.type("strike");
		m.addProperty("id", target.getId());
		m.addProperty("dmg", damage);
		m.addProperty("dead", dead);
		m.addProperty("kind", kind);
		ServerLink.send(player, m);
		UKPassthrough.LOG.info("V1's {} ({}) hit mob {} for {}{}: goes to ULTRAKILL", kind, BuiltInRegistries.ITEM.getKey(weapon.getItem()), target.getId(), damage,
			dead ? ", killed it" : "");
	}

	/** LivingEntityMixin: a projectile {@code player}'s V1 boosted hurt a mob: ULTRAKILL's blood and "PROJECTILE BOOST" (round 20). */
	public static void boosted(final ServerPlayer player, final LivingEntity target, final float damage, final boolean dead) {
		JsonObject m = ServerLink.type("strike");
		m.addProperty("id", target.getId());
		m.addProperty("dmg", damage);
		m.addProperty("dead", dead);
		m.addProperty("kind", "boost");
		ServerLink.send(player, m);
		UKPassthrough.LOG.info("a boosted projectile hit mob {} for {}{}: goes to ULTRAKILL", target.getId(), damage, dead ? ", killed it" : "");
	}

	/**
	 * PlayerMixin: the player's damage, for its V1 ({"t":"hurt","amt":Minecraft health,"type","explosion","src":the entity that hit or
	 * -1,"proj":bool,"ptype":its kind,"nonlethal"}). The client scales it to V1's health by its settings.
	 */
	public static void hurtV1(final ServerPlayer player, final float amount, final String type, final boolean explosion, final Entity source, final boolean nonlethal) {
		JsonObject m = ServerLink.type("hurt");
		m.addProperty("amt", amount);
		m.addProperty("type", type);
		m.addProperty("explosion", explosion);
		m.addProperty("src", source == null ? -1 : source.getId());
		if (source instanceof Projectile p) {
			// it can still be parried for a moment (see Shots.cs): then a copy of it flies back
			m.addProperty("proj", true);
			m.addProperty("ptype", BuiltInRegistries.ENTITY_TYPE.getKey(p.getType()).toString());
		}

		if (nonlethal) {
			m.addProperty("nonlethal", true);
		}

		ServerLink.send(player, m);
	}

	/** LivingEntityMixin, RegenerationMobEffectMixin: the player's healing, for its V1 ({"t":"heal","amt":Minecraft health}). */
	public static void healV1(final ServerPlayer player, final float amount) {
		JsonObject m = ServerLink.type("heal");
		m.addProperty("amt", amount);
		ServerLink.send(player, m);
		UKPassthrough.LOG.info("player healing {} goes to {}'s V1", amount, player.getPlainTextName());
	}

	/** LivingEntityMixin and the rest: a push for {@code player}'s V1, in blocks a tick ({"t":"push","v":[x,y,z],"why"}). */
	public static void pushV1(final ServerPlayer player, final Vec3 v, final String why) {
		JsonObject m = ServerLink.type("push");
		m.add("v", ServerLink.array(v));
		m.addProperty("why", why);
		ServerLink.send(player, m);
	}
}
