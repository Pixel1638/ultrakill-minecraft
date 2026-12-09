package dev.ukmc.ukpassthrough;

import it.unimi.dsi.fastutil.longs.LongIterator;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.TntBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.LevelResource;

public final class PlacedBlocks {
    private static final String FILE = "ukpassthrough_placed.dat";
    private static final int MAGIC = 0x554B5042;
    private static final int FORMAT = 1;
    private static final int SAVE_EVERY = 1200;

    public static volatile boolean on = true;

    private static final Map<ResourceKey<Level>, LongOpenHashSet> PLACED = new HashMap<>();
    private static final Map<ResourceKey<Level>, LongOpenHashSet> GAS_FIRES = new HashMap<>();
    private static Path file;
    private static boolean dirty;
    private static int placing;
    private static int setDepth;
    private static long mainPos;
    private static Block mainBlock;
    private static boolean gasTick;

    private PlacedBlocks() {
    }

    static void register() {
        ServerLifecycleEvents.SERVER_STARTED.register(PlacedBlocks::load);
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
            save();
            PLACED.clear();
            GAS_FIRES.clear();
            file = null;
        });
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            placing = 0;
            setDepth = 0;
            gasTick = false;
            if (dirty && server.getTickCount() % SAVE_EVERY == 0) {
                save();
            }
        });
    }

    public static void placeStarts(final Level level, final Player player) {
        if (level.isClientSide() || player == null || !sameThread(level)) {
            return;
        }
        if (placing++ == 0) {
            mainBlock = null;
            mainPos = Long.MIN_VALUE;
        }
    }

    public static void placeEnds(final Level level, final Player player) {
        if (level.isClientSide() || player == null || !sameThread(level)) {
            return;
        }
        placing = Math.max(0, placing - 1);
    }

    public static void setStarts(final ServerLevel level) {
        if (sameThread(level)) {
            setDepth++;
        }
    }

    public static void setEnds(final ServerLevel level, final BlockPos pos, final BlockState state, final boolean set) {
        if (!sameThread(level)) {
            return;
        }
        int depth = setDepth;
        setDepth = Math.max(0, setDepth - 1);
        if (!set) {
            return;
        }
        long at = pos.asLong();
        boolean gone = gone(state);
        if (placing > 0 && depth == 1 && !gone && (mainBlock == null || state.getBlock() == mainBlock || at == mainPos)) {
            if (mainBlock == null) {
                mainBlock = state.getBlock();
                mainPos = at;
            }
            dirty |= PLACED.computeIfAbsent(level.dimension(), k -> new LongOpenHashSet()).add(at);
        } else if (gone && !PLACED.isEmpty()) {
            LongOpenHashSet placed = PLACED.get(level.dimension());
            dirty |= placed != null && placed.remove(at);
        }
        if (state.is(BlockTags.FIRE)) {
            if (gasTick) {
                GAS_FIRES.computeIfAbsent(level.dimension(), k -> new LongOpenHashSet()).add(at);
            }
        } else if (!GAS_FIRES.isEmpty()) {
            LongOpenHashSet fires = GAS_FIRES.get(level.dimension());
            if (fires != null) {
                fires.remove(at);
            }
        }
    }

    private static boolean gone(final BlockState state) {
        return state.isAir() || state.getBlock() instanceof LiquidBlock || state.is(BlockTags.FIRE) || state.is(Blocks.BUBBLE_COLUMN);
    }

    private static boolean sameThread(final Level level) {
        MinecraftServer server = level.getServer();
        return server != null && server.isSameThread();
    }

    public static boolean placed(final Level level, final BlockPos pos) {
        LongOpenHashSet placed = PLACED.get(level.dimension());
        return placed != null && placed.contains(pos.asLong());
    }

    public static boolean kept(final Level level, final BlockPos pos, final BlockState state) {
        return on && !(state.getBlock() instanceof TntBlock) && placed(level, pos);
    }

    public static int count(final Level level) {
        LongOpenHashSet placed = PLACED.get(level.dimension());
        return placed == null ? 0 : placed.size();
    }

    public static void gasFire(final ServerLevel level, final BlockPos pos) {
        GAS_FIRES.computeIfAbsent(level.dimension(), k -> new LongOpenHashSet()).add(pos.asLong());
    }

    public static void fireTick(final ServerLevel level, final BlockPos pos, final boolean starts) {
        LongOpenHashSet fires = GAS_FIRES.get(level.dimension());
        gasTick = starts && fires != null && fires.contains(pos.asLong());
    }

    public static boolean gasFireTicking() {
        return gasTick && on;
    }

    public static boolean keptFromFire(final BlockGetter getter, final BlockPos pos) {
        return gasTick && on && getter instanceof ServerLevel level && kept(level, pos, level.getBlockState(pos));
    }

    public static boolean fuelBeside(final BlockGetter getter, final BlockPos pos, final java.util.function.Predicate<BlockState> burns) {
        for (Direction d : Direction.values()) {
            BlockPos next = pos.relative(d);
            BlockState state = getter.getBlockState(next);
            if (burns.test(state) && !keptFromFire(getter, next)) {
                return true;
            }
        }
        return false;
    }

    private static void load(final MinecraftServer server) {
        PLACED.clear();
        GAS_FIRES.clear();
        dirty = false;
        file = server.getWorldPath(LevelResource.ROOT).resolve(FILE);
        if (!Files.isRegularFile(file)) {
            return;
        }
        int total = 0;
        try (DataInputStream in = new DataInputStream(new BufferedInputStream(new GZIPInputStream(Files.newInputStream(file))))) {
            if (in.readInt() != MAGIC || in.readInt() != FORMAT) {
                UKPassthrough.LOG.warn("{} isn't this mod's list of placed blocks: Safe Building starts without it", file);
                return;
            }
            for (int dims = in.readInt(); dims > 0; dims--) {
                ResourceKey<Level> dimension = ResourceKey.create(Registries.DIMENSION, new ResourceLocation(in.readUTF()));
                int n = in.readInt();
                LongOpenHashSet placed = new LongOpenHashSet(n);
                for (int i = 0; i < n; i++) {
                    placed.add(in.readLong());
                }
                PLACED.put(dimension, placed);
                total += n;
            }
        } catch (IOException | RuntimeException e) {
            UKPassthrough.LOG.warn("Couldn't read {} ({}): Safe Building starts without the blocks placed before", file, e.toString());
        }
        UKPassthrough.LOG.info("Safe Building: {} blocks placed by the player known in this world", total);
    }

    private static void save() {
        if (!dirty || file == null) {
            return;
        }
        dirty = false;
        Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
        int total = 0;
        try (DataOutputStream out = new DataOutputStream(new BufferedOutputStream(new GZIPOutputStream(Files.newOutputStream(tmp))))) {
            out.writeInt(MAGIC);
            out.writeInt(FORMAT);
            out.writeInt(PLACED.size());
            for (Map.Entry<ResourceKey<Level>, LongOpenHashSet> e : PLACED.entrySet()) {
                out.writeUTF(e.getKey().location().toString());
                out.writeInt(e.getValue().size());
                for (LongIterator i = e.getValue().iterator(); i.hasNext(); ) {
                    out.writeLong(i.nextLong());
                }
                total += e.getValue().size();
            }
        } catch (IOException e) {
            UKPassthrough.LOG.warn("Couldn't save {}: {}", file, e.toString());
            return;
        }
        try {
            Files.move(tmp, file, java.nio.file.StandardCopyOption.REPLACE_EXISTING, java.nio.file.StandardCopyOption.ATOMIC_MOVE);
            UKPassthrough.LOG.info("Safe Building: {} placed blocks saved", total);
        } catch (IOException e) {
            UKPassthrough.LOG.warn("Couldn't save {}: {}", file, e.toString());
        }
    }
}
