package com.exiledradio.cavesandcliffsbackport.selftest;

import com.exiledradio.cavesandcliffsbackport.CavesAndCliffsBackport;
import com.exiledradio.cavesandcliffsbackport.deepslate.DeepslateContent;
import com.exiledradio.cavesandcliffsbackport.deepslate.ModdedOres;
import com.exiledradio.cavesandcliffsbackport.deepslate.client.ModdedOreClient;

import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiMainMenu;
import net.minecraft.client.renderer.block.model.IBakedModel;
import net.minecraft.client.renderer.block.model.ModelResourceLocation;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.init.Blocks;
import net.minecraft.server.integrated.IntegratedServer;
import net.minecraft.util.ScreenShotHelper;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.GameType;
import net.minecraft.world.WorldServer;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.WorldType;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

import java.io.File;
import java.io.PrintWriter;
import java.util.ArrayList;
import java.util.List;

/**
 * Stream O1's client test: every form's textures were drawn and are in the atlas, every confirmed form is drawn from
 * its ore's own model, and a wall in a superflat world shows the originals (top row) over their deepslate forms (bottom
 * row), with vanilla's iron ore over 1.18's deepslate iron ore on the left for comparison
 * ({@code screenshots/cc_moddedores_grid.png}); then every confirmed form face on and side by side, after 1.18's own
 * deepslate ores, to hold their backgrounds against each other ({@code cc_moddedores_forms.png}). Then F3 + T:
 * everything is drawn again.
 *
 * <pre>    ./gradlew runClient -Pclienttest=moddedores</pre>
 */
public final class ModdedOresClientSelfTest {

    private static final String WORLD = "cc_moddedores_selftest";

    private final List<String> failures = new ArrayList<String>();
    private int passed;
    private int state;
    private int wait;
    private String shot;

    public static void start(String mode) {
        MinecraftForge.EVENT_BUS.register(new ModdedOresClientSelfTest());
        CavesAndCliffsBackport.LOGGER.info("CLIENT SELFTEST {} requested", mode);
    }

    @SubscribeEvent
    public void render(TickEvent.RenderTickEvent event) {
        if (event.phase == TickEvent.Phase.END && this.shot != null) {
            Minecraft mc = Minecraft.getMinecraft();
            ScreenShotHelper.saveScreenshot(mc.gameDir, this.shot, mc.displayWidth, mc.displayHeight, mc.getFramebuffer());
            CavesAndCliffsBackport.LOGGER.info("CLIENT SELFTEST screenshot {}", this.shot);
            this.shot = null;
        }
    }

    @SubscribeEvent
    public void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END || this.state == 99) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        if (this.wait > 0) {
            this.wait--;
            return;
        }
        try {
            step(mc);
        } catch (Throwable t) {
            CavesAndCliffsBackport.LOGGER.error("CLIENT SELFTEST threw", t);
            fail("threw " + t);
            finish(mc);
        }
    }

    private void step(Minecraft mc) {
        switch (this.state) {
            case 0:
                if (!(mc.currentScreen instanceof GuiMainMenu)) {
                    return;
                }
                mc.gameSettings.pauseOnLostFocus = false;
                bigWindow(mc);
                checkAssets(mc, "at startup");
                mc.getSaveLoader().deleteWorldDirectory(WORLD);
                mc.launchIntegratedServer(WORLD, WORLD, new WorldSettings(1718L, GameType.CREATIVE, false, false, WorldType.FLAT));
                this.state = 1;
                return;
            case 1:
                if (mc.world == null || mc.player == null || mc.getIntegratedServer() == null) {
                    return;
                }
                buildWall(mc);
                this.wait = 80;
                this.state = 2;
                return;
            case 2:
                this.shot = "cc_moddedores_grid.png";
                this.wait = 5;
                this.state = 3;
                return;
            case 3:
                // The forms alone, face on and side by side, to hold their backgrounds against each other.
                lookAtForms(mc);
                this.wait = 60;
                this.state = 4;
                return;
            case 4:
                this.shot = "cc_moddedores_forms.png";
                this.wait = 5;
                this.state = 5;
                return;
            case 5:
                lookAtGrid(mc);
                // F3 + T.
                mc.refreshResources();
                checkAssets(mc, "after a reload");
                this.wait = 60;
                this.state = 6;
                return;
            case 6:
                this.shot = "cc_moddedores_grid_reloaded.png";
                this.wait = 5;
                this.state = 7;
                return;
            case 7:
                // In deepslate, as they generate: a floor seen from above (their top faces), then a wall face on.
                lookAtScene(mc, true);
                this.wait = 60;
                this.state = 8;
                return;
            case 8:
                this.shot = "cc_moddedores_floor.png";
                this.wait = 5;
                this.state = 9;
                return;
            case 9:
                lookAtScene(mc, false);
                this.wait = 60;
                this.state = 10;
                return;
            case 10:
                this.shot = "cc_moddedores_wall.png";
                this.wait = 5;
                this.state = 11;
                return;
            default:
                finish(mc);
        }
    }

    /** 1920 x 1080, so a screenshot shows a texture's pixels. */
    private static void bigWindow(Minecraft mc) {
        try {
            org.lwjgl.opengl.Display.setDisplayMode(new org.lwjgl.opengl.DisplayMode(1920, 1080));
            java.lang.reflect.Method resize = net.minecraftforge.fml.relauncher.ReflectionHelper.findMethod(Minecraft.class, "resize", "func_71370_a", int.class, int.class);
            resize.invoke(mc, 1920, 1080);
        } catch (Exception e) {
            CavesAndCliffsBackport.LOGGER.info("CLIENT SELFTEST window kept at {} x {}", mc.displayWidth, mc.displayHeight, e);
        }
    }

    private void checkAssets(Minecraft mc, String when) {
        TextureMap atlas = mc.getTextureMapBlocks();
        TextureAtlasSprite missing = atlas.getMissingSprite();
        for (ModdedOres.Form f : ModdedOres.forms()) {
            TextureAtlasSprite s = atlas.getAtlasSprite(ModdedOreClient.formSprite(f).toString());
            ok(s != missing, when + ": " + f + "'s texture is in the atlas");
            IBakedModel m = mc.getBlockRendererDispatcher().getBlockModelShapes().getModelManager().getModel(new ModelResourceLocation(f.block().getRegistryName(), "normal"));
            ok(m != mc.getBlockRendererDispatcher().getBlockModelShapes().getModelManager().getMissingModel(), when + ": " + f + " has a model");
            ok(mc.getBlockRendererDispatcher().getModelForState(f.block().getDefaultState()) != mc.getBlockRendererDispatcher().getBlockModelShapes().getModelManager().getMissingModel(),
                    when + ": " + f + "'s state has a model");
            eq("retextured", ModdedOreClient.baked().get(f.block()), when + ": " + f + " is drawn from its ore's model");
            TextureAtlasSprite particle = m.getParticleTexture();
            ok(!f.confirmed() || particle != null && particle.getIconName().startsWith(CavesAndCliffsBackport.MOD_ID + ":block/deepslate_ores/"),
                    when + ": " + f + "'s particle is a redrawn texture: " + (particle == null ? null : particle.getIconName()));
        }
        // Raw ores (ModdedRawOres): the stand-in tin's raw ore and block have textures and models; its icon is drawn
        // from its ingot's colors (iron's, through StandInOresClient).
        com.exiledradio.cavesandcliffsbackport.deepslate.ModdedRawOres.Metal tin = com.exiledradio.cavesandcliffsbackport.deepslate.ModdedRawOres.metal("Tin");
        if (tin != null) {
            TextureAtlasSprite rawSprite = atlas.getAtlasSprite(CavesAndCliffsBackport.MOD_ID + ":item/raw_ores/raw_tin");
            TextureAtlasSprite blockSprite = atlas.getAtlasSprite(CavesAndCliffsBackport.MOD_ID + ":block/raw_ores/raw_tin_block");
            ok(rawSprite != missing, when + ": raw tin's texture is in the atlas");
            ok(blockSprite != missing, when + ": the raw tin block's texture is in the atlas");
            eq("ingot", com.exiledradio.cavesandcliffsbackport.deepslate.client.RawOreClient.sources().get("Tin"), when + ": raw tin's colors come from its ingot");
            net.minecraft.client.renderer.block.model.IBakedModel missingModel = mc.getBlockRendererDispatcher().getBlockModelShapes().getModelManager().getMissingModel();
            ok(mc.getRenderItem().getItemModelWithOverrides(new net.minecraft.item.ItemStack(tin.raw()), null, null) != missingModel, when + ": raw tin has an item model");
            ok(mc.getBlockRendererDispatcher().getModelForState(tin.block().getDefaultState()) != missingModel, when + ": the raw tin block has a model");
            byte[] png = com.exiledradio.cavesandcliffsbackport.deepslate.client.RawOreClient.served(
                    new net.minecraft.util.ResourceLocation(CavesAndCliffsBackport.MOD_ID, "textures/item/raw_ores/raw_tin.png"));
            ok(png != null && png.length > 0, when + ": raw tin's texture was drawn");
            if (png != null) {
                try {
                    java.nio.file.Files.write(new java.io.File(mc.gameDir, "cc_raw_tin_generated.png").toPath(), png);
                } catch (java.io.IOException ignored) {
                    // Only for a look.
                }
            }
            eq("Raw Tin", new net.minecraft.item.ItemStack(tin.raw()).getDisplayName(), when + ": raw tin's name");
        }
        for (String vanilla : new String[] {"minecraft:blocks/iron_ore", "minecraft:blocks/diamond_ore", "minecraft:blocks/emerald_ore", "minecraft:blocks/redstone_ore"}) {
            ok(ModdedOreClient.redrawn().containsKey(vanilla), when + ": " + vanilla + " was redrawn on deepslate");
        }
        // Textures with no stone under them (a Nether or sand ore's) are kept; a confirmed form must not use one.
        CavesAndCliffsBackport.LOGGER.info("CLIENT SELFTEST {}: textures kept as they are: {}", when, ModdedOreClient.kept());
        // Texture families: vanilla's ores (the stand-ins' textures) are one drawing on one stone, so a family cuts them.
        CavesAndCliffsBackport.LOGGER.info("CLIENT SELFTEST {}: texture families: {}", when, ModdedOreClient.families());
        for (String vanilla : new String[] {"minecraft:blocks/iron_ore", "minecraft:blocks/diamond_ore", "minecraft:blocks/emerald_ore"}) {
            ok(ModdedOreClient.families().containsKey(vanilla), when + ": " + vanilla + " was cut by a texture family");
        }
        for (String real : new String[] {"thermalfoundation:blocks/ore/ore_silver", "thermalfoundation:blocks/ore/ore_platinum",
                "immersiveengineering:blocks/ore_nickel", "immersiveengineering:blocks/ore_silver"}) {
            if (ModdedOreClient.redrawn().containsKey(real)) {
                ok(ModdedOreClient.families().containsKey(real), when + ": " + real + " (grey specks) was cut by a texture family");
            }
        }
        shaderIds(when);
    }

    /**
     * With OptiFine and a shader pack: every form gets its original's shader block id, as OptiFine itself answers it
     * (its own lookup by block number and metadata); a form whose original has none keeps its own number, as the
     * original does.
     */
    private void shaderIds(String when) {
        try {
            Class<?> shaders = Class.forName("net.optifine.shaders.Shaders");
            if (shaders.getMethod("getShaderPack").invoke(null) == null) {
                CavesAndCliffsBackport.LOGGER.info("CLIENT SELFTEST {}: OptiFine without a shader pack; shader ids not checked", when);
                return;
            }
            java.lang.reflect.Method alias = Class.forName("net.optifine.shaders.BlockAliases").getMethod("getBlockAliasId", int.class, int.class);
            int given = 0;
            for (ModdedOres.Form f : ModdedOres.forms()) {
                if (!f.confirmed()) {
                    continue;
                }
                int id = net.minecraft.block.Block.getIdFromBlock(f.original.getBlock());
                int original = (Integer) alias.invoke(null, id, f.original.getBlock().getMetaFromState(f.original));
                int formId = net.minecraft.block.Block.getIdFromBlock(f.block());
                int form = (Integer) alias.invoke(null, formId, 0);
                if (original == id) {
                    eq(formId, form, when + ": " + f + " has no shader id, as its ore has none");
                } else {
                    eq(original, form, when + ": " + f + " has its ore's shader id");
                    given++;
                }
            }
            CavesAndCliffsBackport.LOGGER.info("CLIENT SELFTEST {}: shader ids: {} forms have their ore's; file: {}", when, given, ModdedOreClient.shaderIds());
            // Our own blocks by their vanilla names: a pack that names deepslate_iron_ore gives ours its id.
            CavesAndCliffsBackport.LOGGER.info("CLIENT SELFTEST {}: shader ids by vanilla name: {}", when, ModdedOreClient.shaderNamed());
            net.minecraft.block.Block iron = DeepslateContent.BLOCKS.get("deepslate_iron_ore");
            if (ModdedOreClient.shaderNamed().contains(iron.getRegistryName().toString())) {
                int ironId = net.minecraft.block.Block.getIdFromBlock(iron);
                ok((Integer) alias.invoke(null, ironId, 0) != ironId, when + ": deepslate iron ore has the pack's id for deepslate_iron_ore");
            }
        } catch (ClassNotFoundException e) {
            CavesAndCliffsBackport.LOGGER.info("CLIENT SELFTEST {}: no OptiFine; shader ids not checked", when);
        } catch (ReflectiveOperationException e) {
            fail(when + ": OptiFine's shader ids could not be read: " + e);
        }
    }

    /** Pairs in rows of eight: each original over its form, vanilla's iron ore over 1.18's deepslate iron ore first. */
    private void buildWall(Minecraft mc) {
        final List<IBlockState[]> pairs = new ArrayList<IBlockState[]>();
        pairs.add(new IBlockState[] {Blocks.IRON_ORE.getDefaultState(), DeepslateContent.BLOCKS.get("deepslate_iron_ore").getDefaultState()});
        for (ModdedOres.Form f : ModdedOres.forms()) {
            pairs.add(new IBlockState[] {f.original, f.block().getDefaultState()});
        }
        final int perRow = 8, rows = (pairs.size() + perRow - 1) / perRow;
        final BlockPos p = new BlockPos(mc.player);
        this.origin = p;
        this.gridRows = rows;
        // The forms wall: 1.18's own deepslate ores first, then every confirmed form, touching, 12 to a row.
        final List<IBlockState> forms = new ArrayList<IBlockState>();
        for (String v : new String[] {"deepslate_iron_ore", "deepslate_gold_ore", "deepslate_diamond_ore", "deepslate_redstone_ore"}) {
            forms.add(DeepslateContent.BLOCKS.get(v).getDefaultState());
        }
        for (ModdedOres.Form f : ModdedOres.forms()) {
            if (f.confirmed()) {
                forms.add(f.block().getDefaultState());
            }
        }
        this.formRows = (forms.size() + FORMS_PER_ROW - 1) / FORMS_PER_ROW;
        IntegratedServer server = mc.getIntegratedServer();
        server.addScheduledTask(() -> {
            WorldServer w = server.getWorld(0);
            for (int i = 0; i < pairs.size(); i++) {
                int row = i / perRow, col = i % perRow;
                // The player looks south (+z), so east (+x) is on the left: start from the left.
                BlockPos at = p.add(perRow - 1 - 2 * col, 1 + 3 * (rows - 1 - row), 12);
                w.setBlockState(at.up(), pairs.get(i)[0]);
                w.setBlockState(at, pairs.get(i)[1]);
            }
            BlockPos fo = p.add(FORMS_X, 0, 0);
            for (int i = 0; i < forms.size(); i++) {
                int row = i / FORMS_PER_ROW, col = i % FORMS_PER_ROW;
                w.setBlockState(fo.add(FORMS_PER_ROW / 2 - 1 - col, 1 + (this.formRows - 1 - row), 10), forms.get(i));
            }
            buildScenes(w, p, forms);
            w.setWorldTime(6000);
            // Moved by the server, which would otherwise set a client-side move back.
            net.minecraft.entity.player.EntityPlayerMP sp = server.getPlayerList().getPlayers().get(0);
            sp.capabilities.isFlying = true;
            sp.sendPlayerAbilities();
            sp.connection.setPlayerLocation(p.getX() + 0.5, p.getY() + 1.5 * rows, p.getZ() + 0.5, 0, 0);
            drops(w, p.add(0, 40, 0));
        });
        mc.player.capabilities.isFlying = true;
        mc.gameSettings.hideGUI = true;
    }

    private static final int FORMS_X = -60, FORMS_PER_ROW = 12;
    /** The deepslate scenes: a floor (seen from above) and a wall, each with the ores set in a checkerboard. */
    private static final int SCENE_X = 60, SCENE = 9;

    private static void buildScenes(WorldServer w, BlockPos p, List<IBlockState> forms) {
        IBlockState deepslate = DeepslateContent.BLOCKS.get("deepslate").getDefaultState();
        BlockPos floor = p.add(SCENE_X, 0, 0), wall = p.add(SCENE_X + 30, 0, 12);
        int n = 0;
        for (int a = 0; a < SCENE; a++) {
            for (int b = 0; b < SCENE; b++) {
                IBlockState s = (a + b) % 2 == 1 && n < forms.size() ? forms.get(n++) : deepslate;
                w.setBlockState(floor.add(a - SCENE / 2, 0, b), s);
            }
        }
        n = 0;
        for (int a = 0; a < SCENE; a++) {
            for (int b = 0; b < SCENE; b++) {
                IBlockState s = (a + b) % 2 == 1 && n < forms.size() ? forms.get(n++) : deepslate;
                w.setBlockState(wall.add(a - SCENE / 2, 1 + b, 0), s);
            }
        }
    }

    private void lookAtScene(Minecraft mc, boolean floor) {
        IntegratedServer server = mc.getIntegratedServer();
        BlockPos o = floor ? this.origin.add(SCENE_X, 0, 0) : this.origin.add(SCENE_X + 30, 0, 12);
        double x = o.getX() + 0.5, y = floor ? o.getY() + 7.5 : o.getY() + 1 + SCENE / 2.0 - mc.player.getEyeHeight(), z = floor ? o.getZ() + SCENE / 2.0 + 0.5 : o.getZ() - 7.5;
        float pitch = floor ? 90 : 0;
        server.addScheduledTask(() -> server.getPlayerList().getPlayers().get(0).connection.setPlayerLocation(x, y, z, 0, pitch));
    }
    private BlockPos origin;
    private int gridRows, formRows;

    private void moveTo(Minecraft mc, double x, double y, double z) {
        IntegratedServer server = mc.getIntegratedServer();
        server.addScheduledTask(() -> server.getPlayerList().getPlayers().get(0).connection.setPlayerLocation(x, y, z, 0, 0));
    }

    /** Face on to the forms wall, from its middle row's height. */
    private void lookAtForms(Minecraft mc) {
        BlockPos fo = this.origin.add(FORMS_X, 0, 0);
        moveTo(mc, fo.getX(), fo.getY() + 1 + this.formRows / 2.0 - mc.player.getEyeHeight(), fo.getZ() + 0.5);
    }

    private void lookAtGrid(Minecraft mc) {
        moveTo(mc, this.origin.getX() + 0.5, this.origin.getY() + 1.5 * this.gridRows, this.origin.getZ() + 0.5);
    }

    /**
     * On the server thread: every confirmed form drops what its ore drops, with the same experience, for Fortune 0 to 3
     * and the same random numbers; the names are logged.
     */
    private void drops(WorldServer w, BlockPos at) {
        for (ModdedOres.Form f : ModdedOres.forms()) {
            if (!f.confirmed()) {
                ok(f.item().getCreativeTabs().length == 0, f + " (not an ore) has no creative tab");
                continue;
            }
            int diffs = 0, exp = 0, dropped = 0;
            for (int fortune = 0; fortune <= 3; fortune++) {
                for (long seed = 1; seed <= 20; seed++) {
                    w.rand.setSeed(seed);
                    net.minecraft.util.NonNullList<net.minecraft.item.ItemStack> theirs = net.minecraft.util.NonNullList.create();
                    f.original.getBlock().getDrops(theirs, w, at, f.original, fortune);
                    int theirExp = f.original.getBlock().getExpDrop(f.original, w, at, fortune);
                    w.rand.setSeed(seed);
                    net.minecraft.util.NonNullList<net.minecraft.item.ItemStack> ours = net.minecraft.util.NonNullList.create();
                    f.block().getDrops(ours, w, at, f.block().getDefaultState(), fortune);
                    int ourExp = f.block().getExpDrop(f.block().getDefaultState(), w, at, fortune);
                    diffs += ModdedOresSelfTest.sameDrops(f, theirs, ours) ? 0 : 1;
                    exp += theirExp == ourExp ? 0 : 1;
                    dropped += ours.size();
                }
            }
            eq(0, diffs, f + ": drops differ from the original's");
            eq(0, exp, f + ": experience differs from the original's");
            ok(dropped > 0, f + " drops something");
            net.minecraft.util.NonNullList<net.minecraft.item.ItemStack> one = net.minecraft.util.NonNullList.create();
            f.block().getDrops(one, w, at, f.block().getDefaultState(), 0);
            float h = f.block().getDefaultState().getBlockHardness(w, at);
            CavesAndCliffsBackport.LOGGER.info("CLIENT SELFTEST form {} = \"{}\" hardness {} (ore {}) tool {} {} drops {} ores {}", f,
                    f.item().getItemStackDisplayName(new net.minecraft.item.ItemStack(f.item())), h, f.originalHardness,
                    f.block().getHarvestTool(f.block().getDefaultState()), f.block().getHarvestLevel(f.block().getDefaultState()), one, f.oreNames());
            ok(h == Math.max(4.5F, f.originalHardness * 1.5F), f + ": hardness " + h);
        }
    }

    private void ok(boolean condition, String what) {
        if (condition) {
            this.passed++;
        } else {
            fail(what);
        }
    }

    private void eq(Object expected, Object actual, String what) {
        ok(expected == null ? actual == null : expected.equals(actual), what + ": expected " + expected + ", got " + actual);
    }

    private void fail(String what) {
        this.failures.add(what);
        CavesAndCliffsBackport.LOGGER.error("CLIENT SELFTEST FAIL {}", what);
    }

    private void finish(Minecraft mc) {
        this.state = 99;
        CavesAndCliffsBackport.LOGGER.info("CLIENT SELFTEST DONE pass={} fail={}", this.passed, this.failures.size());
        try {
            PrintWriter out = new PrintWriter(new File(mc.gameDir, "selftest-client-report.txt"), "UTF-8");
            out.println("pass=" + this.passed + " fail=" + this.failures.size());
            for (String f : this.failures) {
                out.println(f);
            }
            out.close();
        } catch (Exception ignored) {
        }
        mc.shutdown();
    }
}
