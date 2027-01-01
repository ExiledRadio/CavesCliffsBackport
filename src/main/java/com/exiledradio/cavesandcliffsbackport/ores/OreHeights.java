package com.exiledradio.cavesandcliffsbackport.ores;

import com.exiledradio.cavesandcliffsbackport.CavesAndCliffsBackport;
import com.exiledradio.cavesandcliffsbackport.ModConfig;
import com.exiledradio.cavesandcliffsbackport.common.Owners;
import com.exiledradio.cavesandcliffsbackport.compat.orestonevariants.OreStoneVariants;
import com.exiledradio.cavesandcliffsbackport.deepslate.DeepslateContent;
import com.exiledradio.cavesandcliffsbackport.deepslate.DeepslateLayer;
import com.exiledradio.cavesandcliffsbackport.height.Heights;
import com.exiledradio.cavesandcliffsbackport.terrain.ModernGenerator;
import com.google.common.base.Predicate;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraft.world.chunk.IChunkProvider;
import net.minecraft.world.gen.IChunkGenerator;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.EntityJoinWorldEvent;
import net.minecraftforge.fml.common.IWorldGenerator;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.registry.GameRegistry;

import javax.annotation.Nullable;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

/**
 * Stream O2: other mods' ores in the lower half of a Caves &amp; Cliffs world, as 1.18 moved vanilla's.
 *
 * <p>{@code Chunk.populate} calls {@link #generateWorld} instead of Forge's {@code GameRegistry.generateWorld} (the
 * height coremod's Chunk patch). In a Caves &amp; Cliffs overworld it runs every mod's {@code IWorldGenerator} as Forge
 * does, same order, same random, and while one runs:
 * <ul>
 *   <li>an ore ({@link ModdedOres}) the generator sets at y 0 to 63 is set at {@code 2y - 64} instead (the World patch's
 *       {@code setBlockState} asks {@link #setBlockPos}); 64 and above stay;</li>
 *   <li>its stone check ({@code Block.isReplaceableOreGen}, which {@code WorldGenMinable} and most mods' vein code ask;
 *       patched to call {@link #isReplaceableOreGen}) is answered at that target height too, where deepslate and tuff
 *       count as stone. An ore whose target fails the check is not placed; a non-ore placement still needs the check
 *       to pass where it is, at every position the run checked (not only the last), and is never moved;</li>
 *   <li>only positions in the four chunks population may write (the chunk and its +x, +z neighbors, vanilla's +8
 *       offset) move; anything a generator places beyond them is left as the mod placed it.</li>
 * </ul>
 * Then, so each block of rock keeps the mod's own density in a band twice as tall, every generator that has placed a
 * moved ore runs a second time for the chunk with a random of its own, and from that run only the moved ores are kept:
 * everything else it would set, and every entity it would spawn, is dropped. A generator that throws in that second
 * run is left out of it from then on (logged once); the first run is Forge's own and throws as it would.
 *
 * <p>A mod may queue its veins and place each one once every chunk around it is there, after its generator has returned
 * (Nuclear Tech: Community Edition): {@link #lateVein} gives each such vein both runs of its own.
 *
 * <p>An ore that replaces a rock other than stone (Nuclear Tech's ores in gneiss) belongs to that rock and stays in it.
 *
 * <p>Not moved: Nether and End ores, every non-ore block, generators of this mod family ({@code com.exiledradio}) and
 * GregTech's ({@link #GREGTECH}), other dimensions, Default and other worlds (Forge's own method runs), and worlds in Cubic Chunks (no coremod). A hybrid
 * world (OTG or RTG from y 0 up, 1.18 below) counts as a Caves &amp; Cliffs one.
 */
public final class OreHeights {

    /** The ore band's top (exclusive): y 0 to 63 stretches to -64 to 63. */
    public static final int SEAM = 64;
    /** Added to the chunk seed of the second run. */
    private static final long SECOND_RUN_SALT = 0x5DEECE66DL * 0x9E3779B97F4A7C15L;
    /** {@code World.setBlockState} returns false at once for a position outside the world. */
    private static final BlockPos DROP = new BlockPos(0, -1 << 20, 0);

    /**
     * One thread's remapped run. Per thread: Multi-Core Chunks runs world generators on a worldgen thread while the
     * server thread may run others, and one run's state must not reach the other's writes.
     */
    private static final class Run {
        /** The world whose generators run under the remap, else null (read by every patched setBlockState). */
        @Nullable
        World active;
        /** 1 for the generators' own run, 2 for the second run. */
        int pass;
        /** Ores move to their 1.18 heights. Off when only Ore Stone Variants' generator is held back. */
        boolean remap;
        /** A late vein where nothing is moved: it finds deepslate where its generator would have found stone. */
        boolean inPlace;
        /** The generator running is Ore Stone Variants'. */
        boolean oreStoneVariants;
        /** Another mod's terrain from y 0 up: 1.18's ores are below it only. */
        boolean hybrid;
        int minX, minZ;
        @Nullable
        IWorldGenerator running;
        boolean moved;
        /** The last stone check's position (as a long) and what it found where it was and at the target. */
        long checkedPos;
        boolean checked, checkedHere, checkedThere;
        /** That check was for a rock that is not stone, and found it. */
        boolean checkedRock;
        /**
         * Every position of this generator run whose stone check passed only for its target, not for its own block. A
         * generator may check a list of positions and set them later (Bedrock Ores: the bedrock at y 0-2, whose targets
         * at -64 to -60 are the real bedrock), so the last check alone can't tell; anything but a moved ore set at one of
         * these is dropped.
         */
        LongOpenHashSet onlyThere = new LongOpenHashSet();
        /**
         * The block each stone check of this generator run found, by position. A generator may write a block straight
         * into the chunk's storage, past {@code World.setBlockState} (The Titans Port's vein code does for a chunk not
         * yet populated): {@link #sweep} finds those writes by what changed and gives them what setBlockState would.
         */
        Long2ObjectOpenHashMap<IBlockState> checkedStates = new Long2ObjectOpenHashMap<IBlockState>();
        /** The last {@link #setBlockPos} moved an ore: {@link #placedState} picks the block. */
        boolean placing;
    }

    private static final ThreadLocal<Run> RUN = new ThreadLocal<Run>() {
        @Override
        protected Run initialValue() {
            return new Run();
        }
    };
    /** Remapped runs in progress on any thread: while 0, every patched site returns at once without a lookup. */
    private static final java.util.concurrent.atomic.AtomicInteger RUNS = new java.util.concurrent.atomic.AtomicInteger();

    /** Generators that have placed an ore the remap moved: they run again for the doubling. */
    private static final Set<IWorldGenerator> ORE_GENERATORS = Collections.synchronizedSet(Collections.newSetFromMap(new IdentityHashMap<IWorldGenerator, Boolean>()));
    /** Generators that threw in a second run: never run twice again. */
    private static final Set<IWorldGenerator> BROKEN = Collections.synchronizedSet(Collections.newSetFromMap(new IdentityHashMap<IWorldGenerator, Boolean>()));
    /**
     * GregTech's veins are whole shapes planned for a grid of chunks: moving each block pulls a vein's layers apart, and
     * a second run finds the same vein again. SussyPatches also remembers a stone check's answer for a block anywhere
     * and writes past {@code World.setBlockState}, so one yes meant for the target put veins in air, water and leaves.
     */
    private static final String GREGTECH = "gregtech.api.worldgen.generator.WorldGeneratorImpl";
    /** The generators that run as Forge runs them. */
    private static final Map<IWorldGenerator, Boolean> AS_FORGE = Collections.synchronizedMap(new IdentityHashMap<IWorldGenerator, Boolean>());

    @Nullable
    private static MethodHandle sortedList;
    @Nullable
    private static Method computeSorted;
    private static boolean reflectionFailed, registered;
    @Nullable
    private static Block deepslate, tuff;
    private static boolean stonesLooked;

    /** For the self-test and the census: ores moved and placed by the second run since start. */
    public static long movedOres, secondRunOres, droppedOres;
    /** For the self-test: blocks written past setBlockState that {@link #sweep} put right. */
    public static long swept;

    private OreHeights() {
    }

    // ---------------------------------------------------------------------------------------------
    // Running the generators

    /** In place of {@code GameRegistry.generateWorld}, from the patched {@code Chunk.populate}. */
    public static void generateWorld(int chunkX, int chunkZ, World world, IChunkGenerator chunkGenerator, IChunkProvider chunkProvider) {
        runGenerators(chunkX, chunkZ, world, chunkGenerator, chunkProvider);
        if (OreStoneVariants.isActive()) {
            DeepslateLayer.populated(chunkX, chunkZ, world, chunkProvider);
        }
    }

    private static void runGenerators(int chunkX, int chunkZ, World world, IChunkGenerator chunkGenerator, IChunkProvider chunkProvider) {
        boolean remap = applies(world, chunkGenerator);
        List<IWorldGenerator> generators = remap || OreStoneVariants.isActive() && hasModernTerrain(world, chunkGenerator) ? generators() : null;
        if (generators == null) {
            GameRegistry.generateWorld(chunkX, chunkZ, world, chunkGenerator, chunkProvider);
            return;
        }
        if (!registered) {
            synchronized (OreHeights.class) {
                if (!registered) {
                    MinecraftForge.EVENT_BUS.register(new Entities());
                    registered = true;
                }
            }
        }
        Run r = RUN.get();
        RUNS.incrementAndGet();
        // Forge 14.23.5.2847's GameRegistry.generateWorld, line for line.
        long worldSeed = world.getSeed();
        Random fmlRandom = new Random(worldSeed);
        long xSeed = fmlRandom.nextLong() >> 2 + 1L;
        long zSeed = fmlRandom.nextLong() >> 2 + 1L;
        long chunkSeed = (xSeed * chunkX + zSeed * chunkZ) ^ worldSeed;
        World before = r.active;
        int passBefore = r.pass;
        IWorldGenerator runningBefore = r.running;
        int minXBefore = r.minX, minZBefore = r.minZ;
        boolean movedBefore = r.moved;
        boolean remapBefore = r.remap, variantsBefore = r.oreStoneVariants, hybridBefore = r.hybrid;
        r.remap = remap;
        r.hybrid = !(chunkGenerator instanceof ModernGenerator);
        // A generator may populate another chunk (a nested run): that run gets a set of its own.
        LongOpenHashSet onlyThereBefore = r.onlyThere;
        r.onlyThere = new LongOpenHashSet();
        Long2ObjectOpenHashMap<IBlockState> checkedBefore = r.checkedStates;
        r.checkedStates = new Long2ObjectOpenHashMap<IBlockState>();
        try {
            for (IWorldGenerator generator : generators) {
                fmlRandom.setSeed(chunkSeed);
                if (asForge(generator)) {
                    r.active = null;
                    generator.generate(fmlRandom, chunkX, chunkZ, world, chunkGenerator, chunkProvider);
                    continue;
                }
                begin(r, world, 1, generator, chunkX, chunkZ);
                generator.generate(fmlRandom, chunkX, chunkZ, world, chunkGenerator, chunkProvider);
                sweep(r, world);
                if (r.moved) {
                    ORE_GENERATORS.add(generator);
                }
            }
            // The doubling: a second run of every ore generator, only its moved ores kept.
            for (IWorldGenerator generator : generators) {
                if (!remap || !ORE_GENERATORS.contains(generator) || BROKEN.contains(generator)) {
                    continue;
                }
                fmlRandom.setSeed(chunkSeed + SECOND_RUN_SALT);
                begin(r, world, 2, generator, chunkX, chunkZ);
                try {
                    generator.generate(fmlRandom, chunkX, chunkZ, world, chunkGenerator, chunkProvider);
                    sweep(r, world);
                } catch (RuntimeException | LinkageError e) {
                    BROKEN.add(generator);
                    CavesAndCliffsBackport.LOGGER.warn("Modded ore heights: {} threw when run a second time for chunk {}, {}; "
                            + "its ores are no longer doubled.", generator.getClass().getName(), chunkX, chunkZ, e);
                }
            }
        } finally {
            r.active = before;
            r.pass = passBefore;
            r.running = runningBefore;
            r.minX = minXBefore;
            r.minZ = minZBefore;
            r.moved = movedBefore;
            r.remap = remapBefore;
            r.oreStoneVariants = variantsBefore;
            r.hybrid = hybridBefore;
            r.onlyThere = onlyThereBefore;
            r.checkedStates = checkedBefore;
            r.checked = false;
            r.placing = false;
            RUNS.decrementAndGet();
        }
    }

    /** Places one vein of a mod, at a position of its choice. */
    public interface Vein {
        void place(BlockPos origin);
    }

    /**
     * A vein a mod places after its generator has returned: here it gets the two runs its generator's ores get, the second
     * at another place of the same chunk. Where nothing is moved it gets one, which takes deepslate for the stone it was
     * ({@code DeepslateLayer} has been there by then). False in other dimensions: then the mod places it as always.
     */
    public static boolean lateVein(WorldServer world, BlockPos origin, Random random, Vein vein) {
        boolean remap = applies(world, world.getChunkProvider().chunkGenerator);
        if (!remap && (world.provider.getDimension() != 0 || !DeepslateContent.enabled())) {
            return false;
        }
        int chunkX = origin.getX() >> 4, chunkZ = origin.getZ() >> 4;
        BlockPos second = new BlockPos((chunkX << 4) + random.nextInt(16), origin.getY(), (chunkZ << 4) + random.nextInt(16));
        // It may come in the middle of a generator's run, which a run of its own leaves as it is.
        Run around = RUN.get();
        Run r = new Run();
        r.remap = remap;
        r.inPlace = !remap;
        r.hybrid = !(world.getChunkProvider().chunkGenerator instanceof ModernGenerator);
        RUN.set(r);
        RUNS.incrementAndGet();
        try {
            begin(r, world, 1, null, chunkX, chunkZ);
            vein.place(origin);
            sweep(r, world);
            if (remap) {
                begin(r, world, 2, null, chunkX, chunkZ);
                vein.place(second);
                sweep(r, world);
            }
        } finally {
            RUNS.decrementAndGet();
            RUN.set(around);
        }
        return true;
    }

    private static void begin(Run r, World world, int which, @Nullable IWorldGenerator generator, int chunkX, int chunkZ) {
        r.active = world;
        r.pass = which;
        r.running = generator;
        r.oreStoneVariants = generator != null && OreStoneVariants.isGenerator(generator) && OreStoneVariants.isActive();
        r.moved = false;
        r.checked = false;
        r.onlyThere.clear();
        r.checkedStates.clear();
        r.minX = chunkX << 4;
        r.minZ = chunkZ << 4;
    }

    /**
     * After a generator run: every checked position whose block changed was written past {@code World.setBlockState}
     * (it sends each of its own writes elsewhere or drops them, so none of them lands at a checked position unmoved,
     * except a non-ore of the first run whose check passed where it is). Each gets what {@link #setBlockPos} would have
     * given it: an ore goes back to the block it replaced and is set at its remapped height if that is stone, else
     * dropped; any other block goes back unless the first run's check passed where it is. Without this, an ore whose
     * check passed only for its target (water over a deep ocean floor at y 40, stone at y 16) stayed in the water.
     */
    private static void sweep(Run r, World world) {
        if (r.checkedStates.isEmpty()) {
            return;
        }
        r.active = null;
        try {
            BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
            LongOpenHashSet placedHere = new LongOpenHashSet();
            for (Long2ObjectMap.Entry<IBlockState> e : r.checkedStates.long2ObjectEntrySet()) {
                long key = e.getLongKey();
                if (placedHere.contains(key)) {
                    continue;
                }
                at.setPos(BlockPos.fromLong(key));
                IBlockState was = e.getValue();
                IBlockState now = world.getBlockState(at);
                if (now == was) {
                    continue;
                }
                if (ModdedOres.isOre(now)) {
                    world.setBlockState(at.toImmutable(), was, 2);
                    r.moved = true;
                    BlockPos to = target(at);
                    if (stoneAt(r, world, to, null)) {
                        world.setBlockState(to, placed(now, world.getBlockState(to)), 2);
                        placedHere.add(to.toLong());
                        if (r.pass == 2) {
                            secondRunOres++;
                        } else {
                            movedOres++;
                        }
                        r.active = null;
                    } else {
                        droppedOres++;
                    }
                    swept++;
                } else if (r.pass == 2 || r.onlyThere.contains(key)) {
                    world.setBlockState(at.toImmutable(), was, 2);
                    swept++;
                }
            }
        } finally {
            r.checkedStates.clear();
            r.active = world;
        }
    }

    /**
     * A Caves &amp; Cliffs overworld with 1.18 terrain, extended to -64, with the setting on. Or a hybrid one: another
     * mod's terrain (OTG, RTG) from y 0 up and 1.18's below, which each chunk gets before it populates
     * ({@code ModernGenerator.hybridChunkMade}), so the deepslate is there for the moved ores.
     */
    public static boolean applies(World world, @Nullable IChunkGenerator generator) {
        return ModConfig.height.moddedOreHeights && hasModernTerrain(world, generator);
    }

    private static boolean hasModernTerrain(World world, @Nullable IChunkGenerator generator) {
        if (world.isRemote || world.provider.getDimension() != 0 || Heights.minY(world) > -SEAM) {
            return false;
        }
        if (generator instanceof ModernGenerator) {
            return true;
        }
        ModernGenerator host = com.exiledradio.cavesandcliffsbackport.terrain.ModernTerrain.host(world);
        return host != null && host.isHybrid();
    }

    private static boolean asForge(IWorldGenerator generator) {
        Boolean f = AS_FORGE.get(generator);
        if (f == null) {
            // The self-test's stand-in mods are "other mods".
            String name = generator.getClass().getName();
            f = name.startsWith("com.exiledradio.") && !name.contains(".selftest.") || name.equals(GREGTECH);
            AS_FORGE.put(generator, f);
        }
        return f;
    }

    /** Forge's sorted generator list, or null when it cannot be read (then Forge's own method runs). */
    @Nullable
    @SuppressWarnings("unchecked")
    private static List<IWorldGenerator> generators() {
        if (reflectionFailed) {
            return null;
        }
        try {
            if (sortedList == null) {
                Field f = GameRegistry.class.getDeclaredField("sortedGeneratorList");
                f.setAccessible(true);
                sortedList = MethodHandles.lookup().unreflectGetter(f);
                computeSorted = GameRegistry.class.getDeclaredMethod("computeSortedGeneratorList");
                computeSorted.setAccessible(true);
            }
            List<IWorldGenerator> list = (List<IWorldGenerator>) sortedList.invoke();
            if (list == null) {
                computeSorted.invoke(null);
                list = (List<IWorldGenerator>) sortedList.invoke();
            }
            return list;
        } catch (Throwable t) {
            reflectionFailed = true;
            CavesAndCliffsBackport.LOGGER.error("Modded ore heights are off: Forge's world generator list could not be read.", t);
            return null;
        }
    }

    // ---------------------------------------------------------------------------------------------
    // The patched sites

    /**
     * {@code World.setBlockState(pos, state, flags)}, first thing: the position to set instead. Outside a remapped run
     * this returns {@code pos} at once. {@link #DROP} (far below the world) makes vanilla's own range check return
     * false.
     */
    public static BlockPos setBlockPos(World world, BlockPos pos, IBlockState state) {
        if (RUNS.get() == 0) {
            return pos;
        }
        Run r = RUN.get();
        if (r.active != world) {
            return pos;
        }
        boolean memo = r.checked && r.checkedPos == pos.toLong();
        r.checked = false;
        r.placing = false;
        if (r.oreStoneVariants && (r.hybrid ? OreStoneVariants.isTerrainOre(state) : OreStoneVariants.replacesTerrain(state))) {
            // 1.18's terrain has these already. A hybrid world has them below y 0 only: above it the mod's stay where it puts them.
            if (!r.hybrid || r.pass == 2) {
                return DROP;
            }
            // The mod may have checked this place for a granite blob just before. The ore here now is meant to stay.
            r.checkedStates.remove(pos.toLong());
            return pos;
        }
        if (!r.remap) {
            r.placing = r.inPlace && ModdedOres.isOre(state);
            return pos;
        }
        int y = pos.getY();
        boolean inside = y >= 0 && y < SEAM && inside(r, pos);
        if (inside && ModdedOres.isOre(state)) {
            if (memo && r.checkedRock) {
                return r.pass == 2 ? DROP : pos;
            }
            boolean there = memo ? r.checkedThere : stoneAt(r, world, target(pos), null);
            r.moved = true;
            if (!there) {
                droppedOres++;
                return DROP;
            }
            if (r.pass == 2) {
                secondRunOres++;
            } else {
                movedOres++;
            }
            r.placing = true;
            BlockPos to = target(pos);
            // What lands there now is this run's own placement, not a write to find.
            r.checkedStates.remove(to.toLong());
            return to;
        }
        if (r.pass == 2) {
            return DROP;
        }
        // An ore above the remapped band keeps its place, but takes Ore Stone Variants' block for the stone there.
        r.placing = y >= SEAM && OreStoneVariants.isActive() && ModdedOres.isOre(state);
        // A check said yes only for the target: a non-ore placement needs it to pass where it is. Never moved either.
        return inside && (memo && !r.checkedHere || r.onlyThere.contains(pos.toLong())) ? DROP : pos;
    }

    /**
     * {@code World.setBlockState}, right after {@link #setBlockPos}: the state to set, at the position it returned.
     */
    public static IBlockState placedState(World world, BlockPos at, IBlockState state) {
        if (RUNS.get() == 0) {
            return state;
        }
        Run r = RUN.get();
        if (!r.placing || r.active != world) {
            return state;
        }
        r.placing = false;
        World was = r.active;
        r.active = null;
        try {
            return placed(state, world.getBlockState(at));
        } finally {
            r.active = was;
        }
    }

    /**
     * The one place that chooses the block of an ore set at its remapped height, over the block it replaces: its
     * deepslate form (stream O1, {@link com.exiledradio.cavesandcliffsbackport.deepslate.ModdedOres#deepslateForm})
     * where it replaces deepslate or tuff, as 1.18's ores do; Ore Stone Variants' block where that mod has one for the ore
     * in the stone it replaces; otherwise, or when it has none, the ore itself.
     */
    public static IBlockState placed(IBlockState ore, IBlockState replaced) {
        if (!stonesLooked) {
            stonesLooked = true;
            deepslate = com.exiledradio.cavesandcliffsbackport.deepslate.DeepslateContent.host();
            tuff = Owners.ourBlock("tuff");
        }
        Block block = replaced.getBlock();
        IBlockState plain = OreStoneVariants.ore(ore);
        IBlockState variant = OreStoneVariants.in(plain != null ? plain : ore, replaced, OreStoneVariants.isDense(ore));
        // Plain stone keeps whichever block the generator chose: the mod's own coal in stone looks like coal ore.
        if (variant != null && (plain != null || replaced != Blocks.STONE.getDefaultState())) {
            return variant;
        }
        if (plain != null) {
            ore = plain;
        }
        if (block == null || block != deepslate && block != tuff) {
            return ore;
        }
        IBlockState form = com.exiledradio.cavesandcliffsbackport.deepslate.ModdedOres.deepslateForm(ore);
        return form != null ? form : ore;
    }

    /** {@code Block.isReplaceableOreGen}'s body ({@code target.apply(state)}), answered for the remap too. */
    public static boolean isReplaceableOreGen(IBlockState state, IBlockAccess access, BlockPos pos, Predicate<IBlockState> target) {
        boolean here = target.apply(state);
        if (RUNS.get() == 0) {
            return here;
        }
        Run r = RUN.get();
        if (r.active == null || access != r.active) {
            return here;
        }
        if (!r.remap) {
            return here || r.inPlace && deepStone(state) && target.apply(Blocks.STONE.getDefaultState());
        }
        int y = pos.getY();
        if (y < 0 || y >= SEAM || !inside(r, pos)) {
            return here;
        }
        r.checked = true;
        r.checkedPos = pos.toLong();
        r.checkedRock = here && state.getBlock() != Blocks.STONE && !target.apply(Blocks.STONE.getDefaultState());
        if (r.checkedRock) {
            r.checkedHere = true;
            r.checkedThere = false;
            r.onlyThere.remove(r.checkedPos);
            return r.pass == 1;
        }
        boolean there = stoneAt(r, r.active, target(pos), target);
        r.checkedHere = here;
        r.checkedThere = there;
        if (!r.checkedStates.containsKey(r.checkedPos)) {
            r.checkedStates.put(r.checkedPos, state);
        }
        if (there && !here) {
            r.onlyThere.add(r.checkedPos);
        } else if (here) {
            r.onlyThere.remove(r.checkedPos);
        }
        return r.pass == 2 ? there : here || there;
    }

    /** Whether an ore may replace the block at {@code at}: the generator's own test, or a deep stone. */
    private static boolean stoneAt(Run r, World world, BlockPos at, @Nullable Predicate<IBlockState> test) {
        World was = r.active;
        r.active = null;
        try {
            IBlockState state = world.getBlockState(at);
            Block block = state.getBlock();
            if (test != null ? state.getBlock().isReplaceableOreGen(state, world, at, test) : block == Blocks.STONE) {
                return true;
            }
            if (!stonesLooked) {
                stonesLooked = true;
                deepslate = com.exiledradio.cavesandcliffsbackport.deepslate.DeepslateContent.host();
                tuff = Owners.ourBlock("tuff");
            }
            if (block != deepslate && block != tuff || block == null) {
                return false;
            }
            // A deep stone counts as stone where the generator's test takes stone.
            return test == null || test.apply(Blocks.STONE.getDefaultState());
        } finally {
            r.active = was;
        }
    }

    /** A stone an ore may replace below y 0: stone, or the world's deepslate or tuff. */
    static boolean deepStone(IBlockState state) {
        placed(state, state); // looks the two up
        Block block = state.getBlock();
        return block == Blocks.STONE || block != null && (block == deepslate || block == tuff);
    }

    private static boolean inside(Run r, BlockPos pos) {
        int dx = pos.getX() - r.minX;
        int dz = pos.getZ() - r.minZ;
        return dx >= 0 && dx < 32 && dz >= 0 && dz < 32;
    }

    /** y 0 to 63 to y -64 to 62. */
    public static int targetY(int y) {
        return 2 * y - SEAM;
    }

    private static BlockPos target(BlockPos pos) {
        return new BlockPos(pos.getX(), targetY(pos.getY()), pos.getZ());
    }

    /** Whether a remapped run is in progress on this thread (for tests). */
    public static boolean running() {
        return RUNS.get() != 0 && RUN.get().active != null;
    }

    /**
     * Whether this thread is in the second run of {@code world}'s generators, whose entities are not added. For mods
     * that hold spawned entities past the run (Multi-Core Chunks' population guard), so they can drop them too.
     */
    public static boolean secondRun(World world) {
        if (RUNS.get() == 0) {
            return false;
        }
        Run r = RUN.get();
        return r.pass == 2 && r.active != null && r.active == world;
    }

    /** Entities a generator spawns in the second run are not added. */
    public static final class Entities {
        @SubscribeEvent(priority = EventPriority.HIGHEST)
        public void join(EntityJoinWorldEvent event) {
            if (secondRun(event.getWorld())) {
                event.setCanceled(true);
            }
        }
    }
}
