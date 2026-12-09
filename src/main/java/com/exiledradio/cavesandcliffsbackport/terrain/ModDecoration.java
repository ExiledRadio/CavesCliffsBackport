package com.exiledradio.cavesandcliffsbackport.terrain;

import com.exiledradio.cavesandcliffsbackport.CavesAndCliffsBackport;
import com.exiledradio.cavesandcliffsbackport.terrain.core.Decorator;
import net.minecraft.init.Blocks;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.world.World;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.gen.IChunkGenerator;
import net.minecraft.world.gen.feature.WorldGenMinable;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.terraingen.DecorateBiomeEvent;
import net.minecraftforge.event.terraingen.OreGenEvent;
import net.minecraftforge.event.terraingen.PopulateChunkEvent;
import net.minecraftforge.event.terraingen.TerrainGen;
import net.minecraftforge.fml.common.Loader;

import javax.annotation.Nullable;
import java.lang.reflect.Method;
import java.util.Random;

/**
 * Other mods' world generation that hangs on 1.12's decoration, in a world with 1.18 terrain.
 *
 * <p>The 1.18 features replace 1.12's biome decorator and population features, so their Forge events never fired
 * and what other mods do in them never ran: Quark's stone revamp (marble, limestone, jasper, slate and its granite,
 * diorite and andesite clusters) and underground biomes run in the decorator's DIRT ore event, its varied dungeons in
 * the DUNGEON population event. {@link #populate} fires the events of 1.12's population that the 1.18 terrain has a
 * counterpart for, in 1.12's order, once per chunk, from the generator's populate (the chunk and its neighbors are in
 * the world, as in a Default world):
 * <ul>
 *   <li>{@code PopulateChunkEvent.Populate} DUNGEON (1.18 places its own monster rooms; the 1.12 dungeon is not
 *       placed whatever the answer);</li>
 *   <li>{@code DecorateBiomeEvent.Pre}, {@code OreGenEvent.Pre}, {@code OreGenEvent.GenerateMinable} DIRT (1.18
 *       places its own dirt, so the answer is not used), {@code OreGenEvent.Post}, {@code DecorateBiomeEvent.Post},
 *       at the chunk's corner as BiomeDecorator gives them, with the biome's decorator at that chunk.</li>
 * </ul>
 * Not fired: the other ore types (a mod that denies one to place its own would place it beside 1.18's ores) and
 * {@code DecorateBiomeEvent.Decorate} (Biomes O' Plenty grows its trees in TREE, beside the 1.18 trees; see
 * {@link DynamicTreesGate}); Botania's FLOWERS handler alone is called ({@link #botaniaFlowers}). The events get a random of their own, seeded from the chunk, so the animals that follow
 * are the same with or without the mods that draw from it.
 *
 * <p>In a chunk another mod's biome holds ({@link ModdedBiomes}), the biome's own {@code decorate} runs instead of these
 * events ({@link #decorateModded}).
 *
 * <p>Quark's stone revamp denies 1.12's granite, diorite and andesite in a Default world and places its own clusters
 * instead; {@link #quarkStones} asks it the same question, and the 1.18 granite, diorite and andesite blobs step
 * aside where it says, so they do not generate twice.
 */
final class ModDecoration {

    private static final WorldGenMinable DIRT = new WorldGenMinable(Blocks.DIRT.getDefaultState(), 33);

    /** Set while a modded biome decorates a chunk: 1.12's ores and springs are denied ({@link Deny}). */
    private static int decorating;
    private static boolean registered;
    private static boolean warned;

    private ModDecoration() {
    }

    /** The events of 1.12's population for chunk x, z (see the class comment). */
    static void populate(IChunkGenerator generator, World world, int x, int z, boolean village,
                         @Nullable ModernFeatures modern, @Nullable ModdedBiomes modded) {
        Random rand = new Random(world.getSeed() ^ ((long) x * 341873128712L + (long) z * 132897987541L) ^ 0x5DEECE66DL);
        TerrainGen.populate(generator, world, rand, x, z, village, PopulateChunkEvent.Populate.EventType.DUNGEON);
        BlockPos pos = new BlockPos(x << 4, 0, z << 4);
        ChunkPos chunk = new ChunkPos(x, z);
        Biome biome = world.getBiome(pos.add(16, 0, 16));
        if (modded != null && modded.entry(biome) != null && biome.decorator != null) {
            decorateModded(world, rand, pos, biome);
            return;
        }
        net.minecraft.world.biome.BiomeDecorator decorator = biome.decorator;
        BlockPos before = decorator == null ? null : decorator.chunkPos;
        // BiomeDecorator.decorate sets it before its events; some handlers read it.
        if (decorator != null) {
            decorator.chunkPos = pos;
        }
        try {
            MinecraftForge.EVENT_BUS.post(new DecorateBiomeEvent.Pre(world, rand, chunk));
            MinecraftForge.ORE_GEN_BUS.post(new OreGenEvent.Pre(world, rand, pos));
            TerrainGen.generateOre(world, rand, DIRT, pos, OreGenEvent.GenerateMinable.EventType.DIRT);
            MinecraftForge.ORE_GEN_BUS.post(new OreGenEvent.Post(world, rand, pos));
            botaniaFlowers(world, x, z, chunk);
            DecorateBiomeEvent.Post post = new DecorateBiomeEvent.Post(world, rand, chunk);
            if (modern != null) {
                // Tricky Trials' 1.12.2 plants step aside: its 1.21.5 ones are placed in the terrain's own steps.
                modern.postDecorated(post);
            } else {
                MinecraftForge.EVENT_BUS.post(post);
            }
        } finally {
            if (decorator != null) {
                decorator.chunkPos = before;
            }
        }
    }

    /**
     * Botania's mystical flowers and glimmering mushrooms: Botania places them from {@code DecorateBiomeEvent.Decorate}
     * FLOWERS (BiomeDecorationHandler), which the 1.18 terrain does not fire (see the class comment), so without this
     * a vanilla biome had none and Botania could not be started (petals come only from those flowers). Its handler is
     * called directly with the event 1.12's decorator posts once per chunk (FLOWERS, no placement position), so no
     * other mod's FLOWERS listener runs beside the 1.18 flowers. Botania's own settings (flowerQuantity, ...) and its
     * flowerless biomes and worlds still apply. A random of its own, seeded from the chunk. Modded biomes fire the
     * event themselves ({@link #decorateModded}).
     */
    private static void botaniaFlowers(World world, int x, int z, ChunkPos chunk) {
        if (botaniaState == 0) {
            botaniaState = -1;
            if (Loader.isModLoaded("botania")) {
                try {
                    botaniaHandler = Class.forName("vazkii.botania.common.core.handler.BiomeDecorationHandler")
                            .getMethod("onWorldDecoration", DecorateBiomeEvent.Decorate.class);
                    botaniaState = 1;
                    CavesAndCliffsBackport.LOGGER.info("Botania's mystical flowers and mushrooms generate in the 1.18 terrain.");
                } catch (ReflectiveOperationException | LinkageError e) {
                    CavesAndCliffsBackport.LOGGER.warn("Could not find Botania's flower generation; its mystical flowers "
                            + "do not generate in the 1.18 terrain's vanilla biomes.", e);
                }
            }
        }
        if (botaniaState != 1) {
            return;
        }
        Random rand = new Random(world.getSeed() ^ ((long) x * 341873128712L + (long) z * 132897987541L) ^ 0x426F74616EL);
        try {
            botaniaHandler.invoke(null, new DecorateBiomeEvent.Decorate(world, rand, chunk, null,
                    DecorateBiomeEvent.Decorate.EventType.FLOWERS));
        } catch (ReflectiveOperationException | RuntimeException e) {
            botaniaState = -1;
            CavesAndCliffsBackport.LOGGER.warn("Botania's flower generation failed in the 1.18 terrain; it is skipped "
                    + "from now on.", e);
        }
    }

    /** {@link #botaniaFlowers}: 0 not looked up yet, 1 found, -1 absent or failed. */
    private static int botaniaState;
    @Nullable
    private static Method botaniaHandler;

    /**
     * Another mod's biome ({@link ModdedBiomes}) decorates the chunk as in a Default world: its own {@code decorate}
     * (its decorator, with every decoration event, which Biomes O' Plenty generates in), while the 1.18 trees and
     * plants step aside there. 1.12's ores, water and lava springs and sand, gravel and clay patches are denied: the 1.18
     * terrain has its own.
     */
    private static void decorateModded(World world, Random rand, BlockPos pos, Biome biome) {
        if (!registered) {
            registered = true;
            Deny deny = new Deny();
            MinecraftForge.ORE_GEN_BUS.register(deny);
            MinecraftForge.TERRAIN_GEN_BUS.register(deny);
        }
        // The pipeline's freeze_top_layer has already snowed the chunk; 1.12 snows after its decoration. Biomes O'
        // Plenty's trees and plants stand on the block at the height map (a snow layer there, so its fertile ground
        // check failed and the snowy coniferous forest was bare): the population area's snow comes off for the
        // biome's decoration and is laid again after it, as 1.12 and 1.18 both snow last.
        java.util.List<BlockPos> thawed = thaw(world, pos);
        decorating++;
        try {
            biome.decorate(world, rand, pos);
        } catch (RuntimeException e) {
            // "Already decorating": a neighbor's population reached the same biome's decorator, as can happen in 1.12.
            if (!warned) {
                warned = true;
                CavesAndCliffsBackport.LOGGER.warn("{} could not decorate chunk {}, {} in the 1.18 terrain.",
                        biome.getRegistryName(), pos.getX() >> 4, pos.getZ() >> 4, e);
            }
        } finally {
            decorating--;
            if (!thawed.isEmpty()) {
                // The snow goes back exactly where it came off (deciding again by canSnowAt left square gaps), unless
                // the decoration put something there; then freeze_top_layer snows what the decoration added.
                net.minecraft.block.state.IBlockState snow = Blocks.SNOW_LAYER.getDefaultState();
                for (BlockPos at : thawed) {
                    if (world.isAirBlock(at) && Blocks.SNOW_LAYER.canPlaceBlockAt(world, at)) {
                        world.setBlockState(at, snow, 2);
                    }
                }
                com.exiledradio.backportcore.structure.FreezeTopLayer.area(world, pos.getX() >> 4, pos.getZ() >> 4);
            }
        }
    }

    /**
     * Takes the single snow layers off the top of the chunk's population area (16 by 16 from 8 blocks in, where
     * 1.12's decoration places), for {@link #decorateModded}.
     *
     * @return where they came off (laid again after the decoration)
     */
    private static java.util.List<BlockPos> thaw(World world, BlockPos pos) {
        java.util.List<BlockPos> cleared = new java.util.ArrayList<BlockPos>();
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
        for (int x = pos.getX() + 8; x < pos.getX() + 24; x++) {
            for (int z = pos.getZ() + 8; z < pos.getZ() + 24; z++) {
                at.setPos(x, world.getHeight(x, z), z);
                net.minecraft.block.state.IBlockState state = world.getBlockState(at);
                if (state.getBlock() == Blocks.SNOW_LAYER && state.getValue(net.minecraft.block.BlockSnow.LAYERS) == 1) {
                    world.setBlockState(at, Blocks.AIR.getDefaultState(), 2);
                    cleared.add(at.toImmutable());
                }
            }
        }
        return cleared;
    }

    /**
     * Denies 1.12's ores, springs and sand, gravel and clay patches while a modded biome decorates (last, after every
     * other listener, which still run): the 1.18 features placed their own, and 1.12's patches on a 1.18 river floor
     * over a cave fell as hundreds of falling blocks per run.
     */
    public static final class Deny {
        @net.minecraftforge.fml.common.eventhandler.SubscribeEvent(priority = net.minecraftforge.fml.common.eventhandler.EventPriority.LOWEST)
        public void ore(OreGenEvent.GenerateMinable event) {
            if (decorating > 0 && event.getType() != OreGenEvent.GenerateMinable.EventType.CUSTOM) {
                event.setResult(net.minecraftforge.fml.common.eventhandler.Event.Result.DENY);
            }
        }

        @net.minecraftforge.fml.common.eventhandler.SubscribeEvent(priority = net.minecraftforge.fml.common.eventhandler.EventPriority.LOWEST)
        public void decorate(DecorateBiomeEvent.Decorate event) {
            DecorateBiomeEvent.Decorate.EventType t = event.getType();
            if (decorating > 0 && (t == DecorateBiomeEvent.Decorate.EventType.LAKE_WATER
                    || t == DecorateBiomeEvent.Decorate.EventType.LAKE_LAVA || t == DecorateBiomeEvent.Decorate.EventType.SAND
                    || t == DecorateBiomeEvent.Decorate.EventType.SAND_PASS2 || t == DecorateBiomeEvent.Decorate.EventType.CLAY)) {
                event.setResult(net.minecraftforge.fml.common.eventhandler.Event.Result.DENY);
            }
        }
    }

    /** Both gates, either may leave a kind out (null for none). */
    @Nullable
    static Decorator.TreeGate gate(@Nullable final Decorator.TreeGate a, @Nullable final Decorator.TreeGate b) {
        if (a == null || b == null) {
            return a == null ? b : a;
        }
        return new Decorator.TreeGate() {
            @Override
            public boolean allows(int cx, int cz, int kind) {
                return a.allows(cx, cz, kind) && b.allows(cx, cz, kind);
            }

            @Override
            public boolean allowsAt(int x, int z, int biome, int kind) {
                return a.allowsAt(x, z, biome, kind) && b.allowsAt(x, z, biome, kind);
            }

            @Override
            public boolean hand(String species, int x, int y, int z) {
                return a.hand(species, x, y, z) || b.hand(species, x, y, z);
            }

            @Override
            public boolean handRooted(String species, int x, int y, int z, int rootY) {
                return a.handRooted(species, x, y, z, rootY) || b.handRooted(species, x, y, z, rootY);
            }
        };
    }

    /**
     * Quark's stone revamp: RevampStoneGen denies 1.12's GRANITE, DIORITE and ANDESITE ore events for each stone it
     * generates itself ({@code StoneInfo.enabled}), in every dimension; null when Quark or the feature is absent.
     */
    @Nullable
    static Decorator.TreeGate quarkStones() {
        if (!Loader.isModLoaded("quark")) {
            return null;
        }
        try {
            Class<?> loader = Class.forName("vazkii.quark.base.module.ModuleLoader");
            Class<?> revamp = Class.forName("vazkii.quark.world.feature.RevampStoneGen");
            Method enabled = loader.getMethod("isFeatureEnabled", Class.class);
            if (!(Boolean) enabled.invoke(null, revamp)) {
                return null;
            }
            final boolean granite = stone(revamp, "graniteInfo");
            final boolean diorite = stone(revamp, "dioriteInfo");
            final boolean andesite = stone(revamp, "andesiteInfo");
            if (!granite && !diorite && !andesite) {
                return null;
            }
            CavesAndCliffsBackport.LOGGER.info("Quark's stone revamp places its own{}{}{}: the 1.18 blobs step aside.",
                    granite ? " granite" : "", diorite ? " diorite" : "", andesite ? " andesite" : "");
            return (cx, cz, kind) -> !(kind == Decorator.TreeGate.GRANITE && granite
                    || kind == Decorator.TreeGate.DIORITE && diorite || kind == Decorator.TreeGate.ANDESITE && andesite);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            CavesAndCliffsBackport.LOGGER.warn("Could not ask Quark which stones it generates; the 1.18 granite, diorite "
                    + "and andesite are placed beside its own.", e);
            return null;
        }
    }

    private static boolean stone(Class<?> revamp, String field) throws ReflectiveOperationException {
        Object info = revamp.getField(field).get(null);
        return info != null && info.getClass().getField("enabled").getBoolean(info);
    }
}
