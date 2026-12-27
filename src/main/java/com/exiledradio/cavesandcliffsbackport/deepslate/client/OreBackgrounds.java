package com.exiledradio.cavesandcliffsbackport.deepslate.client;

import com.exiledradio.backportcore.client.TextureLayers;
import com.exiledradio.cavesandcliffsbackport.CavesAndCliffsBackport;
import com.exiledradio.cavesandcliffsbackport.ModConfig;
import com.exiledradio.cavesandcliffsbackport.deepslate.ModdedOres;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.IResource;
import net.minecraft.client.resources.IResourcePack;
import net.minecraft.client.resources.SimpleReloadableResourceManager;
import net.minecraft.client.resources.data.IMetadataSection;
import net.minecraft.client.resources.data.MetadataSerializer;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.client.event.TextureStitchEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.ReflectionHelper;

import javax.annotation.Nullable;
import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Ores show the stone and deepslate in use behind them ({@code deepslate.oreBackgrounds}). A resource pack that changes
 * stone or deepslate rarely has every mod's ores, so those stayed on the old rock. Here each ore texture (vanilla's,
 * this mod's, any mod's, a pack's ContentTweaker ones) drawn on a look of stone or deepslate that is not in use gets
 * the one in use, and nothing else of it changes ({@link OreBackground}).
 *
 * <p>An in-memory pack above every mod's files and below every resource pack the player picks, so an ore a resource
 * pack draws itself is never asked for here and stays as its author made it. Each texture is looked at once per load,
 * when the block atlas asks for it. The deepslate forms of other mods' ores ({@link ModdedOreClient}) are painted on the
 * deepslate in use already, from the ores' own files: this pack answers only once they are done.
 */
public final class OreBackgrounds {

    private static final ResourceLocation STONE = new ResourceLocation("minecraft", "textures/blocks/stone.png");
    private static final ResourceLocation DEEPSLATE = new ResourceLocation(CavesAndCliffsBackport.MOD_ID, "textures/block/deepslate.png");
    /** No change for this file. */
    private static final byte[] NONE = new byte[0];

    private static final Map<ResourceLocation, byte[]> DONE = new ConcurrentHashMap<ResourceLocation, byte[]>();
    /** The looks of stone and deepslate at this load; empty while nothing is served. */
    private static volatile List<OreBackground.Rock> rocks = Collections.emptyList();

    /** Resource Loader's pack below the player's resource packs, by its name. */
    private static final String RESOURCE_LOADER = "CustomResources";

    private final List<IResourcePack> defaults;
    private final Pack pack;
    /** By domain, the packs under this one at this load. */
    private final Map<String, List<IResourcePack>> below = new ConcurrentHashMap<String, List<IResourcePack>>();

    private OreBackgrounds(List<IResourcePack> defaults) {
        this.defaults = defaults;
        this.pack = new Pack();
    }

    public static void init() {
        try {
            Minecraft mc = Minecraft.getMinecraft();
            List<IResourcePack> defaults = ReflectionHelper.getPrivateValue(Minecraft.class, mc, "defaultResourcePacks", "field_110449_ao");
            OreBackgrounds me = new OreBackgrounds(defaults);
            defaults.add(me.pack);
            // The startup reload has happened, the first texture load has not. Its place is set at each stitch.
            if (mc.getResourceManager() instanceof SimpleReloadableResourceManager) {
                ((SimpleReloadableResourceManager) mc.getResourceManager()).reloadResourcePack(me.pack);
            }
            MinecraftForge.EVENT_BUS.register(me);
        } catch (RuntimeException e) {
            CavesAndCliffsBackport.LOGGER.warn("Ore backgrounds: could not add the texture pack; ores keep the stone they were drawn on.", e);
        }
    }

    /** @return the ore textures changed at this load so far (the log, the client self-test) */
    public static Set<ResourceLocation> changed() {
        Set<ResourceLocation> out = new LinkedHashSet<ResourceLocation>();
        for (Map.Entry<ResourceLocation, byte[]> e : DONE.entrySet()) {
            if (e.getValue() != NONE) {
                out.add(e.getKey());
            }
        }
        return out;
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public void stop(TextureStitchEvent.Pre event) {
        if (event.getMap() == Minecraft.getMinecraft().getTextureMapBlocks()) {
            rocks = Collections.emptyList();
            DONE.clear();
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void start(TextureStitchEvent.Pre event) {
        Minecraft mc = Minecraft.getMinecraft();
        if (event.getMap() != mc.getTextureMapBlocks() || !ModConfig.deepslate.oreBackgrounds) {
            return;
        }
        this.place(mc);
        List<OreBackground.Rock> now = new ArrayList<OreBackground.Rock>();
        BufferedImage stone = current(mc, STONE);
        if (stone != null) {
            now.add(new OreBackground.Rock(stone, stone));
            for (BufferedImage look : stoneLooks(mc)) {
                now.add(new OreBackground.Rock(look, stone));
            }
        }
        BufferedImage deepslate = current(mc, DEEPSLATE);
        BufferedImage own = ownDeepslate();
        if (deepslate != null && own != null) {
            now.add(new OreBackground.Rock(deepslate, deepslate));
            now.add(new OreBackground.Rock(own, deepslate));
        }
        rocks = now;
    }

    @SubscribeEvent
    public void done(TextureStitchEvent.Post event) {
        Set<ResourceLocation> all = changed();
        if (event.getMap() != Minecraft.getMinecraft().getTextureMapBlocks() || all.isEmpty()) {
            return;
        }
        Map<String, Integer> byMod = new TreeMap<String, Integer>();
        for (ResourceLocation r : all) {
            byMod.merge(r.getNamespace(), 1, Integer::sum);
        }
        CavesAndCliffsBackport.LOGGER.info("Ore backgrounds: {} ore textures show the stone or deepslate in use {}", all.size(), byMod);
    }

    /**
     * Moves this pack right above the last of the default packs, in every domain: mods add theirs at any time, and a
     * pack added to the running manager starts above the player's resource packs. Resource Loader puts a modpack's
     * {@code resources} folder (RLCraft Dregora's ContentTweaker ores) between the two, outside the default packs.
     */
    private void place(Minecraft mc) {
        this.below.clear();
        try {
            if (!(mc.getResourceManager() instanceof SimpleReloadableResourceManager)) {
                return;
            }
            Map<String, net.minecraft.client.resources.FallbackResourceManager> domains = ReflectionHelper.getPrivateValue(
                    SimpleReloadableResourceManager.class, (SimpleReloadableResourceManager) mc.getResourceManager(), "domainResourceManagers", "field_110548_a");
            for (Map.Entry<String, net.minecraft.client.resources.FallbackResourceManager> e : domains.entrySet()) {
                List<IResourcePack> packs = ReflectionHelper.getPrivateValue(net.minecraft.client.resources.FallbackResourceManager.class, e.getValue(), "resourcePacks", "field_110540_a");
                packs.remove(this.pack);
                int at = 0;
                for (int i = 0; i < packs.size(); i++) {
                    if (this.defaults.contains(packs.get(i)) || RESOURCE_LOADER.equals(packs.get(i).getPackName())) {
                        at = i + 1;
                    }
                }
                this.below.put(e.getKey(), new ArrayList<IResourcePack>(packs.subList(0, at)));
                packs.add(at, this.pack);
            }
        } catch (RuntimeException e) {
            CavesAndCliffsBackport.LOGGER.debug("Ore backgrounds: kept the pack's place", e);
        }
    }

    /** 1.12.2's stone and each of Backport Core's texture layers'. */
    private static List<BufferedImage> stoneLooks(Minecraft mc) {
        List<BufferedImage> out = new ArrayList<BufferedImage>();
        try (InputStream in = mc.getResourcePackRepository().rprDefaultResourcePack.getInputStream(STONE)) {
            add(out, in);
        } catch (IOException | RuntimeException e) {
            CavesAndCliffsBackport.LOGGER.debug("Ore backgrounds: no 1.12.2 stone", e);
        }
        String file = "assets/" + STONE.getNamespace() + "/" + STONE.getPath();
        for (TextureLayers.Layer layer : TextureLayers.all()) {
            if (layer.has(file)) {
                try (InputStream in = TextureLayers.class.getResourceAsStream(layer.resource(file))) {
                    add(out, in);
                } catch (IOException | RuntimeException e) {
                    CavesAndCliffsBackport.LOGGER.debug("Ore backgrounds: no stone in layer {}", layer, e);
                }
            }
        }
        return out;
    }

    private static void add(List<BufferedImage> list, @Nullable InputStream in) throws IOException {
        BufferedImage img = in == null ? null : ImageIO.read(in);
        if (img != null) {
            list.add(OrePainter.argb(img));
        }
    }

    /** 1.17's deepslate, as this mod ships it. */
    @Nullable
    static BufferedImage ownDeepslate() {
        try (InputStream in = OreBackgrounds.class.getResourceAsStream("/assets/" + DEEPSLATE.getNamespace() + "/" + DEEPSLATE.getPath())) {
            BufferedImage img = in == null ? null : ImageIO.read(in);
            return img == null ? null : OrePainter.argb(img);
        } catch (IOException | RuntimeException e) {
            return null;
        }
    }

    @Nullable
    private static BufferedImage current(Minecraft mc, ResourceLocation loc) {
        try (IResource r = mc.getResourceManager().getResource(loc)) {
            BufferedImage img = ImageIO.read(r.getInputStream());
            return img == null ? null : OrePainter.argb(img);
        } catch (IOException | RuntimeException e) {
            return null;
        }
    }

    /** @return whether the file is an ore's block texture */
    static boolean candidate(ResourceLocation loc) {
        String p = loc.getPath();
        int folder = p.startsWith("textures/blocks/") ? 16 : p.startsWith("textures/block/") ? 15 : 0;
        return folder != 0 && p.endsWith(".png") && !p.startsWith(ModdedOreClient.ORES, 9)
                && ModdedOres.oreName(p.substring(folder, p.length() - 4));
    }

    private final class Pack implements IResourcePack {

        private final ThreadLocal<Boolean> asking = new ThreadLocal<Boolean>();

        /** The pack under this one that has the file, the topmost first; or null. */
        @Nullable
        private IResourcePack below(ResourceLocation loc) {
            List<IResourcePack> packs = OreBackgrounds.this.below.get(loc.getNamespace());
            if (packs == null) {
                packs = OreBackgrounds.this.defaults;
            }
            for (int i = packs.size() - 1; i >= 0; i--) {
                IResourcePack p = packs.get(i);
                try {
                    if (p != this && p.resourceExists(loc)) {
                        return p;
                    }
                } catch (RuntimeException ignored) {
                    // A broken pack serves nothing here.
                }
            }
            return null;
        }

        private byte[] changed(ResourceLocation loc) {
            byte[] done = DONE.get(loc);
            if (done != null) {
                return done;
            }
            List<OreBackground.Rock> now = rocks;
            byte[] out = NONE;
            IResourcePack from = now.isEmpty() ? null : this.below(loc);
            if (from != null) {
                try (InputStream in = from.getInputStream(loc)) {
                    BufferedImage img = ImageIO.read(in);
                    BufferedImage swapped = img == null ? null : OreBackground.swap(OrePainter.argb(img), now);
                    if (swapped != null) {
                        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
                        ImageIO.write(swapped, "png", bytes);
                        out = bytes.toByteArray();
                    }
                } catch (IOException | RuntimeException e) {
                    CavesAndCliffsBackport.LOGGER.debug("Ore backgrounds: could not read {}", loc, e);
                }
            }
            DONE.put(loc, out);
            return out;
        }

        @Nullable
        private ResourceLocation imageOf(ResourceLocation meta) {
            String p = meta.getPath();
            return p.endsWith(".png.mcmeta") ? new ResourceLocation(meta.getNamespace(), p.substring(0, p.length() - 7)) : null;
        }

        @Override
        public InputStream getInputStream(ResourceLocation loc) throws IOException {
            ResourceLocation image = this.imageOf(loc);
            if (image != null) {
                IResourcePack from = candidate(image) && this.changed(image) != NONE ? this.below(loc) : null;
                if (from != null) {
                    return from.getInputStream(loc);
                }
            } else if (candidate(loc)) {
                byte[] b = this.changed(loc);
                if (b != NONE) {
                    return new ByteArrayInputStream(b);
                }
            }
            throw new FileNotFoundException(loc.toString());
        }

        @Override
        public boolean resourceExists(ResourceLocation loc) {
            if (rocks.isEmpty()) {
                return false;
            }
            ResourceLocation image = this.imageOf(loc);
            if (image != null) {
                return candidate(image) && this.changed(image) != NONE && this.below(loc) != null;
            }
            return candidate(loc) && this.changed(loc) != NONE;
        }

        /**
         * Every other default pack's domains: asked at each resource load. Backport Core has a pack that answers the
         * same way, with this one's among them: asked again while it is asking, this one has none to add.
         */
        @Override
        public Set<String> getResourceDomains() {
            Set<String> out = new LinkedHashSet<String>();
            if (this.asking.get() != null) {
                return out;
            }
            this.asking.set(Boolean.TRUE);
            try {
                for (IResourcePack p : OreBackgrounds.this.defaults) {
                    if (p != this) {
                        try {
                            out.addAll(p.getResourceDomains());
                        } catch (RuntimeException ignored) {
                            // Not ours to fix.
                        }
                    }
                }
            } finally {
                this.asking.remove();
            }
            return out;
        }

        @Nullable
        @Override
        public <T extends IMetadataSection> T getPackMetadata(MetadataSerializer serializer, String section) {
            return null;
        }

        @Override
        public BufferedImage getPackImage() throws IOException {
            throw new FileNotFoundException("pack.png");
        }

        @Override
        public String getPackName() {
            return CavesAndCliffsBackport.MOD_ID + ":ore_backgrounds";
        }
    }
}
