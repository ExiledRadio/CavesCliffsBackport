package com.exiledradio.cavesandcliffsbackport;

import com.exiledradio.backportcore.worldgen.BiomeWeights;
import com.exiledradio.cavesandcliffsbackport.network.NetworkHandler;

import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.event.FMLInitializationEvent;
import net.minecraftforge.fml.common.event.FMLPostInitializationEvent;
import net.minecraftforge.fml.common.event.FMLPreInitializationEvent;
import net.minecraftforge.fml.common.event.FMLServerStartedEvent;
import net.minecraftforge.fml.common.event.FMLServerStartingEvent;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * Caves & Cliffs Backport: Minecraft 1.17's and 1.18's blocks, items, mobs and caves for 1.12.2.
 *
 * <h2>Layout</h2>
 * One package per stream of content (see {@code docs/PLAN.md}): each registers its own blocks, items,
 * entities and sounds from its own {@code @Mod.EventBusSubscriber} class, behind its own config
 * category's {@code enabled} switch. {@code common} holds what several streams share. This class only
 * calls each stream's lifecycle hooks, one line per stream.
 *
 * <h2>Behavior source</h2>
 * Current Java Edition as minecraft.wiki describes it. Where today's game differs from 1.17 or 1.18,
 * today's wins.
 */
@Mod(
        modid = CavesAndCliffsBackport.MOD_ID,
        name = CavesAndCliffsBackport.MOD_NAME,
        version = CavesAndCliffsBackport.VERSION,
        acceptedMinecraftVersions = "[1.12.2]",
        // Loads before the later updates of the family, so this mod's ownership declarations come first.
        // Newer releases, read by Forge's update check and Backport Core's settings screen.
        updateJSON = "https://raw.githubusercontent.com/ExiledRadio/BackportCore/main/updates/cavesandcliffsbackport.json",
        dependencies = "required-after:backportcore@[1.9.1,);after:lostcities;before:wildupdatebackport;before:trailsandtalesbackport;before:trickytrialsbackport"
)
public final class CavesAndCliffsBackport {

    public static final String MOD_ID = "cavesandcliffsbackport";
    public static final String MOD_NAME = "Caves & Cliffs Backport";
    public static final String VERSION = "@VERSION@";

    public static final Logger LOGGER = LogManager.getLogger(MOD_NAME);

    /**
     * How often lush and dripstone caves generate in Default and the other 1.12 world types: this mod's lines in Backport
     * Core's one {@code biomes.weights} list (Core 1.6.0), set on Core's Biome Weights page. Core read this mod's own
     * list, from before, across once. Caves &amp; Cliffs worlds (1.18 terrain) don't use them.
     */
    public static final BiomeWeights BIOME_WEIGHTS = BiomeWeights.of(MOD_ID)
            .register("lush_caves", 1.0D, "cavesandcliffsbackport:moss_block")
            .register("dripstone_caves", 1.0D, "cavesandcliffsbackport:pointed_dripstone");

    @Mod.Instance(MOD_ID)
    public static CavesAndCliffsBackport instance;

    /** Before any mod's pre-init: what must exist before the first spawn list is read. */
    public CavesAndCliffsBackport() {
        // Changed defaults into an installed config, before Forge reads it into ModConfig.
        ConfigMigration.run();
        com.exiledradio.cavesandcliffsbackport.glowsquid.GlowSquidContent.construct();
    }

    @Mod.EventHandler
    public void preInit(FMLPreInitializationEvent event) {
        // This mod's spawn eggs in Miscellaneous where vanilla lists each mob's (Backport Core's creative
        // placement).
        com.exiledradio.backportcore.creative.CreativePlacement.placeSpawnEggs(MOD_ID);
        NetworkHandler.init();
        com.exiledradio.cavesandcliffsbackport.changes.VanillaSounds.preInit();
        // CraftTweaker's mods.backport.CopperWax and RawOreMachines (Core's docs/CRAFTTWEAKER.md).
        com.exiledradio.backportcore.tweak.RecipeTweaks.register(com.exiledradio.backportcore.tweak.RecipeTweaks.COPPER_WAX,
                MOD_ID, null);
        com.exiledradio.backportcore.tweak.RecipeTweaks.register(com.exiledradio.backportcore.tweak.RecipeTweaks.RAW_ORE_MACHINES,
                MOD_ID, args -> com.exiledradio.cavesandcliffsbackport.deepslate.RawOreMachines.probe());
        // Goats are Backport Core's since 1.6.0: ask for them with our settings.
        com.exiledradio.cavesandcliffsbackport.goat.GoatContent.preInit();
        com.exiledradio.cavesandcliffsbackport.deepslate.DeepslateContent.preInit();
        com.exiledradio.cavesandcliffsbackport.copper.CopperContent.preInit();
        com.exiledradio.cavesandcliffsbackport.amethyst.AmethystContent.preInit();
        com.exiledradio.cavesandcliffsbackport.dripstone.DripstoneContent.preInit();
        com.exiledradio.cavesandcliffsbackport.lush.LushContent.preInit();
        com.exiledradio.cavesandcliffsbackport.powdersnow.PowderSnowContent.preInit();
        com.exiledradio.cavesandcliffsbackport.candle.CandleContent.preInit();
        com.exiledradio.cavesandcliffsbackport.blocks.BlocksContent.preInit();
        com.exiledradio.cavesandcliffsbackport.music.MusicContent.preInit();
        com.exiledradio.cavesandcliffsbackport.lookfeel.LookAndFeel.preInit();
        com.exiledradio.cavesandcliffsbackport.height.HeightContent.preInit(event.getSide().isClient());

        // Client-only setup lives in a class a dedicated server never loads. The call names no client
        // type, so this class verifies on a server - a guarded method here would not.
        if (event.getSide().isClient()) {
            com.exiledradio.cavesandcliffsbackport.client.ClientSetup.init();
        }
    }

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        com.exiledradio.cavesandcliffsbackport.height.DefaultWorldType.serverInit();
        com.exiledradio.cavesandcliffsbackport.common.Compat.init();
        com.exiledradio.cavesandcliffsbackport.common.YungsLawCompat.init();
        com.exiledradio.cavesandcliffsbackport.changes.Mineshafts.init();
        com.exiledradio.cavesandcliffsbackport.caves.CaveWeights.init();
        com.exiledradio.cavesandcliffsbackport.terrain.core.SurfaceBuilder.setFlatBedrock(() -> ModConfig.height.flatBedrock);
        com.exiledradio.cavesandcliffsbackport.changes.SmallChanges.init();
        com.exiledradio.cavesandcliffsbackport.deepslate.DeepslateContent.init();
        com.exiledradio.cavesandcliffsbackport.copper.CopperContent.init();
        com.exiledradio.cavesandcliffsbackport.amethyst.AmethystContent.init();
        com.exiledradio.cavesandcliffsbackport.dripstone.DripstoneContent.init();
        com.exiledradio.cavesandcliffsbackport.lush.LushContent.init();
        com.exiledradio.cavesandcliffsbackport.powdersnow.PowderSnowContent.init();
        com.exiledradio.cavesandcliffsbackport.glowsquid.GlowSquidContent.init();
        if (com.exiledradio.cavesandcliffsbackport.candle.CandleContent.enabled()) {
            com.exiledradio.cavesandcliffsbackport.candle.CandleDispense.register();
        }
        com.exiledradio.cavesandcliffsbackport.blocks.BlocksContent.init();
        com.exiledradio.cavesandcliffsbackport.terrain.ModernStructures.register();
        com.exiledradio.cavesandcliffsbackport.terrain.ModernLocate.register();
        com.exiledradio.cavesandcliffsbackport.compat.lostcities.LostCitiesCompat.init();
    }

    @Mod.EventHandler
    public void postInit(FMLPostInitializationEvent event) {
        com.exiledradio.cavesandcliffsbackport.deepslate.ModdedOres.postInit();
        if (com.exiledradio.cavesandcliffsbackport.copper.CopperContent.enabled()) {
            com.exiledradio.cavesandcliffsbackport.copper.CopperDispense.register();
        }
    }

    @Mod.EventHandler
    public void loadComplete(net.minecraftforge.fml.common.event.FMLLoadCompleteEvent event) {
        com.exiledradio.cavesandcliffsbackport.deepslate.ModdedOres.loadComplete();
    }

    @Mod.EventHandler
    public void serverStarting(FMLServerStartingEvent event) {
        com.exiledradio.cavesandcliffsbackport.common.YungsLawCompat.serverStarting();
        event.registerServerCommand(new com.exiledradio.cavesandcliffsbackport.upgrade.UpgradeCommand());
    }

    /**
     * Starts the headless self-test when a test build asks for one ({@code -Pselftest=<stream>}).
     *
     * <p>Reached by name, so a release jar - which has no test classes - never links against them.
     */
    @Mod.EventHandler
    public void serverStarted(FMLServerStartedEvent event) {
        PatchCheck.runIfAsked();
        String selftest = System.getProperty(MOD_ID + ".selftest");
        if (selftest == null || selftest.isEmpty()) {
            return;
        }
        try {
            Class.forName("com.exiledradio.cavesandcliffsbackport.selftest.SelfTestRunner")
                    .getMethod("start", String.class).invoke(null, selftest);
        } catch (ReflectiveOperationException e) {
            LOGGER.error("SELFTEST DONE pass=0 fail=1: '{}' requested but the test classes are not in this build.", selftest, e);
            // A test run must always end, or it holds its port and its log files.
            net.minecraftforge.fml.common.FMLCommonHandler.instance().getMinecraftServerInstance().initiateShutdown();
        }
    }
}
