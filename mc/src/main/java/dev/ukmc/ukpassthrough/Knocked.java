package dev.ukmc.ukpassthrough;

import dev.ukmc.ukpassthrough.server.ServerHits;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ambient.Bat;
import net.minecraft.world.entity.animal.Bee;
import net.minecraft.world.entity.animal.Parrot;
import net.minecraft.world.entity.animal.allay.Allay;
import net.minecraft.world.entity.monster.Blaze;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.Ghast;
import net.minecraft.world.entity.monster.Phantom;
import net.minecraft.world.entity.monster.Vex;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.HayBlock;
import net.minecraft.world.level.block.HoneyBlock;
import net.minecraft.world.level.block.PowderSnowBlock;
import net.minecraft.world.level.block.SlimeBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

public final class Knocked {
	public static final double HEAVY_VOLUME = 2.0;
	public static final double SPLAT_SPEED = 1.1;
	private static final double LEAST_PUSH = 0.3;
	private static final int STUN_AFTER = 15;
	private static final int GROUNDED_FOR = 10;
	private static final int LONGEST = 300;
	private static final Map<Integer, State> WATCHED = new HashMap<>();
	private static final double AIRBORNE_RANGE = 52.0;
	private static volatile Set<Integer> airborne = Set.of();
	public static volatile boolean enabled = true;

	private static final class State {
		final LivingEntity mob;
		ServerPlayer by;
		int since;
		boolean airborne;
		double vy;
		boolean pulled;
		int stunUntil = -1;

		State(final LivingEntity mob, final int since) {
			this.mob = mob;
			this.since = since;
		}
	}

	private Knocked() {
	}

	public static void pushed(final LivingEntity mob, final Vec3 push, final int now, final ServerPlayer by) {
		if (!enabled || push.length() < LEAST_PUSH) {
			return;
		}

		State s = WATCHED.computeIfAbsent(mob.getId(), id -> new State(mob, now));
		s.by = by;
		s.since = now;
		s.vy = mob.getDeltaMovement().y;
	}

	public static void pulled(final LivingEntity mob, final int now, final ServerPlayer by) {
		if (!enabled) {
			return;
		}

		State s = WATCHED.computeIfAbsent(mob.getId(), id -> new State(mob, now));
		s.by = by;
		s.since = now;
		s.vy = mob.getDeltaMovement().y;
		s.stunUntil = -1;
		if (!s.pulled) {
			s.pulled = true;
			if (mob instanceof Mob m) {
				stun(m);
			}
		}
	}

	public static boolean stunned(final Mob mob) {
		State s = WATCHED.get(mob.getId());
		return s != null && s.pulled && s.mob == mob;
	}

	private static void stun(final Mob mob) {
		mob.getNavigation().stop();
		mob.setZza(0.0F);
		mob.setXxa(0.0F);
		mob.setSpeed(0.0F);
		mob.setJumping(false);
		if (mob instanceof Creeper creeper) {
			creeper.setSwellDir(-1);
		}

		if (MeleeWindups.interrupted(mob.getId())) {
			UKPassthrough.LOG.info("mob {} pulled by the Whiplash: its hit on V1 won't land", mob.getId());
		}
	}

	public static boolean inAir(final int id) {
		return airborne.contains(id);
	}

	public static void setAirborne(final Set<Integer> ids) {
		airborne = ids;
	}

	public static Set<Integer> airborneNear(final ServerPlayer player) {
		Set<Integer> now = new HashSet<>();
		for (LivingEntity e : player.level().getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(AIRBORNE_RANGE), e -> !(e instanceof Player))) {
			if (!e.onGround() && !e.isInWater() && !e.isInLava() && !e.isPassenger() && !e.onClimbable() && !flies(e) && !e.isDeadOrDying()) {
				now.add(e.getId());
			}
		}

		return now;
	}

	public static void tick(final MinecraftServer server) {
		if (WATCHED.isEmpty()) {
			return;
		}

		int now = server.getTickCount();
		for (Iterator<State> i = WATCHED.values().iterator(); i.hasNext();) {
			State s = i.next();
			LivingEntity mob = s.mob;
			if (!mob.isAlive() || mob.isRemoved() || now - s.since > LONGEST || !(mob.level() instanceof ServerLevel level)) {
				i.remove();
				continue;
			}

			if (mob.isInWater() || mob.isInLava() || mob.isPassenger() || mob.onClimbable()) {
				s.airborne = false;
				if (!s.pulled || landed(s, now)) {
					i.remove();
				}

				continue;
			}

			if (!mob.onGround()) {
				s.airborne = true;
				s.vy = mob.getDeltaMovement().y;
				continue;
			}

			boolean justLanded = s.airborne;
			s.airborne = false;
			if (justLanded && -s.vy >= SPLAT_SPEED && splatters(level, mob)) {
				splat(level, mob, -s.vy, s.by != null && !s.by.isRemoved() ? s.by : null);
				i.remove();
			} else if (s.pulled ? landed(s, now) : justLanded || now - s.since > GROUNDED_FOR) {
				i.remove();
			}
		}
	}

	private static boolean landed(final State s, final int now) {
		if (s.stunUntil < 0) {
			s.stunUntil = now + STUN_AFTER;
		}

		return now >= s.stunUntil;
	}

	private static boolean splatters(final ServerLevel level, final LivingEntity mob) {
		double volume = mob.getBbWidth() * mob.getBbWidth() * mob.getBbHeight();
		if (volume >= HEAVY_VOLUME || mob.isNoGravity() || flies(mob)) {
			return false;
		}

		BlockState below = level.getBlockState(mob.getOnPos());
		return !(below.getBlock() instanceof SlimeBlock || below.getBlock() instanceof HoneyBlock || below.getBlock() instanceof HayBlock
			|| below.getBlock() instanceof BedBlock || below.getBlock() instanceof PowderSnowBlock);
	}

	public static boolean flies(final LivingEntity mob) {
		return mob.isNoGravity() || mob instanceof Ghast || mob instanceof Phantom || mob instanceof Vex || mob instanceof Bat
			|| mob instanceof Bee || mob instanceof Parrot || mob instanceof Allay || mob instanceof Blaze;
	}

	private static void splat(final ServerLevel level, final LivingEntity mob, final double speed, final ServerPlayer player) {
		DamageSource fall = new DamageSource(level.registryAccess().lookupOrThrow(Registries.DAMAGE_TYPE).getOrThrow(DamageTypes.FALL), player);
		mob.invulnerableTime = 0;
		mob.hurt(fall, 1.0E6F);
		boolean dead = mob.isDeadOrDying();
		UKPassthrough.LOG.info("mob {} ({}) landed at {} blocks a tick after V1 knocked it about: {}", mob.getId(), mob.getType().toShortString(),
			String.format(Locale.ROOT, "%.2f", speed), dead ? "splattered" : "it didn't die (it takes no falls)");
		if (dead && player != null) {
			ServerHits.splatted(player, mob);
		}
	}
}
