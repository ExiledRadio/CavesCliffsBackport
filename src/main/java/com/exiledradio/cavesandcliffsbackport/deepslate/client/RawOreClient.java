package com.exiledradio.cavesandcliffsbackport.deepslate.client;

import com.exiledradio.cavesandcliffsbackport.CavesAndCliffsBackport;
import com.exiledradio.cavesandcliffsbackport.deepslate.ModdedOres;
import com.exiledradio.cavesandcliffsbackport.deepslate.ModdedRawOres;

import com.google.common.collect.ImmutableSet;
import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.model.ModelResourceLocation;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.client.resources.IResource;
import net.minecraft.client.resources.IResourceManager;
import net.minecraft.client.resources.IResourcePack;
import net.minecraft.client.resources.data.IMetadataSection;
import net.minecraft.client.resources.data.MetadataSerializer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.client.event.ModelRegistryEvent;
import net.minecraftforge.client.event.TextureStitchEvent;
import net.minecraftforge.client.model.IModel;
import net.minecraftforge.client.model.ModelLoader;
import net.minecraftforge.client.model.ModelLoaderRegistry;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.ReflectionHelper;
import net.minecraftforge.oredict.OreDictionary;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;

import javax.annotation.Nullable;
import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * How other mods' raw ores look ({@link ModdedRawOres}).
 *
 * <p>Each raw ore's item texture {@code cavesandcliffsbackport:item/raw_ores/raw_<metal>} and block texture
 * {@code block/raw_ores/raw_<metal>_block} are made at every resource load and served, with their models and
 * blockstates, by an in-memory pack below every resource pack, so a resource pack can replace them by name:
 * <ul>
 *   <li>a texture from the newer version of the mod whose ore it is, where that mod's art license allows it
 *       ({@link #LICENSED}, shipped in {@code textures/item/raw_ores/<modid>/} with the license beside it,
 *       docs/MODDED_RAW_ORES.md);</li>
 *   <li>otherwise vanilla's raw iron (and raw iron block) recolored with the metal's own colors, from its ingot's
 *       texture, or, with no ingot texture, from its ore's texture minus the stone.</li>
 * </ul>
 */
public final class RawOreClient {

    /** Licensed art, by the mod whose ore it is, in order of preference when several mods' ores drop one raw ore. */
    static final String[] LICENSED = {"mekanism", "techreborn", "forestry", "galacticraftcore", "iceandfire"};

    static final String PACK_NAME = CavesAndCliffsBackport.MOD_ID + ":raw_ores";
    static final String ITEMS = "item/raw_ores/";
    static final String BLOCKS = "block/raw_ores/";

    private static final Map<ResourceLocation, byte[]> FILES = new ConcurrentHashMap<ResourceLocation, byte[]>();
    /** Metal -> where its item texture came from at the last load ("licensed:mekanism", "ingot", "ore", "none"). */
    private static final Map<String, String> SOURCES = new LinkedHashMap<String, String>();

    private RawOreClient() {
    }

    public static void init() {
        MinecraftForge.EVENT_BUS.register(new RawOreClient());
        Minecraft mc = Minecraft.getMinecraft();
        try {
            List<IResourcePack> defaults = ReflectionHelper.getPrivateValue(Minecraft.class, mc, "defaultResourcePacks", "field_110449_ao");
            Pack pack = new Pack();
            defaults.add(pack);
            if (mc.getResourceManager() instanceof net.minecraft.client.resources.SimpleReloadableResourceManager) {
                ((net.minecraft.client.resources.SimpleReloadableResourceManager) mc.getResourceManager()).reloadResourcePack(pack);
            }
        } catch (RuntimeException e) {
            CavesAndCliffsBackport.LOGGER.warn("Raw ores: could not add the texture pack; other mods' raw ores will have no textures.", e);
        }
    }

    /** @return where each metal's texture came from at the last resource load, for the log and tests */
    public static Map<String, String> sources() {
        return Collections.unmodifiableMap(SOURCES);
    }

    @SubscribeEvent
    public void registerModels(ModelRegistryEvent event) {
        for (ModdedRawOres.Metal m : ModdedRawOres.metals()) {
            if (m.own() || m.block() == null) {
                continue;
            }
            ModelLoader.setCustomModelResourceLocation(m.raw(), 0, new ModelResourceLocation(m.raw().getRegistryName(), "inventory"));
            ModelLoader.setCustomModelResourceLocation(Item.getItemFromBlock(m.block()), 0,
                    new ModelResourceLocation(m.block().getRegistryName(), "inventory"));
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Textures

    @SubscribeEvent
    public void stitch(TextureStitchEvent.Pre event) {
        Minecraft mc = Minecraft.getMinecraft();
        if (event.getMap() != mc.getTextureMapBlocks()) {
            return;
        }
        FILES.clear();
        SOURCES.clear();
        IResourceManager rm = mc.getResourceManager();
        BufferedImage itemShape = read(rm, new ResourceLocation(CavesAndCliffsBackport.MOD_ID, "textures/item/raw_iron.png"));
        BufferedImage blockShape = read(rm, new ResourceLocation(CavesAndCliffsBackport.MOD_ID, "textures/block/raw_iron_block.png"));
        BufferedImage stone = read(rm, new ResourceLocation("minecraft", "textures/blocks/stone.png"));
        TextureMap map = event.getMap();
        for (ModdedRawOres.Metal m : ModdedRawOres.metals()) {
            if (m.own() || m.block() == null) {
                continue;
            }
            ResourceLocation itemTex = new ResourceLocation(CavesAndCliffsBackport.MOD_ID, ITEMS + m.path);
            ResourceLocation blockTex = new ResourceLocation(CavesAndCliffsBackport.MOD_ID, BLOCKS + m.path + "_block");
            String source = "none";
            byte[] licensed = null;
            for (String mod : LICENSED) {
                if (m.mods().contains(mod)) {
                    licensed = bytes(rm, new ResourceLocation(CavesAndCliffsBackport.MOD_ID, "textures/" + ITEMS + mod + "/" + m.path + ".png"));
                    if (licensed != null) {
                        source = "licensed:" + mod;
                        break;
                    }
                }
            }
            // The first resource load comes before post-init activates metals: a metal whose ores are known already is drawn.
            boolean known = m.active() || !m.oreNames().isEmpty();
            int[] palette = known ? palette(mc, rm, m, stone) : null;
            if (licensed == null) {
                source = palette != null ? lastPaletteSource : "raw iron's colors";
            }
            if (licensed != null) {
                FILES.put(file(itemTex), licensed);
            } else if (palette != null && itemShape != null) {
                put(file(itemTex), recolor(itemShape, palette));
            } else if (itemShape != null) {
                put(file(itemTex), itemShape);
            }
            if (palette != null && blockShape != null) {
                put(file(blockTex), recolor(blockShape, palette));
            } else if (blockShape != null) {
                put(file(blockTex), blockShape);
            }
            map.registerSprite(itemTex);
            map.registerSprite(blockTex);
            if (known) {
                SOURCES.put(m.name, source);
            }
        }
        if (!SOURCES.isEmpty()) {
            CavesAndCliffsBackport.LOGGER.info("Raw ores: textures {}", SOURCES);
        }
    }

    /**
     * Some mods name their ores and ingots only in init, after the first texture load, and nothing loads textures again
     * before the main menu: their raw ores had raw iron's colors until the player reloaded the resources (Extended
     * Items and Ores). Once, on the first client tick (all mods are loaded then), those are drawn into the atlas where
     * they lie.
     */
    @SubscribeEvent
    public void firstTick(TickEvent.ClientTickEvent event) {
        if (lateDone || event.phase != TickEvent.Phase.END) {
            return;
        }
        lateDone = true;
        Minecraft mc = Minecraft.getMinecraft();
        IResourceManager rm = mc.getResourceManager();
        BufferedImage itemShape = read(rm, new ResourceLocation(CavesAndCliffsBackport.MOD_ID, "textures/item/raw_iron.png"));
        BufferedImage blockShape = read(rm, new ResourceLocation(CavesAndCliffsBackport.MOD_ID, "textures/block/raw_iron_block.png"));
        BufferedImage stone = read(rm, new ResourceLocation("minecraft", "textures/blocks/stone.png"));
        Map<String, String> late = new LinkedHashMap<String, String>();
        for (ModdedRawOres.Metal m : ModdedRawOres.metals()) {
            if (m.own() || m.block() == null || !m.active() || SOURCES.containsKey(m.name)) {
                continue;
            }
            int[] palette = palette(mc, rm, m, stone);
            if (palette != null) {
                redraw(mc, rm, new ResourceLocation(CavesAndCliffsBackport.MOD_ID, ITEMS + m.path), itemShape, palette);
                redraw(mc, rm, new ResourceLocation(CavesAndCliffsBackport.MOD_ID, BLOCKS + m.path + "_block"), blockShape, palette);
            }
            late.put(m.name, palette != null ? lastPaletteSource : "raw iron's colors");
        }
        SOURCES.putAll(late);
        if (!late.isEmpty()) {
            CavesAndCliffsBackport.LOGGER.info("Raw ores: textures of late named ores {}", late);
        }
    }

    private static boolean lateDone;

    private static void redraw(Minecraft mc, IResourceManager rm, ResourceLocation tex, @Nullable BufferedImage shape, int[] palette) {
        TextureAtlasSprite sprite = mc.getTextureMapBlocks().getAtlasSprite(tex.toString());
        if (shape == null || sprite == mc.getTextureMapBlocks().getMissingSprite()
                || sprite.getIconWidth() != shape.getWidth() || sprite.getIconHeight() != shape.getHeight()) {
            return;
        }
        try (IResource r = rm.getResource(file(tex))) {
            if (!PACK_NAME.equals(r.getResourcePackName())) {
                return; // a resource pack's own texture
            }
        } catch (IOException | RuntimeException e) {
            return;
        }
        BufferedImage img = recolor(shape, palette);
        put(file(tex), img);
        int w = img.getWidth();
        int h = img.getHeight();
        mc.getTextureManager().bindTexture(TextureMap.LOCATION_BLOCKS_TEXTURE);
        int levels = GL11.glGetTexParameteri(GL11.GL_TEXTURE_2D, GL12.GL_TEXTURE_MAX_LEVEL);
        if (levels < 0 || levels > 4) {
            levels = 0; // never set: an atlas without mipmaps
        }
        int[][] data = new int[levels + 1][];
        data[0] = img.getRGB(0, 0, w, h, null, 0, w);
        data = net.minecraft.client.renderer.texture.TextureUtil.generateMipmapData(levels, w, data);
        if (sprite.getFrameCount() > 0) {
            sprite.setFramesTextureData(new ArrayList<int[][]>(Collections.singletonList(data)));
        }
        com.exiledradio.backportcore.render.client.AtlasPadding.atlasUpload(data, w, h, sprite.getOriginX(), sprite.getOriginY(), false, false, sprite);
    }

    private static String lastPaletteSource = "none";

    /**
     * The metal's colors, lightest last: the ingot's texture, or the ore's texture minus stone. Null if neither.
     */
    @Nullable
    private static int[] palette(Minecraft mc, IResourceManager rm, ModdedRawOres.Metal m, @Nullable BufferedImage stone) {
        List<ItemStack> ingots = new ArrayList<ItemStack>();
        if (!m.ingot().isEmpty()) {
            ingots.add(m.ingot());
        }
        ingots.addAll(OreDictionary.getOres("ingot" + m.name, false));
        for (ItemStack ingot : ingots) {
            BufferedImage img = itemTexture(rm, ingot);
            if (img != null) {
                int[] p = pixels(img, null);
                if (p.length >= 8) {
                    lastPaletteSource = "ingot";
                    return p;
                }
            }
        }
        for (ModdedOres.Form f : ModdedOres.forms()) {
            if (!f.confirmed() || !m.dropsFrom(f.original)) {
                continue;
            }
            BufferedImage img = blockTexture(mc, rm, f.original);
            if (img != null) {
                int[] p = pixels(img, stone);
                if (p.length >= 8) {
                    lastPaletteSource = "ore";
                    return p;
                }
            }
        }
        return null;
    }

    /** The first texture of an item's model. */
    @Nullable
    private static BufferedImage itemTexture(IResourceManager rm, ItemStack stack) {
        ModelResourceLocation mrl = null;
        try {
            Map<?, ModelResourceLocation> custom = ReflectionHelper.getPrivateValue(ModelLoader.class, null, "customModels");
            for (Map.Entry<?, ModelResourceLocation> e : custom.entrySet()) {
                Object key = e.getKey();
                if (key instanceof org.apache.commons.lang3.tuple.Pair) {
                    org.apache.commons.lang3.tuple.Pair<?, ?> p = (org.apache.commons.lang3.tuple.Pair<?, ?>) key;
                    Object d = p.getLeft();
                    if (d instanceof net.minecraftforge.registries.IRegistryDelegate
                            && ((net.minecraftforge.registries.IRegistryDelegate<?>) d).get() == stack.getItem()
                            && Integer.valueOf(stack.getMetadata()).equals(p.getRight())) {
                        mrl = e.getValue();
                        break;
                    }
                }
            }
        } catch (RuntimeException ignored) {
            // The default name below.
        }
        if (mrl == null && stack.getItem().getRegistryName() != null) {
            mrl = new ModelResourceLocation(stack.getItem().getRegistryName(), "inventory");
        }
        if (mrl == null) {
            return null;
        }
        try {
            IModel model = ModelLoaderRegistry.getModelOrMissing(mrl);
            for (ResourceLocation t : model.getTextures()) {
                if (t.getPath().startsWith("missingno")) {
                    continue;
                }
                BufferedImage img = read(rm, file(t));
                if (img != null) {
                    return img;
                }
            }
        } catch (Exception | LinkageError e) {
            CavesAndCliffsBackport.LOGGER.debug("Raw ores: no model for {}", stack, e);
        }
        return null;
    }

    /** The first texture of a block state's model. */
    @Nullable
    private static BufferedImage blockTexture(Minecraft mc, IResourceManager rm, IBlockState st) {
        try {
            net.minecraft.client.renderer.block.model.ModelManager manager =
                    ReflectionHelper.getPrivateValue(Minecraft.class, mc, "modelManager", "field_175617_aL");
            Block b = st.getBlock();
            ModelResourceLocation mrl = manager.getBlockModelShapes().getBlockStateMapper().getVariants(b).get(st);
            if (mrl == null) {
                return null;
            }
            List<ResourceLocation> textures = new ArrayList<ResourceLocation>();
            collect(mrl, textures, new java.util.HashSet<ResourceLocation>(), 0);
            for (ResourceLocation t : textures) {
                BufferedImage img = read(rm, file(t));
                if (img != null && !t.getPath().contains("stone")) {
                    return img;
                }
            }
        } catch (Exception | LinkageError e) {
            CavesAndCliffsBackport.LOGGER.debug("Raw ores: no model for {}", st, e);
        }
        return null;
    }

    private static void collect(ResourceLocation loc, List<ResourceLocation> list, Set<ResourceLocation> seen, int depth) {
        if (depth > 16 || !seen.add(loc)) {
            return;
        }
        IModel model = ModelLoaderRegistry.getModelOrMissing(loc);
        for (ResourceLocation t : model.getTextures()) {
            if (!t.getPath().startsWith("missingno") && !list.contains(t)) {
                list.add(t);
            }
        }
        for (ResourceLocation parent : model.getDependencies()) {
            collect(parent, list, seen, depth + 1);
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Recoloring

    static int luma(int argb) {
        return (((argb >> 16) & 0xFF) * 299 + ((argb >> 8) & 0xFF) * 587 + (argb & 0xFF) * 114) / 1000;
    }

    /**
     * A texture's opaque pixels, darkest first, without the darkest 10% (outlines) and the lightest 5% (shine). With a
     * stone, only the pixels unlike the stone under them (scaled to the same size): the ore bits.
     */
    static int[] pixels(BufferedImage img, @Nullable BufferedImage stone) {
        int w = img.getWidth();
        int h = Math.min(img.getHeight(), w);
        List<Integer> out = new ArrayList<Integer>();
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int c = img.getRGB(x, y);
                if ((c >>> 24) < 128) {
                    continue;
                }
                if (stone != null) {
                    int s = stone.getRGB(x * stone.getWidth() / w, y * Math.min(stone.getHeight(), stone.getWidth()) / h);
                    if (OrePainter.near(c, s, OrePainter.TOLERANCE + 10)) {
                        continue;
                    }
                }
                out.add(c | 0xFF000000);
            }
        }
        Collections.sort(out, (a, b) -> Integer.compare(luma(a), luma(b)));
        int from = out.size() / 10;
        int to = out.size() - out.size() / 20;
        int[] p = new int[Math.max(0, to - from)];
        for (int i = 0; i < p.length; i++) {
            p[i] = out.get(from + i);
        }
        return p;
    }

    /**
     * The shape with the palette: its shades, darkest to lightest, each get the average color of the same share of
     * the palette, so light and dark spots stay where the shape has them.
     */
    static BufferedImage recolor(BufferedImage shape, int[] palette) {
        int w = shape.getWidth();
        int h = shape.getHeight();
        List<Integer> shades = new ArrayList<Integer>();
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int c = shape.getRGB(x, y) | 0xFF000000;
                if ((shape.getRGB(x, y) >>> 24) != 0 && !shades.contains(c)) {
                    shades.add(c);
                }
            }
        }
        Collections.sort(shades, (a, b) -> Integer.compare(luma(a), luma(b)));
        Map<Integer, Integer> to = new java.util.HashMap<Integer, Integer>();
        int k = shades.size();
        for (int i = 0; i < k; i++) {
            int lo = (int) ((long) palette.length * i / k);
            int hi = Math.max(lo + 1, (int) ((long) palette.length * (i + 1) / k));
            long r = 0, g = 0, b = 0;
            int n = 0;
            for (int j = lo; j < hi && j < palette.length; j++) {
                r += (palette[j] >> 16) & 0xFF;
                g += (palette[j] >> 8) & 0xFF;
                b += palette[j] & 0xFF;
                n++;
            }
            if (n == 0) {
                continue;
            }
            to.put(shades.get(i), (int) (r / n) << 16 | (int) (g / n) << 8 | (int) (b / n));
        }
        BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int c = shape.getRGB(x, y);
                Integer m = to.get(c | 0xFF000000);
                out.setRGB(x, y, (c >>> 24) == 0 || m == null ? c : (c & 0xFF000000) | m);
            }
        }
        return out;
    }

    // ---------------------------------------------------------------------------------------------
    // Files

    private static ResourceLocation file(ResourceLocation sprite) {
        return new ResourceLocation(sprite.getNamespace(), "textures/" + sprite.getPath() + ".png");
    }

    @Nullable
    private static BufferedImage read(IResourceManager rm, ResourceLocation loc) {
        try (IResource r = rm.getResource(loc)) {
            BufferedImage img = ImageIO.read(r.getInputStream());
            return img == null ? null : OrePainter.argb(img);
        } catch (IOException | RuntimeException e) {
            return null;
        }
    }

    @Nullable
    private static byte[] bytes(IResourceManager rm, ResourceLocation loc) {
        try (IResource r = rm.getResource(loc)) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            InputStream in = r.getInputStream();
            for (int n; (n = in.read(buf)) > 0; ) {
                out.write(buf, 0, n);
            }
            return out.toByteArray();
        } catch (IOException | RuntimeException e) {
            return null;
        }
    }

    private static void put(ResourceLocation file, BufferedImage img) {
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            ImageIO.write(img, "png", out);
            FILES.put(file, out.toByteArray());
        } catch (IOException ignored) {
            // No texture: the missing texture shows.
        }
    }

    /** For the client self-test: a served file. */
    @Nullable
    public static byte[] served(ResourceLocation file) {
        return FILES.get(file);
    }

    /** Serves the raw ores' blockstates, models and the textures made at the last stitch. Below every resource pack. */
    static final class Pack implements IResourcePack {

        @Nullable
        private static ModdedRawOres.Metal metal(String path, String folder, String ext, boolean block) {
            if (!path.startsWith(folder) || !path.endsWith(ext)) {
                return null;
            }
            String name = path.substring(folder.length(), path.length() - ext.length());
            if (block) {
                if (!name.endsWith("_block")) {
                    return null;
                }
                name = name.substring(0, name.length() - "_block".length());
            }
            for (ModdedRawOres.Metal m : ModdedRawOres.metals()) {
                if (!m.own() && m.block() != null && m.path.equals(name)) {
                    return m;
                }
            }
            return null;
        }

        @Nullable
        private static String json(ResourceLocation loc) {
            if (!CavesAndCliffsBackport.MOD_ID.equals(loc.getNamespace())) {
                return null;
            }
            String p = loc.getPath();
            String id = CavesAndCliffsBackport.MOD_ID;
            ModdedRawOres.Metal m = metal(p, "blockstates/", ".json", true);
            if (m != null) {
                String model = id + ":" + m.path + "_block";
                return "{\"variants\":{\"normal\":{\"model\":\"" + model + "\"},\"inventory\":{\"model\":\"" + model + "\"}}}";
            }
            m = metal(p, "models/block/", ".json", true);
            if (m != null) {
                return "{\"parent\":\"block/cube_all\",\"textures\":{\"all\":\"" + id + ":" + BLOCKS + m.path + "_block\"}}";
            }
            m = metal(p, "models/item/", ".json", true);
            if (m != null) {
                return "{\"parent\":\"" + id + ":block/" + m.path + "_block\"}";
            }
            m = metal(p, "models/item/", ".json", false);
            if (m != null) {
                return "{\"parent\":\"item/generated\",\"textures\":{\"layer0\":\"" + id + ":" + ITEMS + m.path + "\"}}";
            }
            return null;
        }

        @Override
        public InputStream getInputStream(ResourceLocation location) throws IOException {
            byte[] b = FILES.get(location);
            if (b == null) {
                String j = json(location);
                b = j == null ? null : j.getBytes(StandardCharsets.UTF_8);
            }
            if (b == null) {
                throw new FileNotFoundException(location.toString());
            }
            return new ByteArrayInputStream(b);
        }

        @Override
        public boolean resourceExists(ResourceLocation location) {
            if (!CavesAndCliffsBackport.MOD_ID.equals(location.getNamespace())) {
                return false;
            }
            String p = location.getPath();
            if (p.startsWith("textures/" + ITEMS) || p.startsWith("textures/" + BLOCKS)) {
                return FILES.containsKey(location);
            }
            return p.contains("raw_") && json(location) != null;
        }

        @Override
        public Set<String> getResourceDomains() {
            return ImmutableSet.of(CavesAndCliffsBackport.MOD_ID);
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
            return PACK_NAME;
        }
    }
}
