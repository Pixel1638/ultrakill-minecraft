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
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.NeutralMob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.WrappedGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.ai.goal.target.TargetGoal;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/**
 * ULTRAKILL's own enemies (spawned with V1's Sandbox arm) and Minecraft's mobs fight each other (round 18, both ways: the user's
 * choice). Each player's ULTRAKILL sends its living enemies 20 times a second through that player's client ({"t":"ukenemies","e":[id,
 * x, y, z, width, height, ...]}, feet in blocks, ids its own) and each one has a {@link UkEnemy} here at that spot and size, owned by
 * that player (round 34: every player's ULTRAKILL has enemies of its own), which Minecraft's mobs can see, target and hit:
 * <ul>
 * <li>hostile mobs that hunt players get a goal for ULTRAKILL's enemies too, at the same priority ({@link HuntGoal}): one goes for
 * whichever is nearer, a player or an enemy it can see, and switches when the other is {@link #SWITCH_MARGIN} blocks nearer (unless
 * what it's after has just hurt it: then it fights back); neutral mobs such as endermen and piglins don't seek them out;</li>
 * <li>iron and snow golems go for them as for any monster;</li>
 * <li>a mob a ULTRAKILL enemy hurt fights back at it (the hit is that enemy's mob attack: ServerHits), or flees if it's passive;</li>
 * <li>what hurts one goes to its owner's client ({"t":"ukhurt","id":its id,"dmg":Minecraft damage,"by":the attacker,"explosion":bool,
 * "projectile":bool,"f":[push away from what hit it, blocks]}), and on to its ULTRAKILL as damage on that enemy. V1 fights them with
 * ULTRAKILL's own weapons there: a player's own hits here (a sword through the crosshair can't reach them anyway) don't count.</li>
 * <li>one another player's V1 is fighting stays when its owner goes far (a respawn, a walk) or leaves: it's handed to that player's
 * ULTRAKILL (round 36, {@link #tickHandovers}).</li>
 * </ul>
 * Server thread.
 */
public final class ServerUkEnemies {
	/** The enemies' entities by owner, then by the id the owner's ULTRAKILL gave them. */
	private static final Map<UUID, Map<Integer, UkEnemy>> BY_OWNER = new HashMap<>();
	/** Other players' enemies this far off (blocks) are drawn for a player (round 35): as other players' V1s (Puppets). */
	private static final double GHOST_RANGE = 128.0;
	/** A dead enemy's last look goes to the other players this long (ticks), for the burst of gore there. */
	private static final int DYING_TICKS = 10;

	/** An enemy that died in its owner's ULTRAKILL a moment ago: its entity's id, where, and its last look. */
	private record Dying(int entityId, UUID owner, ServerLevel level, Vec3 at, JsonObject look, int until) {
	}

	private static final List<Dying> DYING = new ArrayList<>();
	/** Each owner's enemies' looks that came since its last list ({@link #onLooks}). */
	private static final Map<UUID, Map<Integer, JsonObject>> LOOKS = new HashMap<>();
	/** A look older than this (ticks) isn't drawn for the others: its owner stopped sending them (no other V1 near it there). */
	private static final int LOOK_TICKS = 10;
	/** The players who were last sent a ghost list with something in it. */
	private static final Set<UUID> GHOSTS_SENT = new java.util.HashSet<>();
	/** Hostile mobs with a {@link HuntGoal}. */
	private static final Set<Mob> HUNTERS = Collections.newSetFromMap(new WeakHashMap<>());
	/** A hunting mob changes between V1 and an enemy when the other is this much nearer (blocks), not back and forth. */
	private static final double SWITCH_MARGIN = 3.0;
	/**
	 * Another player's V1 this near one of a player's enemies (blocks) is fighting it (round 36): the enemy stays awake in its owner's
	 * ULTRAKILL however far its owner goes ("watched"), and is handed to that player if its owner goes too far ({@link #tickHandovers}).
	 */
	private static final double WATCH_RANGE = 48.0;
	/**
	 * Its owner's V1 this far across (east-west or north-south) or up or down from a watched enemy: the enemy goes to the V1 watching it.
	 * Inside the 72 and 40 blocks past which the owner's ULTRAKILL puts its enemies to sleep (it has no blocks there).
	 */
	private static final double HANDOVER_ACROSS = 64.0;
	private static final double HANDOVER_UP_DOWN = 36.0;
	/** How often the watched enemies are worked out (ticks), and sent again when nothing changed. */
	private static final int WATCH_EVERY = 10;
	private static final int WATCH_AGAIN = 40;
	/** Each owner's watched enemies (its ULTRAKILL's ids) as last sent, and when. */
	private static final Map<UUID, Set<Integer>> WATCHED_SENT = new HashMap<>();
	private static final Map<UUID, Integer> WATCHED_AT = new HashMap<>();
	/** Enemies just handed to another player, by owner and id, until when their owner's lists aren't made entities again (ticks). */
	private static final Map<UUID, Map<Integer, Integer>> RELEASED = new HashMap<>();
	/** Development (demo 52's before-and-after): false is the old way, nothing watched or handed over. */
	public static volatile boolean handovers = true;
	/** A mob hurt by what it's after keeps at it this long (ticks), as Minecraft's fighting back does. */
	private static final int RETALIATE_TICKS = 100;

	private ServerUkEnemies() {
	}

	/** At load (UKPassthrough.onInitialize): hostile mobs' goal as they load. */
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

	/**
	 * {"t":"uklooks","look":[...]} (round 35): how {@code player}'s ULTRAKILL's enemies look, while other players' V1s are near
	 * ({@link #tickGhosts}); one that has just died comes once more, with "dead". Sent just before the list ({@link #onList}), in as
	 * many messages as it takes.
	 */
	static void onLooks(final ServerPlayer player, final JsonObject m) {
		Map<Integer, JsonObject> looks = LOOKS.computeIfAbsent(player.getUUID(), id -> new HashMap<>());
		for (com.google.gson.JsonElement l : m.getAsJsonArray("look")) {
			JsonObject o = l.getAsJsonObject();
			looks.put(o.get("id").getAsInt(), o);
		}
	}

	/**
	 * {@code player}'s ULTRAKILL's living enemies now ({"t":"ukenemies","e":[...],"fight":bool}). Since round 35 they come whatever its
	 * "fight Minecraft's mobs" setting ("fight" says it), each with the look that came just before it ({@link #onLooks}), if any.
	 */
	static void onList(final ServerPlayer player, final JsonObject m) {
		JsonArray e = m.getAsJsonArray("e");
		if (e == null) {
			return;
		}

		boolean fight = !m.has("fight") || m.get("fight").getAsBoolean();
		Map<Integer, JsonObject> fresh = LOOKS.remove(player.getUUID());
		Map<Integer, JsonObject> looks = fresh != null ? fresh : Map.of();
		int tick = player.level().getServer().getTickCount();
		// one just handed to another player isn't made again from a list sent before the owner's ULTRAKILL let it go (round 36)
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

		ServerLevel level = player.level();
		Map<Integer, UkEnemy> mine = BY_OWNER.computeIfAbsent(player.getUUID(), id -> new HashMap<>());
		for (Iterator<Map.Entry<Integer, UkEnemy>> i = mine.entrySet().iterator(); i.hasNext();) {
			Map.Entry<Integer, UkEnemy> entry = i.next();
			UkEnemy enemy = entry.getValue();
			if (!now.containsKey(entry.getKey()) || enemy.isRemoved() || enemy.level() != level) {
				JsonObject look = looks.get(entry.getKey());
				if (look != null && look.has("dead") && look.get("dead").getAsBoolean() && enemy.level() == level) {
					// it died there: the other players' copies of it burst into gore (Ghosts in their ULTRAKILLs)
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
				enemy = UkEnemy.type().create(level, EntitySpawnReason.TRIGGERED);
				if (enemy == null) {
					continue;
				}

				enemy.setOwner(player.getUUID());
				enemy.follow(id, d[1], d[2], d[3], (float) d[4], (float) d[5]);
				level.addFreshEntity(enemy);
				mine.put(id, enemy);
				UKPassthrough.LOG.info("{}'s ULTRAKILL enemy {} is in Minecraft as entity {}, {} by {} blocks at {}{}", player.getPlainTextName(), id, enemy.getId(),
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

	/**
	 * Every server tick (round 35): each player with the mod gets how the other players' ULTRAKILL enemies near it look ({"t":"ghosts",
	 * "g":[{"id":the enemy's entity here,"o":its owner's name,...its look}, ...]}), which its client passes to its ULTRAKILL to draw them
	 * (its mob list has their entities, which its V1's weapons hit: {@link #playerHit}). One that has just died comes with "dead" for a
	 * moment. An empty list once, after the last one goes.
	 */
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
		o.addProperty("o", owner == null ? "?" : owner.getPlainTextName());
		return o;
	}

	/**
	 * ServerHits: {@code player}'s V1 hit another player's ULTRAKILL enemy (its stand-in in the player's ULTRAKILL, round 35). The hit goes
	 * to the enemy's owner ({"t":"ukhurt",...,"player":true,"by":the player's entity}), whose ULTRAKILL takes it as damage on the enemy and
	 * has it go for that player; a kill there comes back ({@link #onKilled}). The owner's own V1 fights it with ULTRAKILL's weapons there.
	 */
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
		UKPassthrough.LOG.info("{}'s V1 hit {}'s ULTRAKILL enemy {} for {}{}: goes to {}'s ULTRAKILL", player.getPlainTextName(), owner.getPlainTextName(), enemy.ukId(),
			String.format(Locale.ROOT, "%.1f", damage), explosion ? " (explosion)" : "", owner.getPlainTextName());
	}

	/** {"t":"ukkilled","id":its id,"by":the player's entity}: another player's V1's hit killed {@code owner}'s enemy there: that player's kill. */
	static void onKilled(final ServerPlayer owner, final JsonObject m) {
		UkEnemy enemy = byUkId(owner, m.get("id").getAsInt());
		if (enemy == null || !(owner.level().getEntity(m.get("by").getAsInt()) instanceof ServerPlayer killer)) {
			return;
		}

		JsonObject k = ServerLink.type("ghostkill");
		k.addProperty("id", enemy.getId());
		ServerLink.send(killer, k);
		UKPassthrough.LOG.info("{}'s V1 killed {}'s ULTRAKILL enemy {}", killer.getPlainTextName(), owner.getPlainTextName(), enemy.ukId());
	}

	/** The player left: its ULTRAKILL's enemies go with it, but those another player's V1 is fighting go to that player (round 36). */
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

	/**
	 * Every {@link #WATCH_EVERY} ticks (round 36, the user's report: "when one player spawns an ultrakill enemy, if that player dies the
	 * enemy will disappear even if the other player is fighting the enemy"). Each player's ULTRAKILL has Minecraft's blocks only around
	 * its own V1, and puts its enemies to sleep (out of every game) once its V1 is 72 blocks away; a respawn at the world spawn took it
	 * that far in an instant. Now each owner hears which of its enemies another V1 is near ({"t":"watched","ids":[its ids]}), and its
	 * ULTRAKILL keeps those awake; one whose owner's V1 is then {@link #HANDOVER_ACROSS} blocks off goes to the nearest V1 watching it:
	 * that player's ULTRAKILL makes it from its look, with the health it had ({"t":"adopt","look":{...}}), and the owner's lets its own go
	 * ({"t":"release","id":its id}).
	 */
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
					release.addProperty("to", watcher.getPlainTextName());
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

	/** The nearest other player whose V1 drives and lives within {@link #WATCH_RANGE} of {@code enemy}, or null. */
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

	/** Why {@code owner}'s V1 is too far from its {@code enemy} to keep it, or null if it isn't. */
	private static String farFrom(final ServerPlayer owner, final UkEnemy enemy) {
		if (owner.level() != enemy.level()) {
			// another dimension: its ULTRAKILL brings its enemies along (round 32), and the list says so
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

	/** {@code to}'s ULTRAKILL makes {@code enemy} from its last look, as its own (its entity here comes with its next list). */
	private static void adopt(final ServerPlayer to, final UkEnemy enemy, final ServerPlayer from, final String why) {
		JsonObject look = enemy.look().deepCopy();
		look.remove("dead");
		if (enemy.level().getServer().getTickCount() - enemy.lookTick() > LOOK_TICKS) {
			// an old look (its owner stopped sending them): where its entity is now
			look.add("p", ServerLink.array(enemy.position()));
		}

		JsonObject m = ServerLink.type("adopt");
		m.add("look", look);
		m.addProperty("from", from.getPlainTextName());
		ServerLink.send(to, m);
		UKPassthrough.LOG.info("{}'s ULTRAKILL enemy {} ({}, health {}) goes to {}, whose V1 is {} blocks from it: {}", from.getPlainTextName(), enemy.ukId(),
			look.has("k") ? look.get("k").getAsString() : "?", look.has("hp") ? look.get("hp").getAsString() : "?", to.getPlainTextName(),
			String.format(Locale.ROOT, "%.1f", Math.sqrt(enemy.distanceToSqr(V1Players.feet(to) != null ? V1Players.feet(to) : to.position()))), why);
	}

	/** {@code owner}'s ULTRAKILL enemy {@code ukId}'s entity here, or null. */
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

	/** The nearest of ULTRAKILL's enemies {@code mob} sees within {@code range}, if it's nearer than any player it could go for. */
	static UkEnemy nearestFor(final Mob mob, final double range) {
		UkEnemy best = nearestSeen(mob, range);
		// whichever is nearer: a player nearer and in sight, and the mob's own goal for players has it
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

	/**
	 * Every half second: a hunting mob after a player goes for one of ULTRAKILL's enemies that's come {@link #SWITCH_MARGIN} nearer, and
	 * the other way round. Its running target goal carries on with the new target (Minecraft's target goals keep whatever the mob's
	 * target is while it's valid), so this doesn't fight Minecraft's own choice of goals.
	 */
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
		return e instanceof UkEnemy enemy ? "ULTRAKILL enemy " + enemy.ukId() : e instanceof Player p ? p.getPlainTextName() + "'s V1" : e.getType().toShortString() + " " + e.getId();
	}

	/**
	 * UkEnemy.hurtServer: on to its owner's client, and its ULTRAKILL. A player's hit here is a player as Steve's (round 37: his sword, axe,
	 * arrow, trident): "player", as another player's V1's hit is ({@link #playerHit}), so the enemy goes for that player.
	 */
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
			// round 38: Steve's, not another player's V1's (ULTRAKILL pushes the body of an enemy he kills only a little)
			m.addProperty("steve", true);
			m.addProperty("explosion", source.is(DamageTypeTags.IS_EXPLOSION));
			m.addProperty("projectile", source.is(DamageTypeTags.IS_PROJECTILE));
			m.add("f", ServerLink.array(away));
			ServerLink.send(owner, m);
			UKPassthrough.LOG.info("{} as Steve hit {}'s ULTRAKILL enemy {} for {}{}: goes to {}'s ULTRAKILL", steve.getPlainTextName(), owner.getPlainTextName(), enemy.ukId(),
				String.format(Locale.ROOT, "%.1f", amount), source.is(DamageTypeTags.IS_PROJECTILE) ? " (projectile)" : "", owner.getPlainTextName());
			return;
		}

		if (by instanceof Player) {
			return;
		}

		// away from what hit it, as Minecraft's knockback
		Entity from = source.getDirectEntity() != null ? source.getDirectEntity() : by;
		Vec3 away = enemy.position().subtract(from.position()).multiply(1.0, 0.0, 1.0);
		away = away.lengthSqr() < 1.0E-6 ? Vec3.ZERO : away.normalize().scale(0.4).add(0.0, 0.2, 0.0);
		boolean explosion = source.is(DamageTypeTags.IS_EXPLOSION);
		boolean projectile = source.is(DamageTypeTags.IS_PROJECTILE);
		JsonObject m = ServerLink.type("ukhurt");
		m.addProperty("id", enemy.ukId());
		// the owner's client takes its balance settings' share (round 30)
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
		UKPassthrough.LOG.info("{} {} hurt {}'s ULTRAKILL enemy {} for {}{}: goes to ULTRAKILL", by.getType().toShortString(), by.getId(), owner.getPlainTextName(), enemy.ukId(),
			String.format(Locale.ROOT, "%.1f", amount), explosion ? " (explosion)" : projectile ? " (projectile)" : "");
	}

	/**
	 * A hostile mob's goal for ULTRAKILL's enemies, beside its goal for players and at its priority (so neither takes over from the
	 * other once it has a target, as two of Minecraft's own wouldn't): it picks the nearest it sees, if nearer than any player.
	 */
	static final class HuntGoal extends TargetGoal {
		private UkEnemy found;

		private HuntGoal(final Mob mob) {
			super(mob, true);
			this.setFlags(java.util.EnumSet.of(Flag.TARGET));
		}

		/** For a hostile mob that hunts players (Minecraft's own goal for them says at what priority), as it loads. */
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
			// as often as Minecraft's own looks for a player (NearestAttackableTargetGoal: 1 in 10 ticks on average)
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
