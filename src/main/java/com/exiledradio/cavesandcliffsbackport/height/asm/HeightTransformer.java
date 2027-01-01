package com.exiledradio.cavesandcliffsbackport.height.asm;

import net.minecraft.launchwrapper.IClassTransformer;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/** Hands each target class to its patch. Everything else passes through untouched. */
public final class HeightTransformer implements IClassTransformer {

    private final Map<String, ClassPatch> patches = new LinkedHashMap<String, ClassPatch>();

    public HeightTransformer() {
        // The side from FML directly: FML builds the transformers before it hands the plugin its data.
        boolean client = net.minecraftforge.fml.relauncher.FMLLaunchHandler.side().isClient();
        HeightCorePlugin.client = client;
        for (ClassPatch p : all(client)) {
            this.patches.put(p.target, p);
        }
        for (ClassPatch p : modCompat()) {
            this.patches.put(p.target, p);
        }
    }

    /**
     * The patches of other mods' own code that assumes y 0-255 (plan {@code docs/streams/moddedores.md}, O3; hooks in
     * {@code height.compat}). Apart from {@link #all}: those classes exist only with their mod installed (so neither
     * the start-up load check nor the offline drift check knows them), and a miss leaves that class as its mod wrote
     * it without turning extended height off. Both sides.
     */
    public static ClassPatch[] modCompat() {
        return new ClassPatch[] {
                new ModCompatPatches.QuarryPatch(),
                new ModCompatPatches.SpringPopulatePatch(),
                new ModCompatPatches.InjectorPatch(),
                new ModCompatPatches.InjectorResultPatch(),
                new ModCompatPatches.MeteorRubyTickPatch(),
                new ModCompatPatches.MeteorRubyCommandPatch(),
                new ModCompatPatches.ParasitesSpawnerPatch(),
                new ModCompatPatches.ParasitesSpawner110Patch(),
                new ModCompatPatches.StructureGuardPatch(),
                new ModCompatPatches.OtgMaterialPatch(),
                new ModCompatPatches.OtgTeleportPatch(),
                new ModCompatPatches.OtgOrePatch(),
                new ModCompatPatches.ModFogDepthPatch("biomesoplenty.common.handler.FogEventHandler", "postProcessColor", "BopFog"),
                new ModCompatPatches.ModFogDepthPatch("org.orecruncher.dsurround.client.handlers.fog.BiomeFogColorCalculator",
                        "applyPlayerEffects", "DynamicSurroundingsFog"),
                new ModCompatPatches.BedrockFogPatch(),
                new ModCompatPatches.GalacticraftGeneratePatch(),
                new ModCompatPatches.MowzieGenHeightPatch(),
                new ModCompatPatches.RLTweakerRadiusPatch(),
                new ModCompatPatches.AIReducerRadiusPatch(),
                new ModCompatPatches.RLTweakerCollisionPatch(),
                new ModCompatPatches.LycanitesRandomLocationPatch(),
                new ModCompatPatches.RecurrentComplexBedrockPatch(),
                new ModCompatPatches.BedrockOresVeinPatch(),
                new ModCompatPatches.RecurrentComplexMovePatch(),
                new ModCompatPatches.RecurrentComplexPlacerPatch(),
                new ModCompatPatches.RecurrentComplexGeneratorPatch(),
                new ModCompatPatches.RecurrentComplexChunkBoxPatch(),
                new ModCompatPatches.IvToolkitWholeHeightPatch(),
                new ModCompatPatches.LycanitesBlockLocationPatch(),
                new ModCompatPatches.LycanitesCreaturePatch(),
                new ModCompatPatches.BloodmoonSpawnerPatch(),
                new ModCompatPatches.PulsarHeightPatch(),
                new ModCompatPatches.PulsarChunkPatch(),
                new ModCompatPatches.ActiniumHeightPatch(),
                new ModCompatPatches.AusmIndexedSchedulePatch(),
                new ModCompatPatches.AusmSectionPatch(),
                new ModCompatPatches.AusmNothiriumShadowPatch(),
                new ModCompatPatches.BotaniaSubTilePatch("SubTileFunctional"),
                new ModCompatPatches.BotaniaSubTilePatch("SubTileGenerating"),
                new ModCompatPatches.BotaniaFlugelEyePatch(),
                new ModCompatPatches.BotaniaLightRelayPatch(),
                new ModCompatPatches.BotaniaLensMinePatch(),
                new ModCompatPatches.BotaniaMushroomPatch(),
                new ModCompatPatches.BotaniaOrechidPatch(),
                new XaeroPatches.CaveStartPatch(),
                new XaeroPatches.ProcessorPatch(),
                new XaeroPatches.WriterPatch(),
                new XaeroPatches.BlockPatch(),
                new XaeroPatches.SavePatch(),
                new XaeroPatches.TexturePatch(),
                new XaeroPatches.OldCachePatch(),
                new XaeroPatches.SavedChunkPatch(),
                new XaeroPatches.SliderPatch(),
                new XaeroPatches.MinimapTilePatch(),
                new XaeroPatches.MinimapWriterPatch(),
                new JourneyMapPatches.BasePatch(),
                new JourneyMapPatches.CavePatch(),
                new JourneyMapPatches.NetherPatch(),
                new JourneyMapPatches.SurfacePatch(),
                new JourneyMapPatches.TopoPatch(),
                new JourneyMapPatches.ChunkPatch(),
                new JourneyMapPatches.BlockPatch(),
                new JourneyMapPatches.AccessPatch(),
                new JourneyMapPatches.PlayerPatch(),
                new JourneyMapPatches.StatePatch(),
                new JourneyMapPatches.FullscreenPatch(),
                new JourneyMapPatches.WaypointLayerPatch(),
                new JourneyMapPatches.WaypointEditorPatch(),
                new JourneyMapPatches.WaypointParserPatch(),
                new JourneyMapPatches.HeightHelperPatch(),
                new JourneyMapPatches.SnapshotPatch(),
                new JourneyMapPatches.TeleportPatch(),
                new VoxelMapPatches.MinimapPatch(),
                new VoxelMapPatches.WorldMapPatch(),
                new VoxelMapPatches.MapDataPatch(),
                new VoxelMapPatches.RegionPatch(),
                new VoxelMapPatches.ColumnsPatch(),
                new VoxelMapPatches.ScreenPatch(),
                new VoxelMapPatches.TeleportPatch(),
                new MapWriterPatches.RenderPatch(),
                new MapWriterPatches.UndergroundPatch(),
                new MapWriterPatches.ChunkCopyPatch(),
                new HbmPatches.ParallelRaysPatch(),
                new HbmPatches.ChunkUtilPatch(),
                new HbmPatches.FalloutPatch(),
                new HbmPatches.FalloutScratchPatch(),
                new HbmPatches.FalloutUnderGroundPatch(),
                new HbmPatches.BatchedRaysPatch(),
                new HbmPatches.RaysPatch(),
                new HbmPatches.SphereBlocksPatch(),
                new HbmPatches.TomPatch(),
                new HbmPatches.VeinPatch(),
                new HbmPatches.QueuePatch(),
                new HbmPatches.FloorPatch("DepthDeposit", 1, "generateSphere", "generate"),
                new HbmPatches.FloorPatch("BedrockOre", 3, "checkSpawningConditions", "executeOriginalLogic"),
                new HbmPatches.FloorPatch("BedrockOilDeposit", 1, "postGenerate"),
                new HbmPatches.ExcavatorPatch(),
                new HbmPatches.MiningLaserPatch(),
                new HbmPatches.FrackingTowerPatch(),
                new AiPatches.WalkNodeProcessorPatch(),
                new AiPatches.FlyingNodeProcessorPatch(),
                new AiPatches.PathNavigateGroundPatch(),
                new AiPatches.BatPatch(),
                new AiPatches.TeleportPatch(),
        };
    }

    /** Every patch for one side; the self-test and the offline drift check use the same list. */
    public static ClassPatch[] all(boolean client) {
        ClassPatch[] common = {
                new WorldPatch(client),
                new WorldProviderPatch(),
                new ChunkPatch(client),
                new ChunkCachePatch(client),
                new AnvilChunkLoaderPatch(),
                new SPacketChunkDataPatch(),
                new PlayerChunkMapEntryPatch(),
                new SmallPatches.BlockOreGenPatch(),
                new SmallPatches.EntityPatch(),
                new SmallPatches.FallingBlockPatch(),
                new SmallPatches.NetHandlerPlayServerPatch(),
                new SmallPatches.SpawnerPatch(),
                new SmallPatches.VintageFixChunkPatch(),
                new SmallPatches.VintageFixChunkCachePatch(client),
                new SmallPatches.EagleMixinsRadiationPatch(),
                new PortalPatches.BlockPortalPatch(),
                new PortalPatches.BlockPortalSizePatch(),
                new PortalPatches.TeleporterPatch(),
                new AlfheimPatches.LightingEnginePatch(),
                new AlfheimPatches.ChunkMixinPatch(),
                new AlfheimPatches.ChunkCacheMixinPatch(client),
                new PhosphorPatches.LightingEnginePatch(),
                new PhosphorPatches.LightingHooksPatch(),
                new PhosphorPatches.LightingEngineHelpersPatch(),
                new PhosphorPatches.MixinChunkPatch(),
                new PaperFixesPatches.PathingChunkCachePatch(),
                new PaperFixesPatches.WalkNodeProcessorPatch(),
        };
        if (!client) {
            return common;
        }
        ClassPatch[] clientOnly = {
                new ClientPatches.NetHandlerPlayClientPatch(),
                new ClientPatches.WorldClientPatch(),
                new ClientPatches.ViewFrustumPatch(),
                new ClientPatches.RenderGlobalPatch(),
                new ClientPatches.EntityRendererPatch(),
                new ClientPatches.CeleritasManagerPatch(),
                new ClientPatches.CeleritasSectionPatch(),
                new ClientPatches.CeleritasSlicePatch(),
                new ClientPatches.EntityCullingAccessPatch(),
                new ClientPatches.NothiriumWorldUtilPatch(),
                new ClientPatches.NothiriumRenderChunkPatch(),
                new ClientPatches.NothiriumDirectionPatch(true),
                new ClientPatches.NothiriumDirectionPatch(false),
                new ClientPatches.OptiFineChunkVisibilityPatch(),
                new ClientPatches.OptiFineRenderChunkUtilsPatch(),
                new ClientPatches.RenderChunkPatch(),
                new ValkyriePatches.ViewFrustumMixinPatch(),
                new ValkyriePatches.RenderGlobalMixinPatch(),
        };
        ClassPatch[] out = new ClassPatch[common.length + clientOnly.length];
        System.arraycopy(common, 0, out, 0, common.length);
        System.arraycopy(clientOnly, 0, out, common.length, clientOnly.length);
        return out;
    }

    /** The patched classes by name, for the start-up check that loads each one. */
    public static Map<String, Boolean> targets(boolean client) {
        Map<String, Boolean> out = new LinkedHashMap<String, Boolean>();
        for (ClassPatch p : all(client)) {
            if (p.target.startsWith("org.embeddedt.vintagefix.") || p.target.startsWith("dev.redstudio.alfheim.mixin.")
                    || p.target.startsWith("dev.redstudio.valkyrie.mixin.")
                    || p.target.startsWith("me.elephant1214.paperfixes.mixin.")
                    || p.target.startsWith("eaglemixins.mixin.")
                    || p.target.startsWith("me.jellysquid.mods.phosphor.mixins.")) {
                // A mixin class: Mixin reads it (through the transformers) when it applies it; loading it directly
                // is an error.
                continue;
            }
            // Celeritas, Nothirium, VintageFix, OptiFine, Alfheim and Phosphor classes (and EagleMixins', skipped above)
            // exist only with those mods installed.
            out.put(p.target, !p.target.startsWith("org.taumc.") && !p.target.startsWith("meldexun.")
                    && !p.target.startsWith("org.embeddedt.vintagefix.") && !p.target.startsWith("net.optifine.")
                    && !p.target.startsWith("dev.redstudio.alfheim.") && !p.target.startsWith("me.jellysquid.mods.phosphor."));
        }
        return Collections.unmodifiableMap(out);
    }

    /**
     * {@code -Dcavesandcliffsbackport.height.dump=<dir>}: each target class is written there as this transformer
     * receives it (after every earlier transformer, OptiFine's class replacements included), to read the code a
     * pack's other mods leave when a site is not found.
     */
    private static final String DUMP = System.getProperty("cavesandcliffsbackport.height.dump");

    private static void dump(String name, byte[] bytes) {
        try {
            java.io.File f = new java.io.File(DUMP, name + ".class");
            f.getParentFile().mkdirs();
            java.nio.file.Files.write(f.toPath(), bytes);
        } catch (java.io.IOException e) {
            HeightCorePlugin.LOG.warn("Could not dump {}: {}", name, e.toString());
        }
    }

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (basicClass == null) {
            return basicClass;
        }
        ClassPatch patch = this.patches.get(transformedName);
        if (patch == null || !HeightCorePlugin.active && !patch.heightIndependent()) {
            return basicClass;
        }
        if (patch != null && DUMP != null) {
            dump(transformedName, basicClass);
        }
        return patch == null ? basicClass : patch.transform(basicClass);
    }
}
