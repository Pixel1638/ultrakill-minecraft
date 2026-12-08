package dev.ukmc.ukpassthrough.server;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.ukmc.ukpassthrough.UKPassthrough;
import dev.ukmc.ukpassthrough.mixin.LivingEntityInvoker;
import java.util.Locale;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * V1's deaths and comebacks on the server (round 34: the server's half of the client's Respawn and PlayerRules.onTotem, for whichever
 * player sent them). Steve never dies himself: V1 takes his damage.
 * <ul>
 * <li>{@code {"t":"died"}}: V1 died in ULTRAKILL (round 29, the user's request: "When v1 dies, you should drop all of your minecraft items like
 * in minecraft"). The player's items drop where it fell, as Minecraft drops them when a player dies: unless the keepInventory game rule
 * is on, curse of vanishing items vanish and the rest scatter on the ground. Experience is kept (the user's choice). With others on the
 * server, everyone reads how it died, as Minecraft says a player's death (round 34).</li>
 * <li>{@code {"t":"respawn"}}: V1 came back: the player goes where Minecraft itself would respawn it, its bed or respawn anchor if it has one (an
 * anchor uses a charge, as on a real respawn), otherwise the world spawn, in whatever dimension that is. The answer
 * ({@code {"t":"respawned","p":[x, y, z],"r":[yaw, pitch]}}) is where ULTRAKILL puts V1, once the ground there has arrived.</li>
 * <li>{@code {"t":"totem"}}: V1 would have died with a totem in the player's hand. Minecraft uses the totem as for a death (the item goes, the
 * totem's animation and sound, Regeneration II, Absorption II and Fire Resistance).</li>
 * <li>The void (round 33): a player in the void under the world while V1 drives dies there as Steve would ({@code {"t":"void"}} to its client,
 * at most once a second).</li>
 * </ul>
 * Server thread.
 */
public final class ServerRespawn {
    private ServerRespawn() {
    }

    static void onTotem(final ServerPlayer player) {
        boolean used = ((LivingEntityInvoker) player).ukpassthrough$useTotem(player.damageSources().generic());
        UKPassthrough.LOG.info("{}'s V1's totem of undying: {}", player.getPlainTextName(), used ? "used" : "none in the player's hands any more");
    }

    static void onDied(final ServerPlayer player) {
        // until V1 comes back, the player (standing where it fell) picks none of it up again: the client's "state" says so too, this is
        // for the moment between
        V1Players.of(player).dead = true;
        ServerLevel level = player.serverLevel();
        if (level.getGameRules().getBoolean(GameRules.RULE_SHOWDEATHMESSAGES) && level.getServer().getPlayerList().getPlayers().size() > 1) {
            Component message = player.getCombatTracker().getDeathMessage();
            level.getServer().getPlayerList().broadcastSystemMessage(message, false);
        }
        if (player.isCreative() || player.isSpectator()) {
            return;
        }
        if (level.getGameRules().getBoolean(GameRules.RULE_KEEPINVENTORY)) {
            UKPassthrough.LOG.info("V1 died: the keepInventory rule is on, {} keeps the items", player.getPlainTextName());
            return;
        }
        int stacks = 0;
        Inventory inventory = player.getInventory();
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            stacks += inventory.getItem(i).isEmpty() ? 0 : 1;
        }
        ((LivingEntityInvoker) player).ukpassthrough$dropEquipment();
        UKPassthrough.LOG.info(String.format(Locale.ROOT, "%s's V1 died: %d stacks dropped at %.1f %.1f %.1f in %s", player.getPlainTextName(), stacks, player.getX(), player.getY(),
            player.getZ(), level.dimension().location()));
    }

    static void onRespawn(final ServerPlayer player) {
        V1Players.of(player).dead = false;
        MinecraftServer server = player.server;
        ServerLevel targetLevel = server.getLevel(player.getRespawnDimension());
        if (targetLevel == null) {
            targetLevel = server.overworld();
        }
        BlockPos respawnPos = player.getRespawnPosition();
        float respawnAngle = player.getRespawnAngle();
        boolean respawnForced = player.isRespawnForced();

        Optional<Vec3> safePos = Optional.empty();
        if (respawnPos != null) {
            safePos = Player.findRespawnPositionAndUseSpawnBlock(targetLevel, respawnPos, respawnAngle, respawnForced, true);
        }

        Vec3 dest;
        float yaw;
        if (safePos.isPresent()) {
            dest = safePos.get();
            yaw = respawnAngle;
        } else {
            targetLevel = server.overworld();
            BlockPos sharedSpawn = targetLevel.getSharedSpawnPos();
            dest = new Vec3(sharedSpawn.getX() + 0.5, sharedSpawn.getY(), sharedSpawn.getZ() + 0.5);
            yaw = targetLevel.getSharedSpawnAngle();
        }

        player.teleportTo(targetLevel, dest.x, dest.y, dest.z, yaw, 0.0F);
        player.resetFallDistance();
        player.clearFire();
        UKPassthrough.LOG.info(String.format(Locale.ROOT, "%s's V1 respawns at %.1f %.1f %.1f in %s", player.getPlainTextName(), player.getX(), player.getY(), player.getZ(),
            player.serverLevel().dimension().location()));
        JsonObject answer = ServerLink.type("respawned");
        JsonArray p = new JsonArray();
        p.add(player.getX());
        p.add(player.getY());
        p.add(player.getZ());
        answer.add("p", p);
        JsonArray r = new JsonArray();
        r.add(Mth.positiveModulo(player.getYRot(), 360.0F));
        r.add(player.getXRot());
        answer.add("r", r);
        ServerLink.send(player, answer);
    }

    /** PlayerMixin: the void's damage on a player V1 drives. Its client says "void" to ULTRAKILL, once a second at most. */
    public static void fellOutOfWorld(final ServerPlayer player, final DamageSource source) {
        V1Players.V1 v1 = V1Players.of(player);
        int now = player.serverLevel().getServer().getTickCount();
        if (v1.dead || now - v1.lastVoidTick < 20) {
            return;
        }
        v1.lastVoidTick = now;
        player.getCombatTracker().recordDamage(source, 1000.0F);
        ServerLink.send(player, ServerLink.type("void"));
        UKPassthrough.LOG.info("{} fell out of the world: V1 dies, as Steve would", player.getPlainTextName());
    }
}
