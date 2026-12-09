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
import net.minecraft.world.phys.Vec3;

public final class ServerRespawn {
    private ServerRespawn() {
    }

    static void onTotem(final ServerPlayer player) {
        boolean used = ((LivingEntityInvoker) player).ukpassthrough$useTotem(player.damageSources().generic());
        UKPassthrough.LOG.info("{}'s V1's totem of undying: {}", player.getName().getString(), used ? "used" : "none in the player's hands any more");
    }

    static void onDied(final ServerPlayer player) {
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
            UKPassthrough.LOG.info("V1 died: the keepInventory rule is on, {} keeps the items", player.getName().getString());
            return;
        }
        int stacks = 0;
        Inventory inventory = player.getInventory();
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            stacks += inventory.getItem(i).isEmpty() ? 0 : 1;
        }
        ((LivingEntityInvoker) player).ukpassthrough$dropEquipment();
        UKPassthrough.LOG.info(String.format(Locale.ROOT, "%s's V1 died: %d stacks dropped at %.1f %.1f %.1f in %s", player.getName().getString(), stacks, player.getX(), player.getY(),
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
        UKPassthrough.LOG.info(String.format(Locale.ROOT, "%s's V1 respawns at %.1f %.1f %.1f in %s", player.getName().getString(), player.getX(), player.getY(), player.getZ(),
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

    public static void fellOutOfWorld(final ServerPlayer player, final DamageSource source) {
        V1Players.V1 v1 = V1Players.of(player);
        int now = player.serverLevel().getServer().getTickCount();
        if (v1.dead || now - v1.lastVoidTick < 20) {
            return;
        }
        v1.lastVoidTick = now;
        player.getCombatTracker().recordDamage(source, 1000.0F);
        ServerLink.send(player, ServerLink.type("void"));
        UKPassthrough.LOG.info("{} fell out of the world: V1 dies, as Steve would", player.getName().getString());
    }
}
