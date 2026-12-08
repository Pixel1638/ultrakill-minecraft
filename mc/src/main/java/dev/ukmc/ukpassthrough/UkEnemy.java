package dev.ukmc.ukpassthrough;

import dev.ukmc.ukpassthrough.server.ServerUkEnemies;
import dev.ukmc.ukpassthrough.server.V1Players;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricEntityTypeBuilder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

public final class UkEnemy extends PathfinderMob implements Enemy {
    public static final ResourceLocation ID = new ResourceLocation(UKPassthrough.ID, "ultrakill_enemy");
    private static final EntityDataAccessor<Float> WIDTH = SynchedEntityData.defineId(UkEnemy.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> HEIGHT = SynchedEntityData.defineId(UkEnemy.class, EntityDataSerializers.FLOAT);
    private static final int HURT_COOLDOWN = 10;
    private static EntityType<UkEnemy> type;

    private int ukId;
    private java.util.UUID owner;
    private int lastSeen;
    private boolean fights = true;
    private com.google.gson.JsonObject look;
    private int lookTick;
    private int lastHurtTick = -HURT_COOLDOWN;
    private float lastHurtAmount;

    public UkEnemy(final EntityType<? extends UkEnemy> type, final Level level) {
        super(type, level);
        this.setNoGravity(true);
        this.setSilent(true);
        this.setPersistenceRequired();
    }

    static void register() {
        type = Registry.register(
            BuiltInRegistries.ENTITY_TYPE,
            ID,
            FabricEntityTypeBuilder.create(MobCategory.MISC, UkEnemy::new)
                .dimensions(EntityDimensions.scalable(0.6F, 1.8F))
                .disableSaving()
                .disableSummon()
                .fireImmune()
                .trackRangeChunks(10)
                .trackedUpdateRate(1)
                .build()
        );
        FabricDefaultAttributeRegistry.register(type, PathfinderMob.createMobAttributes());
    }

    public static EntityType<UkEnemy> type() {
        return type;
    }

    public int ukId() {
        return this.ukId;
    }

    public java.util.UUID owner() {
        return this.owner;
    }

    public void setOwner(final java.util.UUID owner) {
        this.owner = owner;
    }

    public boolean fights() {
        return this.fights;
    }

    public void setFights(final boolean fights) {
        this.fights = fights;
    }

    public com.google.gson.JsonObject look() {
        return this.look;
    }

    public void setLook(final com.google.gson.JsonObject look, final int tick) {
        this.look = look;
        this.lookTick = tick;
    }

    public int lookTick() {
        return this.lookTick;
    }

    @Override
    public boolean canBeSeenAsEnemy() {
        return super.canBeSeenAsEnemy() && (this.level().isClientSide() || this.fights);
    }

    public void follow(final int id, final double x, final double y, final double z, final float width, final float height) {
        this.ukId = id;
        this.lastSeen = this.tickCount;
        if (Math.abs(width - this.entityData.get(WIDTH)) > 0.02F || Math.abs(height - this.entityData.get(HEIGHT)) > 0.02F) {
            this.entityData.set(WIDTH, width);
            this.entityData.set(HEIGHT, height);
            this.refreshDimensions();
        }
        this.setPos(x, y, z);
    }

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        this.entityData.define(WIDTH, 0.6F);
        this.entityData.define(HEIGHT, 1.8F);
    }

    @Override
    public void onSyncedDataUpdated(final EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (WIDTH.equals(key) || HEIGHT.equals(key)) {
            this.refreshDimensions();
        }
    }

    @Override
    public EntityDimensions getDimensions(final Pose pose) {
        return EntityDimensions.scalable(this.entityData.get(WIDTH), this.entityData.get(HEIGHT));
    }

    @Override
    public void tick() {
        if (this.level().isClientSide()) {
            super.tick();
            return;
        }
        if (this.tickCount - this.lastSeen > 40) {
            this.discard();
        }
    }

    @Override
    public boolean hurt(final DamageSource source, final float amount) {
        if (!(this.level() instanceof ServerLevel)) {
            return false;
        }
        Entity by = source.getEntity();
        boolean steve = by instanceof ServerPlayer player && !V1Players.driving(player) && !player.isSpectator();
        if (by == null || by == this || (by instanceof Player && !steve) || amount <= 0.0F || this.isRemoved() || (this.fights && !steve)) {
            return false;
        }
        float counts = amount;
        if (this.tickCount - this.lastHurtTick < HURT_COOLDOWN) {
            if (amount <= this.lastHurtAmount) {
                return false;
            }
            counts = amount - this.lastHurtAmount;
        } else {
            this.lastHurtTick = this.tickCount;
        }
        this.lastHurtAmount = amount;
        ServerUkEnemies.hurt(this, source, counts);
        return true;
    }

    @Override
    public boolean isPickable() {
        return this.level().isClientSide() && !UKPassthrough.v1Driving && this.isAlive();
    }

    @Override
    public boolean canBeHitByProjectile() {
        return this.isAlive();
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public void push(final Entity entity) {
    }

    @Override
    public void push(final double x, final double y, final double z) {
    }

    @Override
    public boolean canBeCollidedWith() {
        return false;
    }

    @Override
    public boolean canBeAffected(final MobEffectInstance effect) {
        return false;
    }

    @Override
    public boolean isPushedByFluid() {
        return false;
    }

    @Override
    public boolean removeWhenFarAway(final double distance) {
        return false;
    }

    @Override
    public void checkDespawn() {
    }

    @Override
    public boolean canBeLeashed(final Player player) {
        return false;
    }

    @Override
    public boolean canPickUpLoot() {
        return false;
    }

    @Override
    protected boolean shouldDropExperience() {
        return false;
    }

    @Override
    public boolean shouldBeSaved() {
        return false;
    }
}
