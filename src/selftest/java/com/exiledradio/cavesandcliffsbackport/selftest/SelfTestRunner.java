package com.exiledradio.cavesandcliffsbackport.selftest;

import com.exiledradio.cavesandcliffsbackport.CavesAndCliffsBackport;
import com.exiledradio.cavesandcliffsbackport.common.Content;

import net.minecraft.block.Block;
import net.minecraft.block.properties.IProperty;
import net.minecraft.block.state.IBlockState;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.common.registry.ForgeRegistries;

import java.io.File;
import java.io.PrintWriter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Runs the headless self-tests on a dedicated dev server, then stops it.
 *
 * <pre>    ./gradlew runServer -Pselftest=all      (or a stream name: deepslate, copper, ...)</pre>
 *
 * <p>Waits a second after the server starts, runs each requested test, logs one line per failure and
 * {@code SELFTEST DONE pass=N fail=M}, and writes for {@code tools/check_assets.py}:
 * <ul>
 *   <li>{@code eclipse/selftest-states.txt}: every valid state of every block of this mod, as
 *       {@code registry<TAB>variant<TAB>kind}, where variant is vanilla's state string (properties
 *       sorted by name) and kind is {@code variants} or {@code multipart};</li>
 *   <li>{@code eclipse/selftest-items.txt}: every item model request and the item's translation key.</li>
 * </ul>
 * This class and its tests are compiled in only with {@code -Pselftest} and never reach a release jar.
 */
public final class SelfTestRunner {

    /** Every stream's test. A stream adds its own line. */
    private static final SelfTest[] TESTS = {
            new ScaffoldSelfTest(),
            new DeepslateSelfTest(),
            new CopperSelfTest(),
            new AmethystSelfTest(),
            new DripstoneSelfTest(),
            new LushSelfTest(),
            new PowderSnowSelfTest(),
            new CandleSelfTest(),
            new GlowSquidSelfTest(),
            new AxolotlSelfTest(),
            new GoatSelfTest(),
            new BlocksSelfTest(),
            new ModelParticleSelfTest(),
            new MusicSelfTest(),
            new BiomeWeightsSelfTest(),
            new ClimateWeightsSelfTest(),
            new CaveWeightsSelfTest(),
            new CaveOverrideSelfTest(),
            new FlatBedrockSelfTest(),
            new BedrockOresSelfTest(),
            new LookFeelSelfTest(),
            new WaterlogSelfTest(),
            new HeightSelfTest(),
            new DepthAiSelfTest(),
            new TerrainSelfTest(),
            new PresetsSelfTest(),
            new FloatTerrainSelfTest(),
            new TerrainGapsSelfTest(),
            new TerrainOceanSelfTest(),
            new TerrainFluidSelfTest(),
            new TerrainFlowSelfTest(),
            new TerrainOpeningSelfTest(),
            new RestartSelfTest("restartwhole"),
            new RestartSelfTest("restart1"),
            new RestartSelfTest("restart2"),
            new RestartSelfTest("crash1"),
            new RestartSelfTest("crash2"),
            new UpgradeSelfTest("upgrade1"),
            new UpgradeSelfTest("upgrade2"),
            new UpgradeSelfTest("upgrade3"),
            new IdsSelfTest("ids"),
            new IdsSelfTest("ids2"),
            new HybridSelfTest("hybridnew"),
            new HybridSelfTest("hybridreload"),
            new HybridSelfTest("hybridold1"),
            new HybridSelfTest("hybridold2"),
            new LostCitiesSelfTest("lcworld"),
            new LostCitiesSelfTest("lcplain"),
            new HeightDimensionsSelfTest("heightdims1"),
            new HeightDimensionsSelfTest("heightdims2"),
            new LightEngineSelfTest("alfheimlight1"),
            new LightEngineSelfTest("alfheimlight2"),
            new LightEngineSelfTest("alfheimdump"),
            new LightEngineSelfTest("phosphorlight1"),
            new LightEngineSelfTest("phosphorlight2"),
            new LightEngineSelfTest("phosphordump"),
            new HeightBenchSelfTest(),
            new GenScanSelfTest(),
            new LichenCensusSelfTest(),
            new StructSnowSelfTest(),
            new StructureOrderSelfTest("structorder1"),
            new StructureOrderSelfTest("structorder2"),
            new SpawnLightSelfTest(),
            new ChangesSelfTest(),
            new SmallChangesSelfTest(),
            new LavaChainSelfTest(),
            new ConfigMigrationSelfTest(),
            new AutoUpgradeSelfTest(),
            new OreHeightsSelfTest(),
            new OreStoneVariantsSelfTest(),
            new ModernFeaturesSelfTest(),
            new ForestTreesSelfTest(),
            new BopTreesSelfTest(),
            new BopBordersSelfTest(),
            new FloatingPlantsSelfTest(),
            new FlatSelfTest(),
            new ModCompatSelfTest(),
            new MapModsSelfTest(),
            new CubicSelfTest("cubic"),
            new CubicSelfTest("cubicreload"),
            new CubicSelfTest("cubicref"),
            new CubicSelfTest("cubicbench"),
            // Last, so the earlier streams' test areas stay where they were.
            new ModdedOresSelfTest(),
            new RawOresSelfTest(),
            new RawMachinesSelfTest(),
            new ParityGapsSelfTest(),
            new LegacyLoadSelfTest(),
            new FfdSafetySelfTest(),
            new YungCavesSelfTest(),
            new LocateBiomesSelfTest(),
            new GoatCarrySelfTest(),
            new WaterSpillSelfTest(),
            new GroupsOffSelfTest(),
            new KelpClashSelfTest(),
            new BotaniaSelfTest(),
    };

    private final List<String> wanted;
    private int ticks;

    private SelfTestRunner(List<String> wanted) {
        this.wanted = wanted;
    }

    public static void start(String which) {
        CavesAndCliffsBackport.LOGGER.info("SELFTEST requested: {}", which);
        if ("packprobe".equals(which)) {
            PackProbe.start();
            return;
        }
        if ("hybridrespawn".equals(which)) {
            RespawnProbe.start();
            return;
        }
        MinecraftForge.EVENT_BUS.register(new SelfTestRunner(Arrays.asList(which.split(","))));
    }

    @SubscribeEvent
    public void tick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || ++this.ticks != 20) {
            return;
        }
        MinecraftServer server = FMLCommonHandler.instance().getMinecraftServerInstance();
        WorldServer world = server.getWorld(0);
        Check check = new Check(world);
        try {
            dumpStates(server.getFile("selftest-states.txt"));
            dumpItems(server.getFile("selftest-items.txt"));
        } catch (Exception e) {
            check.fail("dump: " + e);
        }
        for (SelfTest test : TESTS) {
            // The restart and light-engine phases need a server of their own each (tools/terrain/restart.sh, Alfheim or
            // Phosphor installed),
            // the flat test a superflat world (tools/flat/selftest.sh), and the structure snow test a new Caves & Cliffs
            // world (tools/height/selftest.sh structsnow), the world upgrade three servers on one world
            // (tools/height/upgrade.sh): never part of "all".
            boolean all = this.wanted.contains("all") && !(test instanceof RestartSelfTest) && !(test instanceof LightEngineSelfTest)
                    && !(test instanceof UpgradeSelfTest) && !(test instanceof IdsSelfTest)
                    && !(test instanceof HybridSelfTest) && !(test instanceof HeightDimensionsSelfTest)
                    && !(test instanceof FlatSelfTest) && !(test instanceof StructSnowSelfTest)
                    && !(test instanceof LocateBiomesSelfTest)
                    && !(test instanceof SelfTest.ByNameOnly);
            if (all || this.wanted.contains(test.name())) {
                check.section(test.name());
                clearEntities(world);
                try {
                    test.run(check);
                } catch (Throwable t) {
                    CavesAndCliffsBackport.LOGGER.error("SELFTEST {} threw", test.name(), t);
                    check.fail(test.name() + " threw " + t);
                }
            }
        }
        check.report(server.getFile("selftest-report.txt"));
        server.initiateShutdown();
    }

    /**
     * Removes every loaded entity but players, at once (not just marked dead), so a test never meets the mobs, items
     * or projectiles an earlier stream's test left behind: rabbits wander into the next areas, and a goat rams
     * anything within 16 blocks.
     */
    private static void clearEntities(WorldServer world) {
        for (net.minecraft.entity.Entity e : new ArrayList<net.minecraft.entity.Entity>(world.loadedEntityList)) {
            if (!(e instanceof net.minecraft.entity.player.EntityPlayer)) {
                world.removeEntityDangerously(e);
            }
        }
    }

    private static void dumpStates(File file) throws Exception {
        PrintWriter out = new PrintWriter(file, "UTF-8");
        for (Block block : ForgeRegistries.BLOCKS) {
            // Stream O1's forms of other mods' ores have no files: the client makes their blockstates and models.
            if (!CavesAndCliffsBackport.MOD_ID.equals(block.getRegistryName().getNamespace())
                    || com.exiledradio.cavesandcliffsbackport.deepslate.ModdedOres.isForm(block)) {
                continue;
            }
            String kind = Content.multipartBlocks().contains(block) ? "multipart" : "variants";
            for (IBlockState state : block.getBlockState().getValidStates()) {
                out.println(block.getRegistryName() + "\t" + variant(state) + "\t" + kind);
            }
        }
        out.close();
    }

    /** Vanilla's DefaultStateMapper string: properties sorted by name, name=value joined by commas. */
    @SuppressWarnings({"rawtypes", "unchecked"})
    static String variant(IBlockState state) {
        Map<String, String> sorted = new TreeMap<String, String>();
        for (Map.Entry<IProperty<?>, Comparable<?>> e : state.getProperties().entrySet()) {
            IProperty p = e.getKey();
            sorted.put(p.getName(), p.getName((Comparable) e.getValue()));
        }
        if (sorted.isEmpty()) {
            return "normal";
        }
        StringBuilder b = new StringBuilder();
        for (Map.Entry<String, String> e : sorted.entrySet()) {
            if (b.length() > 0) {
                b.append(',');
            }
            b.append(e.getKey()).append('=').append(e.getValue());
        }
        return b.toString();
    }

    private static void dumpItems(File file) throws Exception {
        PrintWriter out = new PrintWriter(file, "UTF-8");
        List<Item> seen = new ArrayList<Item>();
        for (Map.Entry<Item, Map<Integer, String>> e : Content.itemModels().entrySet()) {
            seen.add(e.getKey());
            for (Map.Entry<Integer, String> m : e.getValue().entrySet()) {
                ItemStack stack = new ItemStack(e.getKey(), 1, m.getKey());
                out.println(e.getKey().getRegistryName() + "\t" + m.getKey() + "\t" + m.getValue() + "\t"
                        + e.getKey().getTranslationKey(stack) + ".name");
            }
        }
        for (Item item : ForgeRegistries.ITEMS) {
            if (CavesAndCliffsBackport.MOD_ID.equals(item.getRegistryName().getNamespace()) && !seen.contains(item)
                    && !(item instanceof com.exiledradio.cavesandcliffsbackport.deepslate.ItemModdedDeepslateOre)) {
                out.println(item.getRegistryName() + "\t-\tNO_MODEL_REQUEST\t-");
            }
        }
        out.close();
    }
}
