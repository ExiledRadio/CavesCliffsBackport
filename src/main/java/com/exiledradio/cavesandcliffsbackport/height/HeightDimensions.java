package com.exiledradio.cavesandcliffsbackport.height;

import com.exiledradio.cavesandcliffsbackport.CavesAndCliffsBackport;
import com.exiledradio.cavesandcliffsbackport.ModConfig;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.WorldProvider;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.DimensionManager;

import javax.annotation.Nullable;
import java.io.File;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * Dimensions other than the overworld with y -64 to 319 ({@code height.dimensions}). Their own generator keeps making
 * their terrain from y 0 to 255 (a 1.12 {@code ChunkPrimer} holds nothing else); the sections below 0 and above 255
 * start empty. The overworld goes by its world type ({@link HeightHooks#worldConstructed}).
 *
 * <p>As with the overworld, the height is a property of the dimension's save, decided once when it is first made and
 * kept in its own {@code data/} folder ({@code DIM-1/data/cavesandcliffsbackport_height.dat}): a dimension that already
 * had region files keeps y 0 to 255, and one made extended stays extended when its id leaves the list. Deleting the
 * dimension's folder starts it again.
 *
 * <p>The client is told which dimensions are extended ({@link HeightDimensionsPacket}) when its connection starts and
 * whenever another dimension becomes extended, always before the respawn packet that makes its client world.
 */
public final class HeightDimensions {

    /** Server: the dimensions whose loaded world is extended (server thread). */
    private static final Set<Integer> EXTENDED = new HashSet<Integer>();

    /** Client: the dimensions the connected server said are extended. Cleared on connect and disconnect. */
    public static volatile Set<Integer> serverExtended = Collections.emptySet();

    /** What was logged once this session: bad entries of {@code height.dimensions}, each dimension's height line. */
    private static final Set<String> WARNED = new HashSet<String>();

    private HeightDimensions() {
    }

    /** The dimension ids in {@code height.dimensions}; bad entries and 0 are logged once and left out. */
    public static Set<Integer> listed() {
        Set<Integer> ids = new LinkedHashSet<Integer>();
        String[] entries = ModConfig.height.dimensions;
        if (entries == null) {
            return ids;
        }
        for (String entry : entries) {
            if (entry == null || entry.trim().isEmpty()) {
                continue;
            }
            String s = entry.trim();
            int id;
            try {
                id = Integer.parseInt(s);
            } catch (NumberFormatException e) {
                warnOnce(s, "Extended height: height.dimensions entry '{}' is not a dimension id (a whole number such as -1); "
                        + "left out.", s);
                continue;
            }
            if (id == 0) {
                warnOnce(s, "Extended height: height.dimensions lists 0, the overworld. The overworld goes by its world type "
                        + "(Caves & Cliffs, or one in height.otherWorldTypes); left out.");
                continue;
            }
            ids.add(id);
        }
        return ids;
    }

    private static void infoOnce(String key, String message, Object... args) {
        synchronized (WARNED) {
            if (!WARNED.add(key)) {
                return;
            }
        }
        CavesAndCliffsBackport.LOGGER.info(message, args);
    }

    private static void warnOnce(String key, String message, Object... args) {
        synchronized (WARNED) {
            if (!WARNED.add(key)) {
                return;
            }
        }
        CavesAndCliffsBackport.LOGGER.warn(message, args);
    }

    /** Whether the dimension id is in {@code height.dimensions}. */
    public static boolean isListed(int dimension) {
        return dimension != 0 && listed().contains(dimension);
    }

    // ---------------------------------------------------------------------------------------------
    // Server
    // ---------------------------------------------------------------------------------------------

    /**
     * End of a server {@code World}'s constructor for any dimension but the overworld (from
     * {@link HeightHooks#worldConstructed}), before it has a chunk provider or a chunk: its saved height, or, for a new
     * listed dimension, y -64 to 319.
     */
    static void serverWorldConstructed(World world, File saveDir) {
        int dim = world.provider.getDimension();
        File dimDir = dimensionDirectory(world.provider, saveDir);
        File file = new File(new File(dimDir, "data"), HeightHooks.DATA_FILE);
        NBTTagCompound saved = HeightHooks.readData(file);
        boolean pack = PackHeights.wants(dim);
        boolean listed = isListed(dim) || pack;
        String name = name(world.provider);
        boolean extended;
        if (saved != null && saved.hasKey("MinY") && saved.hasKey("MaxY")) {
            int min = saved.getInteger("MinY");
            int max = saved.getInteger("MaxY");
            extended = min == HeightLayout.EXTENDED_MIN_Y && max == HeightLayout.EXTENDED_MAX_Y;
            if (!extended && (min != 0 || max != 256)) {
                CavesAndCliffsBackport.LOGGER.warn("Extended height: {} says y {}..{} for {}; only y -64..319 or y 0..255 "
                        + "exist, so it keeps y 0-255.", file, min, max - 1, name);
            }
            if (extended && !listed) {
                infoOnce("kept " + dim, "Extended height: {} was made with y -64 to 319 and keeps it, though "
                        + "height.dimensions no longer lists it (its blocks below 0 and above 255 would be lost).", name);
            } else if (!extended && listed) {
                infoOnce("old " + dim, "Extended height: {} is in height.dimensions but was made with y 0 to 255 "
                        + "and keeps it. Delete its folder ({}) to make it again with y -64 to 319.", name, dimDir.getName());
            }
        } else if (!listed) {
            return;
        } else {
            String refusal = refusal(world, dimDir);
            extended = refusal == null;
            if (!extended) {
                CavesAndCliffsBackport.LOGGER.warn("Extended height: {} is in {} but keeps y 0 to 255: {}.",
                        name, pack ? "a data pack" : "height.dimensions", refusal);
            }
            NBTTagCompound tag = new NBTTagCompound();
            tag.setInteger("MinY", extended ? HeightLayout.EXTENDED_MIN_Y : 0);
            tag.setInteger("MaxY", extended ? HeightLayout.EXTENDED_MAX_Y : 256);
            HeightHooks.writeData(file, tag);
        }
        if (!extended) {
            return;
        }
        String failed = extendChecked(world);
        if (failed != null) {
            CavesAndCliffsBackport.LOGGER.error("Extended height: {} keeps y 0 to 255 this session: {}. Another mod's world "
                    + "class or a mixin answers the build height itself.", name, failed);
            return;
        }
        synchronized (EXTENDED) {
            EXTENDED.add(dim);
        }
        // Once a session: other mods' dimensions unload when empty and load again on every visit.
        infoOnce("runs " + dim, pack ? "Extended height: {} runs from y {} to {}, for its data pack."
                : "Extended height: {} runs from y {} to {} (its own terrain from y 0 to 255, empty below and above).",
                name, Heights.minY(world), Heights.topY(world));
        HeightDimensionsPacket.broadcast();
    }

    /**
     * Why a new listed dimension cannot be extended, or null. Only what is known before its first chunk: a dimension
     * that was generated before (region files), which 1.18 never extended either.
     */
    @Nullable
    private static String refusal(World world, File dimDir) {
        if (HeightHooks.hasRegions(dimDir)) {
            return "it was generated before (" + dimDir.getName() + "/region has chunks), and its chunks have nothing "
                    + "below 0. Delete its folder to make it again with y -64 to 319";
        }
        return null;
    }

    /**
     * Extends the world, then checks the world itself answers the extended range (a mod's own World subclass or a mixin
     * that overrides the build-height checks would not): puts it back to 0-255 and returns why, if not.
     */
    @Nullable
    private static String extendChecked(World world) {
        ((HeightWorld) world).cavesandcliffsbackport$setHeight(HeightLayout.EXTENDED_MIN_Y, HeightLayout.EXTENDED_MAX_Y);
        String failed = HeightHooks.overridden();
        if (failed == null) {
            failed = probe(world);
        }
        if (failed != null) {
            ((HeightWorld) world).cavesandcliffsbackport$setHeight(0, 256);
        }
        return failed;
    }

    @Nullable
    private static String probe(World world) {
        int[][] cases = {{-65, 1}, {-64, 0}, {319, 0}, {320, 1}};
        for (int[] c : cases) {
            BlockPos pos = new BlockPos(0, c[0], 0);
            boolean outside = c[1] == 1;
            if (world.isOutsideBuildHeight(pos) != outside) {
                return "World.isOutsideBuildHeight(y " + c[0] + ") answers " + !outside;
            }
            if (world.isValid(pos) == outside) {
                return "World.isValid(y " + c[0] + ") answers " + outside;
            }
        }
        return null;
    }

    /** {@code WorldEvent.Unload} of a dimension: forgotten until it loads again. */
    static void unloaded(World world) {
        if (!world.isRemote) {
            synchronized (EXTENDED) {
                EXTENDED.remove(world.provider.getDimension());
            }
        }
    }

    /**
     * The dimensions a client of this server must treat as extended: every loaded extended one, and every listed one not
     * loaded now that will be extended when it loads (its save says so, or it is new). Server thread.
     */
    public static int[] extendedForClients() {
        Set<Integer> ids = new LinkedHashSet<Integer>();
        synchronized (EXTENDED) {
            ids.addAll(EXTENDED);
        }
        if (HeightContent.allowed()) {
            Set<Integer> maybe = new LinkedHashSet<Integer>(listed());
            for (int dim : DimensionManager.getStaticDimensionIDs()) {
                if (dim != 0 && PackHeights.wants(dim)) {
                    maybe.add(dim);
                }
            }
            for (int dim : maybe) {
                if (DimensionManager.getWorld(dim) == null && willBeExtended(dim)) {
                    ids.add(dim);
                }
            }
        }
        int[] out = new int[ids.size()];
        int i = 0;
        for (int id : ids) {
            out[i++] = id;
        }
        return out;
    }

    /** A listed dimension not loaded now: whether it will be extended when it loads. */
    private static boolean willBeExtended(int dim) {
        WorldServer overworld = DimensionManager.getWorld(0);
        if (overworld == null || !DimensionManager.isDimensionRegistered(dim)) {
            return false;
        }
        File saveDir = HeightHooks.saveDirectory(overworld);
        if (saveDir == null) {
            return false;
        }
        WorldProvider provider;
        try {
            provider = DimensionManager.createProviderFor(dim);
        } catch (RuntimeException e) {
            return false;
        }
        File dimDir = dimensionDirectory(provider, saveDir);
        NBTTagCompound saved = HeightHooks.readData(new File(new File(dimDir, "data"), HeightHooks.DATA_FILE));
        if (saved != null && saved.hasKey("MinY")) {
            return saved.getInteger("MinY") == HeightLayout.EXTENDED_MIN_Y;
        }
        return !HeightHooks.hasRegions(dimDir);
    }

    /** The dimension's own save folder ({@code DIM-1}), or the world's for a provider with none. */
    static File dimensionDirectory(WorldProvider provider, File saveDir) {
        String folder;
        try {
            folder = provider.getSaveFolder();
        } catch (RuntimeException e) {
            folder = "DIM" + provider.getDimension();
        }
        return folder == null ? saveDir : new File(saveDir, folder);
    }

    static String name(WorldProvider provider) {
        String type;
        try {
            type = provider.getDimensionType().getName();
        } catch (RuntimeException e) {
            type = provider.getClass().getSimpleName();
        }
        return "dimension " + provider.getDimension() + " (" + type + ")";
    }

    // ---------------------------------------------------------------------------------------------
    // Client
    // ---------------------------------------------------------------------------------------------

    /** Client: whether the connected server said this dimension is extended. */
    public static boolean clientExtended(int dimension) {
        return dimension != 0 && serverExtended.contains(dimension);
    }
}
