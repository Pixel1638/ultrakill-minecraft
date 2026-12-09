package dev.ukmc.ukpassthrough.server;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.ukmc.ukpassthrough.UKPassthrough;
import dev.ukmc.ukpassthrough.UkEnemy;
import dev.ukmc.ukpassthrough.mixin.MobAccessor;
import dev.ukmc.ukpassthrough.mixin.NearestAttackableTargetGoalAccessor;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.NeutralMob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.WrappedGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.ai.goal.target.TargetGoal;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

public final class ServerUkEnemies {
	private static final Map<UUID, Map<Integer, UkEnemy>> BY_OWNER = new HashMap<>();
	private static final double GHOST_RANGE = 128.0;
	private static final int DYING_TICKS = 10;

	private record Dying(int entityId, UUID owner, ServerLevel level, Vec3 at, JsonObject look, int until) {
	}

	private static final List<Dying> DYING = new ArrayList<>();
	private static final Map<UUID, Map<Integer, JsonObject>> LOOKS = new HashMap<>();
	private static final int LOOK_TICKS = 10;
	private static final Set<UUID> GHOSTS_SENT = new java.util.HashSet<>();
	private static final Set<Mob> HUNTERS = Collections.newSetFromMap(new WeakHashMap<>());
	private static final double SWITCH_MARGIN = 3.0;
	private static final double WATCH_RANGE = 48.0;
	private static final double HANDOVER_ACROSS = 64.0;
	private static final double HANDOVER_UP_DOWN = 36.0;
	private static final int WATCH_EVERY = 10;
	private static final int WATCH_AGAIN = 40;
	private static final Map<UUID, Set<Integer>> WATCHED_SENT = new HashMap<>();
	private static final Map<UUID, Integer> WATCHED_AT = new HashMap<>();
	private static final Map<UUID, Map<Integer, Integer>> RELEASED = new HashMap<>();
	public static volatile boolean handovers = true;
	private static final int RETALIATE_TICKS = 100;

	private ServerUkEnemies() {
	}

	public static void register() {
		ServerTickEvents.END_SERVER_TICK.register(ServerUkEnemies::retarget);
		ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> {
			if (entity instanceof Mob mob) {
				HuntGoal.add(mob);
			}
		});
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
			BY_OWNER.clear();
			LOOKS.clear();
			DYING.clear();
			GHOSTS_SENT.clear();
			WATCHED_SENT.clear();
			WATCHED_AT.clear();
			RELEASED.clear();
		});
	}

	static void onLooks(final ServerPlayer player, final JsonObject m) {
		Map<Integer, JsonObject> looks = LOOKS.computeIfAbsent(player.getUUID(), id -> new HashMap<>());
		for (com.google.gson.JsonElement l : m.getAsJsonArray("look")) {
			JsonObject o = l.getAsJsonObject();
			looks.put(o.get("id").getAsInt(), o);
		}
	}

	static void onList(final ServerPlayer player, final JsonObject m) {
		JsonArray e = m.getAsJsonArray("e");
		if (e == null) {
			return;
		}

		boolean fight = !m.has("fight") || m.get("fight").getAsBoolean();
		Map<Integer, JsonObject> fresh = LOOKS.remove(player.getUUID());
		Map<Integer, JsonObject> looks = fresh != null ? fresh : Map.of();
		int tick = player.level().getServer().getTickCount();
		Map<Integer, Integer> released = RELEASED.get(player.getUUID());
		if (released != null) {
			released.values().removeIf(until -> tick > until);
		}

		Map<Integer, double[]> now = new HashMap<>();
		for (int i = 0; i + 5 < e.size(); i += 6) {
			double[] d = {e.get(i).getAsDouble(), e.get(i + 1).getAsDouble(), e.get(i + 2).getAsDouble(), e.get(i + 3).getAsDouble(), e.get(i + 4).getAsDouble(),
				e.get(i + 5).getAsDouble()};
			if (released == null || !released.containsKey((int) d[0])) {
				now.put((int) d[0], d);
			}
		}

		ServerLevel level = player.serverLevel();
		Map<Integer, UkEnemy> mine = BY_OWNER.computeIfAbsent(player.getUUID(), id -> new HashMap<>());
		for (Iterator<Map.Entry<Integer, UkEnemy>> i = mine.entrySet().iterator(); i.hasNext();) {
			Map.Entry<Integer, UkEnemy> entry = i.next();
			UkEnemy enemy = entry.getValue();
			if (!now.containsKey(entry.getKey()) || enemy.isRemoved() || enemy.level() != level) {
				JsonObject look = looks.get(entry.getKey());
				if (look != null && look.has("dead") && look.get("dead").getAsBoolean() && enemy.level() == level) {
					DYING.add(new Dying(enemy.getId(), player.getUUID(), level, enemy.position(), look, level.getServer().getTickCount() + DYING_TICKS));
				}

				enemy.discard();
				i.remove();
			}
		}

		for (double[] d : now.values()) {
			int id = (int) d[0];
			UkEnemy enemy = mine.get(id);
			if (enemy == null) {
				enemy = UkEnemy.type().create(level, null, null, player.blockPosition(), MobSpawnType.TRIGGERED, false, false);
				if (enemy == null) {
					continue;
				}

				enemy.setOwner(player.getUUID());
				enemy.follow(id, d[1], d[2], d[3], (float) d[4], (float) d[5]);
				level.addFreshEntity(enemy);
				mine.put(id, enemy);
				UKPassthrough.LOG.info("{}'s ULTRAKILL enemy {} is in Minecraft as entity {}, {} by {} blocks at {}{}", player.getName().getString(), id, enemy.getId(),
					String.format(Locale.ROOT, "%.1f", d[4]), String.format(Locale.ROOT, "%.1f", d[5]), String.format(Locale.ROOT, "%.1f %.1f %.1f", d[1], d[2], d[3]),
					fight ? "" : " (Minecraft's mobs leave it alone)");
			} else {
				enemy.follow(id, d[1], d[2], d[3], (float) d[4], (float) d[5]);
			}

			enemy.setFights(fight);
			JsonObject look = looks.get(id);
			if (look != null) {
				enemy.setLook(look, tick);
			}
		}
	}

	static void tickGhosts(final MinecraftServer server) {
		int tick = server.getTickCount();
		DYING.removeIf(d -> tick > d.until());
		if (!any() && DYING.isEmpty() && GHOSTS_SENT.isEmpty()) {
			return;
		}

		for (ServerPlayer to : server.getPlayerList().getPlayers()) {
			if (!ServerLink.modded(to)) {
				continue;
			}

			JsonArray list = new JsonArray();
			for (Map.Entry<UUID, Map<Integer, UkEnemy>> owned : BY_OWNER.entrySet()) {
				if (owned.getKey().equals(to.getUUID())) {
					continue;
				}

				ServerPlayer owner = server.getPlayerList().getPlayer(owned.getKey());
				for (UkEnemy enemy : owned.getValue().values()) {
					if (enemy.look() != null && tick - enemy.lookTick() <= LOOK_TICKS && enemy.isAlive() && enemy.level() == to.level()
						&& enemy.distanceToSqr(to) <= GHOST_RANGE * GHOST_RANGE) {
						list.add(ghost(enemy.getId(), owner, enemy.look()));
					}
				}
			}

			for (Dying d : DYING) {
				if (!d.owner().equals(to.getUUID()) && d.level() == to.level() && d.at().distanceToSqr(to.position()) <= GHOST_RANGE * GHOST_RANGE) {
					list.add(ghost(d.entityId(), server.getPlayerList().getPlayer(d.owner()), d.look()));
				}
			}

			if (list.isEmpty() && !GHOSTS_SENT.contains(to.getUUID())) {
				continue;
			}

			JsonObject m = ServerLink.type("ghosts");
			m.add("g", list);
			ServerLink.send(to, m);
			if (list.isEmpty()) {
				GHOSTS_SENT.remove(to.getUUID());
			} else {
				GHOSTS_SENT.add(to.getUUID());
			}
		}
	}

	private static JsonObject ghost(final int entityId, final ServerPlayer owner, final JsonObject look) {
		JsonObject o = look.deepCopy();
		o.addProperty("id", entityId);
		o.addProperty("o", owner == null ? "?" : owner.getName().getString());
		return o;
	}

	static void playerHit(final ServerPlayer player, final UkEnemy enemy, final float damage, final boolean explosion, final Vec3 push, final JsonObject result) {
		ServerPlayer owner = enemy.owner() == null ? null : player.level().getServer().getPlayerList().getPlayer(enemy.owner());
		result.addProperty("hp", enemy.getHealth());
		result.addProperty("dead", false);
		if (owner == null || owner == player) {
			return;
		}

		JsonObject m = ServerLink.type("ukhurt");
		m.addProperty("id", enemy.ukId());
		m.addProperty("dmg", damage);
		m.addProperty("by", player.getId());
		m.addProperty("player", true);
		m.addProperty("explosion", explosion);
		m.addProperty("projectile", false);
		m.add("f", ServerLink.array(push));
		ServerLink.send(owner, m);
		UKPassthrough.LOG.info("{}'s V1 hit {}'s ULTRAKILL enemy {} for {}{}: goes to {}'s ULTRAKILL", player.getName().getString(), owner.getName().getString(), enemy.ukId(),
			String.format(Locale.ROOT, "%.1f", damage), explosion ? " (explosion)" : "", owner.getName().getString());
	}

	static void onKilled(final ServerPlayer owner, final JsonObject m) {
		UkEnemy enemy = byUkId(owner, m.get("id").getAsInt());
		if (enemy == null || !(owner.level().getEntity(m.get("by").getAsInt()) instanceof ServerPlayer killer)) {
			return;
		}

		JsonObject k = ServerLink.type("ghostkill");
		k.addProperty("id", enemy.getId());
		ServerLink.send(killer, k);
		UKPassthrough.LOG.info("{}'s V1 killed {}'s ULTRAKILL enemy {}", killer.getName().getString(), owner.getName().getString(), enemy.ukId());
	}

	static void ownerLeft(final ServerPlayer player) {
		LOOKS.remove(player.getUUID());
		WATCHED_SENT.remove(player.getUUID());
		WATCHED_AT.remove(player.getUUID());
		RELEASED.remove(player.getUUID());
Map<Integer, UkEnemy> mine = BY_OWNER.remove(player.getUUID());
if (mine == null) {
return;
}
for (UkEnemy enemy : mine.values()) {
ServerPlayer watcher = handovers && enemy.isAlive() ? watcher(player.level().getServer(), enemy, player) : null;
if (watcher != null && enemy.look() != null) {
adopt(watcher, enemy, player, "its owner left");
}
enemy.discard();
}
}
static void tickHandovers(final MinecraftServer server) {
int tick = server.getTickCount();
if (tick % WATCH_EVERY != 0 || (BY_OWNER.isEmpty() && WATCHED_SENT.isEmpty())) {
return;
}
for (Map.Entry<UUID, Map<Integer, UkEnemy>> owned : new ArrayList<>(BY_OWNER.entrySet())) {
ServerPlayer owner = server.getPlayerList().getPlayer(owned.getKey());
if (owner == null) {
continue;
}
Set<Integer> watched = new java.util.HashSet<>();
for (Iterator<Map.Entry<Integer, UkEnemy>> i = owned.getValue().entrySet().iterator(); i.hasNext();) {
Map.Entry<Integer, UkEnemy> entry = i.next();
UkEnemy enemy = entry.getValue();
ServerPlayer watcher = handovers && enemy.isAlive() && !enemy.isRemoved() ? watcher(server, enemy, owner) : null;
if (watcher == null) {
continue;
}
String far = farFrom(owner, enemy);
if (far != null && enemy.look() != null) {
adopt(watcher, enemy, owner, far);
JsonObject release = ServerLink.type("release");
release.addProperty("id", entry.getKey());
release.addProperty("to", watcher.getName().getString());
ServerLink.send(owner, release);
RELEASED.computeIfAbsent(owner.getUUID(), id -> new HashMap<>()).put(entry.getKey(), tick + 40);
enemy.discard();
i.remove();
} else {
watched.add(entry.getKey());
}
}
Set<Integer> sent = WATCHED_SENT.get(owner.getUUID());
if (!watched.equals(sent == null ? Set.of() : sent) || (!watched.isEmpty() && tick - WATCHED_AT.getOrDefault(owner.getUUID(), 0) >= WATCH_AGAIN)) {
WATCHED_SENT.put(owner.getUUID(), watched);
WATCHED_AT.put(owner.getUUID(), tick);
JsonObject m = ServerLink.type("watched");
JsonArray ids = new JsonArray();
watched.forEach(ids::add);
m.add("ids", ids);
ServerLink.send(owner, m);
}
}
}
private static ServerPlayer watcher(final MinecraftServer server, final UkEnemy enemy, final ServerPlayer owner) {
ServerPlayer best = null;
double bestDistance = WATCH_RANGE * WATCH_RANGE;
for (ServerPlayer p : server.getPlayerList().getPlayers()) {
if (p == owner || p.level() != enemy.level() || !p.isAlive() || p.isSpectator() || !ServerLink.modded(p) || !V1Players.driving(p) || V1Players.dead(p)) {
continue;
}
Vec3 feet = V1Players.feet(p);
double d = enemy.distanceToSqr(feet != null ? feet : p.position());
if (d < bestDistance) {
best = p;
bestDistance = d;
}
}
return best;
}
private static String farFrom(final ServerPlayer owner, final UkEnemy enemy) {
if (owner.level() != enemy.level()) {
return null;
}
Vec3 feet = V1Players.feet(owner);
Vec3 at = feet != null ? feet : owner.position();
double across = Math.max(Math.abs(at.x - enemy.getX()), Math.abs(at.z - enemy.getZ()));
double upDown = Math.abs(at.y - enemy.getY());
return across > HANDOVER_ACROSS || upDown > HANDOVER_UP_DOWN
? String.format(Locale.ROOT, "its owner's V1 is %.0f blocks across and %.0f up or down from it", across, upDown)
: null;
}
private static void adopt(final ServerPlayer to, final UkEnemy enemy, final ServerPlayer from, final String why) {
JsonObject look = enemy.look().deepCopy();
look.remove("dead");
if (enemy.level().getServer().getTickCount() - enemy.lookTick() > LOOK_TICKS) {
look.add("p", ServerLink.array(enemy.position()));
}
JsonObject m = ServerLink.type("adopt");
m.add("look", look);
m.addProperty("from", from.getName().getString());
ServerLink.send(to, m);
UKPassthrough.LOG.info("{}'s ULTRAKILL enemy {} ({}, health {}) goes to {}, whose V1 is {} blocks from it: {}", from.getName().getString(), enemy.ukId(),
look.has("k") ? look.get("k").getAsString() : "?", look.has("hp") ? look.get("hp").getAsString() : "?", to.getName().getString(),
String.format(Locale.ROOT, "%.1f", Math.sqrt(enemy.distanceToSqr(V1Players.feet(to) != null ? V1Players.feet(to) : to.position()))), why);
}
static UkEnemy byUkId(final ServerPlayer owner, final int ukId) {
Map<Integer, UkEnemy> mine = BY_OWNER.get(owner.getUUID());
UkEnemy enemy = mine == null ? null : mine.get(ukId);
return enemy == null || enemy.isRemoved() ? null : enemy;
}
private static boolean any() {
for (Map<Integer, UkEnemy> mine : BY_OWNER.values()) {
if (!mine.isEmpty()) {
return true;
}
}
return false;
}
static UkEnemy nearestFor(final Mob mob, final double range) {
UkEnemy best = nearestSeen(mob, range);
Player player = best == null ? null : nearestPlayerSeen(mob, range);
return player != null && mob.distanceToSqr(player) < mob.distanceToSqr(best) ? null : best;
}
private static UkEnemy nearestSeen(final Mob mob, final double range) {
UkEnemy best = null;
double bestDistance = range * range;
for (Map<Integer, UkEnemy> mine : BY_OWNER.values()) {
for (UkEnemy enemy : mine.values()) {
double d = mob.distanceToSqr(enemy);
if (d < bestDistance && enemy.isAlive() && enemy.fights() && enemy.level() == mob.level() && mob.getSensing().hasLineOfSight(enemy)) {
best = enemy;
bestDistance = d;
}
}
}
return best;
}
private static Player nearestPlayerSeen(final Mob mob, final double range) {
Player best = null;
double bestDistance = range * range;
for (Player player : mob.level().players()) {
double d = mob.distanceToSqr(player);
if (d < bestDistance && player.isAlive() && !player.isSpectator() && !player.isCreative() && mob.getSensing().hasLineOfSight(player)) {
best = player;
bestDistance = d;
}
}
return best;
}
private static void retarget(final MinecraftServer server) {
if (!any() || server.getTickCount() % 10 != 0) {
return;
}
for (Mob mob : new ArrayList<>(HUNTERS)) {
LivingEntity target = mob.getTarget();
if (!mob.isAlive() || target == null || !target.isAlive()
|| (target == mob.getLastHurtByMob() && mob.tickCount - mob.getLastHurtByMobTimestamp() < RETALIATE_TICKS)) {
continue;
}
double range = mob.getAttributeValue(Attributes.FOLLOW_RANGE);
LivingEntity other = target instanceof Player ? nearestSeen(mob, range) : target instanceof UkEnemy ? nearestPlayerSeen(mob, range) : null;
if (other != null && mob.distanceTo(other) + SWITCH_MARGIN < mob.distanceTo(target)) {
mob.setTarget(other);
UKPassthrough.LOG.info("mob {} ({}) turns to {}: nearer than {}", mob.getId(), mob.getType().toShortString(), describe(other), describe(target));
}
}
}
private static String describe(final LivingEntity e) {
return e instanceof UkEnemy enemy ? "ULTRAKILL enemy " + enemy.ukId() : e instanceof Player p ? p.getName().getString() + "'s V1" : e.getType().toShortString() + " " + e.getId();
}
public static void hurt(final UkEnemy enemy, final DamageSource source, final float amount) {
Entity by = source.getEntity();
ServerPlayer owner = enemy.owner() == null ? null : enemy.level().getServer().getPlayerList().getPlayer(enemy.owner());
if (owner == null) {
return;
}
if (by instanceof ServerPlayer steve) {
Entity from = source.getDirectEntity() != null ? source.getDirectEntity() : steve;
Vec3 away = enemy.position().subtract(from.position()).multiply(1.0, 0.0, 1.0);
away = away.lengthSqr() < 1.0E-6 ? Vec3.ZERO : away.normalize().scale(0.4).add(0.0, 0.2, 0.0);
JsonObject m = ServerLink.type("ukhurt");
m.addProperty("id", enemy.ukId());
m.addProperty("dmg", amount);
m.addProperty("by", steve.getId());
m.addProperty("player", true);
m.addProperty("steve", true);
m.addProperty("explosion", source.is(DamageTypeTags.IS_EXPLOSION));
m.addProperty("projectile", source.is(DamageTypeTags.IS_PROJECTILE));
m.add("f", ServerLink.array(away));
ServerLink.send(owner, m);
UKPassthrough.LOG.info("{} as Steve hit {}'s ULTRAKILL enemy {} for {}{}: goes to {}'s ULTRAKILL", steve.getName().getString(), owner.getName().getString(), enemy.ukId(),
String.format(Locale.ROOT, "%.1f", amount), source.is(DamageTypeTags.IS_PROJECTILE) ? " (projectile)" : "", owner.getName().getString());
return;
}
if (by instanceof Player) {
return;
}
Entity from = source.getDirectEntity() != null ? source.getDirectEntity() : by;
Vec3 away = enemy.position().subtract(from.position()).multiply(1.0, 0.0, 1.0);
away = away.lengthSqr() < 1.0E-6 ? Vec3.ZERO : away.normalize().scale(0.4).add(0.0, 0.2, 0.0);
boolean explosion = source.is(DamageTypeTags.IS_EXPLOSION);
boolean projectile = source.is(DamageTypeTags.IS_PROJECTILE);
JsonObject m = ServerLink.type("ukhurt");
m.addProperty("id", enemy.ukId());
m.addProperty("dmg", amount);
m.addProperty("by", by.getId());
m.addProperty("explosion", explosion);
m.addProperty("projectile", projectile);
JsonArray f = new JsonArray();
f.add(away.x);
f.add(away.y);
f.add(away.z);
m.add("f", f);
ServerLink.send(owner, m);
UKPassthrough.LOG.info("{} {} hurt {}'s ULTRAKILL enemy {} for {}{}: goes to ULTRAKILL", by.getType().toShortString(), by.getId(), owner.getName().getString(), enemy.ukId(),
String.format(Locale.ROOT, "%.1f", amount), explosion ? " (explosion)" : projectile ? " (projectile)" : "");
}
static final class HuntGoal extends TargetGoal {
private UkEnemy found;
private HuntGoal(final Mob mob) {
super(mob, true);
this.setFlags(java.util.EnumSet.of(Flag.TARGET));
}
static void add(final Mob mob) {
if (!(mob instanceof Enemy) || mob instanceof NeutralMob || mob instanceof UkEnemy) {
return;
}
int priority = -1;
for (WrappedGoal g : ((MobAccessor) mob).ukpassthrough$targetSelector().getAvailableGoals()) {
if (g.getGoal() instanceof HuntGoal) {
return;
}
if (g.getGoal() instanceof NearestAttackableTargetGoal<?> goal && Player.class.isAssignableFrom(((NearestAttackableTargetGoalAccessor) goal).ukpassthrough$targetType())) {
priority = priority < 0 ? g.getPriority() : Math.min(priority, g.getPriority());
}
}
if (priority >= 0) {
((MobAccessor) mob).ukpassthrough$targetSelector().addGoal(priority, new HuntGoal(mob));
HUNTERS.add(mob);
}
}
@Override
public boolean canUse() {
if (!any() || this.mob.getRandom().nextInt(reducedTickDelay(10)) != 0) {
return false;
}
this.found = nearestFor(this.mob, this.getFollowDistance());
return this.found != null;
}
@Override
public void start() {
this.mob.setTarget(this.found);
UKPassthrough.LOG.info("mob {} ({}) goes for ULTRAKILL enemy {}", this.mob.getId(), this.mob.getType().toShortString(), this.found.ukId());
super.start();
}
@Override
public boolean canContinueToUse() {
LivingEntity target = this.mob.getTarget();
return target instanceof UkEnemy && super.canContinueToUse();
}
}
}
