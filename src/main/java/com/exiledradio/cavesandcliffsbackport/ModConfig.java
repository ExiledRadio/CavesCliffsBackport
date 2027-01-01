package com.exiledradio.cavesandcliffsbackport;

import com.exiledradio.backportcore.settings.Setting;
import net.minecraftforge.common.config.Config;
import net.minecraftforge.common.config.ConfigManager;
import net.minecraftforge.fml.client.event.ConfigChangedEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

/**
 * Configuration: one category per stream, each with an {@code enabled} switch.
 *
 * <h2>Rules for streams</h2>
 * <ul>
 *   <li>A stream edits only inside its own category class.</li>
 *   <li>Category classes extend {@code Object} directly. Forge 1.12 crashes at startup ("Unknown type")
 *       on a category class that extends another one.</li>
 *   <li>{@code enabled} is read once, during registration, and needs a restart: switching a stream off
 *       means its blocks and items are never registered, so a world that has them loses them.</li>
 *   <li>A changed default never reaches an installed game (Forge keeps the value in the file), so a
 *       default that must change gets a new key.</li>
 *   <li>Every field has an explicit {@code @Config.LangKey}, with a name line and a {@code .tooltip} line
 *       in {@code en_us.lang}.</li>
 * </ul>
 */
@Config(modid = CavesAndCliffsBackport.MOD_ID, name = CavesAndCliffsBackport.MOD_ID)
public final class ModConfig {
    @Setting.Feature(icon = "cavesandcliffsbackport:deepslate")
    @Config.LangKey("config.cavesandcliffsbackport.deepslate")
    @Config.Comment("Deepslate and its sets, calcite, tuff, smooth basalt, deepslate ores and raw ores.")
    public static final Deepslate deepslate = new Deepslate();
    @Setting.Feature(icon = "cavesandcliffsbackport:copper_ingot")
    @Config.LangKey("config.cavesandcliffsbackport.copper")
    @Config.Comment("Copper ore, raw copper, copper blocks and their oxidation, waxing and scraping, and lightning rods.")
    public static final Copper copper = new Copper();
    @Setting.Feature(icon = "cavesandcliffsbackport:amethyst_shard")
    @Config.LangKey("config.cavesandcliffsbackport.amethyst")
    @Config.Comment("Amethyst, budding amethyst and its buds, tinted glass, the spyglass and geodes.")
    public static final Amethyst amethyst = new Amethyst();
    @Setting.Feature(icon = "cavesandcliffsbackport:pointed_dripstone")
    @Config.LangKey("config.cavesandcliffsbackport.dripstone")
    @Config.Comment("Dripstone, pointed dripstone, the lava cauldron and dripstone caves.")
    public static final Dripstone dripstone = new Dripstone();
    @Setting.Feature(icon = "cavesandcliffsbackport:moss_block")
    @Config.LangKey("config.cavesandcliffsbackport.lush")
    @Config.Comment("Moss, azalea, cave vines and glow berries, dripleaf, spore blossoms, glow lichen, rooted dirt, hanging roots and lush caves.")
    public static final Lush lush = new Lush();
    @Setting.Feature(icon = "cavesandcliffsbackport:powder_snow_bucket")
    @Config.LangKey("config.cavesandcliffsbackport.powderSnow")
    @Config.Comment("Powder snow, freezing, the powder snow bucket and cauldron.")
    public static final PowderSnow powderSnow = new PowderSnow();
    @Setting.Feature(icon = "cavesandcliffsbackport:candle")
    @Config.LangKey("config.cavesandcliffsbackport.candles")
    @Config.Comment("Candles and candle cakes.")
    public static final Candles candles = new Candles();
    @Setting.Feature(icon = "cavesandcliffsbackport:glow_ink_sac")
    @Config.LangKey("config.cavesandcliffsbackport.glowSquid")
    @Config.Comment("Glow squid, glow ink sacs and glow item frames.")
    public static final GlowSquid glowSquid = new GlowSquid();
    @Setting.Feature(icon = "cavesandcliffsbackport:axolotl_bucket")
    @Config.LangKey("config.cavesandcliffsbackport.axolotls")
    @Config.Comment("Axolotls and the bucket of axolotl.")
    public static final Axolotls axolotls = new Axolotls();
    @Setting.Feature(icon = "wildupdatebackport:goat_horn|minecraft:wheat")
    @Config.LangKey("config.cavesandcliffsbackport.goats")
    @Config.Comment("Goats and screaming goats.")
    public static final Goats goats = new Goats();
    @Setting.Feature(icon = "cavesandcliffsbackport:calcite")
    @Config.LangKey("config.cavesandcliffsbackport.blocks")
    @Config.Comment("The light block, the Caves & Cliffs advancement and small 1.17 changes to shovels, shulkers, mob drops, pufferfish, llamas and infested blocks.")
    public static final Blocks blocks = new Blocks();
    @Setting.Feature(icon = "cavesandcliffsbackport:music_disc_otherside")
    @Config.LangKey("config.cavesandcliffsbackport.music")
    @Config.Comment("1.18's music and the Otherside music disc.")
    public static final Music music = new Music();
    @Setting.Feature(icon = "cavesandcliffsbackport:glow_berries")
    @Config.LangKey("config.cavesandcliffsbackport.caves")
    @Config.Comment("Where lush and dripstone caves are, and how often each kind of cave generates and at which heights.")
    public static final Caves caves = new Caves();
    @Setting.Feature(icon = "minecraft:bedrock")
    @Config.LangKey("config.cavesandcliffsbackport.height")
    @Config.Comment("1.18's world height, y -64 to 319, for new worlds of the Caves & Cliffs world type.")
    public static final Height height = new Height();
    @Setting.Feature(icon = "minecraft:torch")
    @Config.LangKey("config.cavesandcliffsbackport.changes")
    @Config.Comment("1.17 and 1.18's changes to how existing blocks, items, mobs, experience orbs and structures behave.")
    public static final Changes changes = new Changes();

    // ------------------------------------------------------------------------------------------
    // Categories. Each stream owns exactly one; caves is common's.
    // ------------------------------------------------------------------------------------------

    public static final class Deepslate {
        @Config.RequiresMcRestart
        @Config.Comment({"Deepslate, its stairs, slabs and walls, calcite, tuff, smooth basalt and raw iron and gold. Off, none of them is",
                "registered, and Caves & Cliffs worlds use another mod's deepslate below y 0 (stone if there is none). The deepslate ores have their own switch."})
        @Config.LangKey("config.cavesandcliffsbackport.deepslate.enabled")
        public boolean enabled = true;

        @Config.Comment({"Ores show the stone or deepslate in use behind them: with a resource pack that changes stone or deepslate but not an ore,",
                "only the rock in the ore's texture changes, the ore itself stays as it is. Vanilla's ores, other mods' and a pack's own.",
                "An ore the resource pack draws itself is left alone. Takes effect when resources are reloaded (F3 + T)."})
        @Config.LangKey("config.cavesandcliffsbackport.deepslate.oreBackgrounds")
        public boolean oreBackgrounds = true;

        @Config.RequiresMcRestart
        @Config.Comment({"The deepslate ores: vanilla's seven and other mods' (moddedOres). They work without the rest: with enabled off,",
                "they generate in another mod's deepslate. Off, none is registered and ores stay stone ores in deepslate."})
        @Config.LangKey("config.cavesandcliffsbackport.deepslate.ores")
        public boolean ores = true;

        @Config.Comment({"Iron ore and gold ore drop raw iron and raw gold, as in 1.17, instead of themselves.",
                "Silk Touch still gives the ore. Off, they and the deepslate iron and gold ores drop themselves."})
        @Config.LangKey("config.cavesandcliffsbackport.deepslate.rawOreDrops")
        public boolean rawOreDrops = true;

        @Config.Comment("Newly generated chunks get a deepslate layer at the bottom of the world, with deepslate ores and tuff in it.")
        @Setting.NewChunks
        @Config.LangKey("config.cavesandcliffsbackport.deepslate.generate")
        public boolean generate = true;

        @Config.Comment("The height below which stone may become deepslate. Between layerFull and this, less and less of it does.")
        @Setting.NewChunks
        @Config.LangKey("config.cavesandcliffsbackport.deepslate.layerTop")
        @Config.RangeInt(min = 1, max = 128)
        public int layerTop = 16;

        @Config.Comment("The height below which all stone becomes deepslate.")
        @Setting.NewChunks
        @Config.LangKey("config.cavesandcliffsbackport.deepslate.layerFull")
        @Config.RangeInt(min = 0, max = 128)
        public int layerFull = 8;

        @Config.Comment("Tuff blobs generate in the deepslate layer.")
        @Setting.NewChunks
        @Config.LangKey("config.cavesandcliffsbackport.deepslate.tuff")
        public boolean tuff = true;

        @Config.Comment("Dimensions that get the deepslate layer.")
        @Setting.NewChunks
        @Config.LangKey("config.cavesandcliffsbackport.deepslate.dimensions")
        public int[] dimensions = {0};

        @Config.Comment("World types (their names, as in level.dat) that never get the deepslate layer.")
        @Setting.NewChunks
        @Config.LangKey("config.cavesandcliffsbackport.deepslate.skipWorldTypes")
        public String[] skipWorldTypes = {"flat", "debug_all_block_states"};

        @Config.RequiresMcRestart
        @Config.Comment({"Other mods' stone ores get deepslate forms, as 1.18 gave vanilla's: same drops, experience, ore dictionary names and smelting,",
                "1.5 times as hard. They generate in the deepslate layer instead of the stone ore. The list is in config/cavesandcliffsbackport-modded-ores.txt."})
        @Config.LangKey("config.cavesandcliffsbackport.deepslate.moddedOres")
        public boolean moddedOres = true;

        @Config.RequiresMcRestart
        @Config.Comment("Ores that get no deepslate form, by registry name (modid:name), with :meta for one variant, or modid:* for a whole mod.")
        @Config.LangKey("config.cavesandcliffsbackport.deepslate.moddedOresExclude")
        public String[] moddedOresExclude = {};

        @Config.RequiresMcRestart
        @Config.Comment({"Other mods' ores to treat as ores though their mods give them no ore* ore dictionary name, by registry name (modid:name),",
                "with :meta for one variant, or modid:* for every block of a mod. They get deepslate forms and the Caves & Cliffs ore heights.",
                "Nether and End ores stay out."})
        @Config.LangKey("config.cavesandcliffsbackport.deepslate.moddedOresInclude")
        public String[] moddedOresInclude = {};

        @Config.RequiresMcRestart
        @Config.Comment({"When another mod or the pack already has a deepslate ore for a metal (such as deepslate_lead_ore), deepslate gets that one",
                "in place of the Caves & Cliffs form, so the pack's recipes and quests for it keep working."})
        @Config.LangKey("config.cavesandcliffsbackport.deepslate.moddedOresUseExisting")
        public boolean moddedOresUseExisting = true;

        @Config.RequiresMcRestart
        @Config.Comment({"Other mods' metal ores get raw ores, as 1.17 gave iron, gold and copper: raw tin, raw lead and so on, with raw ore blocks.",
                "A raw ore smelts into one ingot. Needs moddedOres. The list is in config/cavesandcliffsbackport-modded-ores.txt."})
        @Config.LangKey("config.cavesandcliffsbackport.deepslate.moddedRawOres")
        public boolean moddedRawOres = true;

        @Config.Comment({"Other mods' metal ores drop their raw ore instead of themselves, with Fortune, as 1.17's do.",
                "Silk Touch still gives the ore. Off, they drop themselves and the raw ores are only made from raw ore blocks.",
                "A pack's own deepslate ores that drop themselves (ContentTweaker's) do the same, and its coal, redstone, lapis, emerald and diamond ones drop those."})
        @Config.LangKey("config.cavesandcliffsbackport.deepslate.moddedRawOreDrops")
        public boolean moddedRawOreDrops = true;

        @Config.RequiresMcRestart
        @Config.Comment({"More metals to give raw ores, by ore dictionary name (Tin, ColdIron): an ore listed as ore<Name> then drops raw_<name>.",
                "Tin, silver, lead, aluminum, nickel, platinum, iridium, mithril, uranium, osmium, thorium, boron, lithium, magnesium, zinc,",
                "tungsten, titanium, cobalt, bismuth, antimony, cadmium, manganese, chromium, yellorium, adamantine and cold iron are built in."})
        @Config.LangKey("config.cavesandcliffsbackport.deepslate.moddedRawOresExtra")
        public String[] moddedRawOresExtra = {};

        @Config.RequiresMcRestart
        @Config.Comment({"Raw ores are also listed under their ore's ore dictionary names (oreTin), so every machine that processes ores takes them.",
                "Mod IDs here turn that off while the mod is installed: by default Mekanism (its Oredictionificator would turn raw ores into ore blocks)",
                "and mods that place blocks by ore name. Ore names (oreTin) turn it off for that ore only; * turns it off. Raw ores keep raw<Name> either way."})
        @Config.LangKey("config.cavesandcliffsbackport.deepslate.rawOreOreNames")
        public String[] rawOreOreNames = {"mekanism", "astralsorcery", "customoregen", "orestages"};

        @Config.Comment({"What ore-processing machines make from a raw ore. REDUCED: two thirds of what the ore gives, as current Mekanism does",
                "(3 raw ores make 4 dust; Fortune gives more raw ores to make up for it). FULL: the same as the ore.",
                "Machines with no raw ore recipe of their own give the full amount. The machines are listed in config/cavesandcliffsbackport-modded-ores.txt."})
        @Config.LangKey("config.cavesandcliffsbackport.deepslate.rawOreMachineYield")
        @Config.RequiresMcRestart
        public RawOreYield rawOreMachineYield = RawOreYield.REDUCED;
    }

    /** {@link Deepslate#rawOreMachineYield}. */
    public enum RawOreYield {
        REDUCED, FULL
    }

    public static final class Copper {
        @Config.RequiresMcRestart
        @Config.Comment("Copper ore, raw copper, the copper blocks and lightning rods. Off, nothing is registered.")
        @Config.LangKey("config.cavesandcliffsbackport.copper.enabled")
        public boolean enabled = true;

        @Config.Comment("Unwaxed copper blocks slowly oxidize: exposed, weathered, then oxidized.")
        @Config.LangKey("config.cavesandcliffsbackport.copper.oxidation")
        public boolean oxidation = true;

        @Config.Comment("Lightning from thunderstorms strikes the nearest lightning rod within 128 blocks instead.")
        @Config.LangKey("config.cavesandcliffsbackport.copper.lightningRods")
        public boolean lightningRods = true;

        @Config.Comment("Items that wax copper when used on it or crafted with it (registry names). Any item with the ore name honeycomb works too.")
        @Setting.ListOf(Setting.Kind.ITEM)
        @Config.LangKey("config.cavesandcliffsbackport.copper.waxItems")
        @Config.RequiresMcRestart
        public String[] waxItems = {"buzzybeesbackport:honeycomb"};

        @Config.Comment("Copper ore generates in newly generated chunks.")
        @Setting.NewChunks
        @Config.LangKey("config.cavesandcliffsbackport.copper.generate")
        public boolean generate = true;

        @Config.Comment("Copper ore veins per chunk.")
        @Setting.NewChunks
        @Config.LangKey("config.cavesandcliffsbackport.copper.veinsPerChunk")
        @Config.RangeInt(min = 0, max = 64)
        public int veinsPerChunk = 6;

        @Config.Comment("Blocks of copper ore per vein, at most.")
        @Setting.NewChunks
        @Config.LangKey("config.cavesandcliffsbackport.copper.veinSize")
        @Config.RangeInt(min = 1, max = 64)
        public int veinSize = 10;

        @Config.Comment("Lowest height of a copper ore vein.")
        @Setting.NewChunks
        @Config.LangKey("config.cavesandcliffsbackport.copper.minY")
        @Config.RangeInt(min = 1, max = 255)
        public int minY = 1;

        @Config.Comment("Highest height of a copper ore vein.")
        @Setting.NewChunks
        @Config.LangKey("config.cavesandcliffsbackport.copper.maxY")
        @Config.RangeInt(min = 1, max = 255)
        public int maxY = 96;
    }

    public static final class Amethyst {
        @Config.RequiresMcRestart
        @Config.Comment("Amethyst blocks, buds and shards, tinted glass and the spyglass. Off, nothing is registered.")
        @Config.LangKey("config.cavesandcliffsbackport.amethyst.enabled")
        public boolean enabled = true;

        @Config.Comment("Amethyst geodes generate underground in newly generated chunks.")
        @Setting.NewChunks
        @Config.LangKey("config.cavesandcliffsbackport.amethyst.geodes")
        public boolean geodes = true;

        @Config.Comment("One geode in this many chunks, on average.")
        @Setting.NewChunks
        @Config.LangKey("config.cavesandcliffsbackport.amethyst.geodeRarity")
        @Config.RangeInt(min = 1, max = 1000)
        public int geodeRarity = 24;

        @Config.Comment("Lowest height of a geode.")
        @Setting.NewChunks
        @Config.LangKey("config.cavesandcliffsbackport.amethyst.geodeMinY")
        @Config.RangeInt(min = 1, max = 240)
        public int geodeMinY = 6;

        @Config.Comment("Highest height of a geode.")
        @Setting.NewChunks
        @Config.LangKey("config.cavesandcliffsbackport.amethyst.geodeMaxY")
        @Config.RangeInt(min = 1, max = 240)
        public int geodeMaxY = 46;

        @Setting.Client
        @Config.Comment("Holding the Zoom with Spyglass key (Z by default) looks through a spyglass anywhere in the inventory, without holding it. Not in vanilla.")
        @Config.LangKey("config.cavesandcliffsbackport.amethyst.zoomKey")
        public boolean zoomKey = true;
    }

    public static final class Dripstone {
        @Config.RequiresMcRestart
        @Config.Comment("Dripstone blocks, pointed dripstone and the lava cauldron. Off, nothing is registered.")
        @Config.LangKey("config.cavesandcliffsbackport.dripstone.enabled")
        public boolean enabled = true;

        @Config.Comment("Extra tries at a copper ore vein in each newly generated chunk of a dripstone cave. 0 for none.")
        @Setting.NewChunks
        @Config.LangKey("config.cavesandcliffsbackport.dripstone.extraCopperVeins")
        @Config.RangeInt(min = 0, max = 64)
        public int extraCopperVeins = 16;
    }

    public static final class Lush {
        @Config.RequiresMcRestart
        @Config.Comment("Moss, azaleas, cave vines, dripleaf, spore blossoms, glow lichen, rooted dirt and hanging roots. Off, nothing is registered.")
        @Config.LangKey("config.cavesandcliffsbackport.lush.enabled")
        public boolean enabled = true;

        @Setting.NewChunks
        @Config.Comment("Glow lichen grows on cave walls in newly generated chunks.")
        @Config.LangKey("config.cavesandcliffsbackport.lush.glowLichen")
        public boolean glowLichen = true;

        @Setting.NewChunks
        @Config.Comment("Azalea trees grow on the surface above lush caves, with rooted dirt running down to the cave.")
        @Config.LangKey("config.cavesandcliffsbackport.lush.azaleaTrees")
        public boolean azaleaTrees = true;
    }

    public static final class PowderSnow {
        @Config.RequiresMcRestart
        @Config.Comment("Powder snow, its bucket and cauldron, and freezing. Off, nothing is registered.")
        @Config.LangKey("config.cavesandcliffsbackport.powderSnow.enabled")
        public boolean enabled = true;

        @Config.Comment("Entities inside powder snow freeze: after 7 seconds they take damage every 2 seconds. Off, powder snow only slows and sinks.")
        @Config.LangKey("config.cavesandcliffsbackport.powderSnow.freezing")
        public boolean freezing = true;

        @Config.Comment("Skeletons that stay in powder snow turn into strays.")
        @Config.LangKey("config.cavesandcliffsbackport.powderSnow.strayConversion")
        public boolean strayConversion = true;

        @Config.Comment("Snowfall slowly fills cauldrons under the open sky with powder snow.")
        @Config.LangKey("config.cavesandcliffsbackport.powderSnow.cauldronSnow")
        public boolean cauldronSnow = true;

        @Config.Comment("Patches of powder snow generate in snowy high ground in newly generated chunks.")
        @Setting.NewChunks
        @Config.LangKey("config.cavesandcliffsbackport.powderSnow.patches")
        public boolean patches = true;

        @Config.Comment("One chunk in this many looks for a place for a patch. Only snowy ground at or above the lowest height takes one.")
        @Setting.NewChunks
        @Config.LangKey("config.cavesandcliffsbackport.powderSnow.patchRarity")
        @Config.RangeInt(min = 1, max = 1000)
        public int patchRarity = 2;

        @Config.Comment("Lowest height of a powder snow patch.")
        @Setting.NewChunks
        @Config.LangKey("config.cavesandcliffsbackport.powderSnow.patchMinY")
        @Config.RangeInt(min = 1, max = 255)
        public int patchMinY = 80;

        @Config.Comment("More mobs that walk on powder snow, besides rabbits, endermites and silverfish, as entity ids.")
        @Config.LangKey("config.cavesandcliffsbackport.powderSnow.walkableMobs")
        public String[] walkableMobs = {};
    }

    public static final class Candles {
        @Config.RequiresMcRestart
        @Config.Comment("Candles, the sixteen dyed candles and candle cakes. Off, nothing is registered.")
        @Config.LangKey("config.cavesandcliffsbackport.candles.enabled")
        public boolean enabled = true;
    }

    public static final class GlowSquid {
        @Config.RequiresMcRestart
        @Config.Comment("Glow squid, glow ink sacs and glow item frames. Off, nothing is registered.")
        @Config.LangKey("config.cavesandcliffsbackport.glowSquid.enabled")
        public boolean enabled = true;

        @Config.Comment("How often glow squid spawn in dark water deep underground, next to other mobs' weights (vanilla: 10). 0 stops them spawning.")
        @Config.RequiresMcRestart
        @Config.LangKey("config.cavesandcliffsbackport.glowSquid.spawnWeight")
        @Config.RangeInt(min = 0, max = 1000)
        public int spawnWeight = 10;

        @Config.Comment("A glow ink sac used on a sign makes its text glow; an ink sac undoes it.")
        @Config.LangKey("config.cavesandcliffsbackport.glowSquid.glowingSigns")
        public boolean glowingSigns = true;
    }

    public static final class Axolotls {
        @Config.RequiresMcRestart
        @Config.Comment("Axolotls and the bucket of axolotl. Off, nothing is registered.")
        @Config.LangKey("config.cavesandcliffsbackport.axolotls.enabled")
        public boolean enabled = true;

        @Config.Comment("Axolotls spawn naturally in lush caves, in water above clay.")
        @Config.LangKey("config.cavesandcliffsbackport.axolotls.spawning")
        public boolean spawning = true;

        @Config.Comment("The most naturally spawned axolotls around one player.")
        @Config.LangKey("config.cavesandcliffsbackport.axolotls.spawnCap")
        @Config.RangeInt(min = 0, max = 100)
        public int spawnCap = 5;

        @Config.Comment({"The item axolotls breed with when the game has no bucket of tropical fish, as \"mod:item\" or \"mod:item:metadata\".",
                "With a bucket of tropical fish in the game, only that bucket works."})
        @Config.LangKey("config.cavesandcliffsbackport.axolotls.breedingItem")
        public String breedingItem = "minecraft:fish:2";

        @Config.Comment("Mobs axolotls hunt in water, then leave alone for two minutes. Mobs that are not installed are skipped.")
        @Setting.ListOf(Setting.Kind.ENTITY)
        @Config.LangKey("config.cavesandcliffsbackport.axolotls.huntTargets")
        public String[] huntTargets = {"minecraft:squid", "cavesandcliffsbackport:glow_squid", "updateaquaticbackport:cod",
                "updateaquaticbackport:salmon", "updateaquaticbackport:pufferfish", "updateaquaticbackport:tropical_fish"};

        @Config.Comment("Mobs axolotls always attack in water. Mobs that are not installed are skipped.")
        @Setting.ListOf(Setting.Kind.ENTITY)
        @Config.LangKey("config.cavesandcliffsbackport.axolotls.hostileTargets")
        public String[] hostileTargets = {"minecraft:guardian", "minecraft:elder_guardian", "updateaquaticbackport:drowned"};

        @Config.Comment("The mobs axolotls always attack go after axolotls too.")
        @Config.LangKey("config.cavesandcliffsbackport.axolotls.hostilesAttackAxolotls")
        public boolean hostilesAttackAxolotls = true;
    }

    public static final class Goats {
        @Config.RequiresMcRestart
        @Config.Comment("Goats. Off, nothing is registered.")
        @Config.LangKey("config.cavesandcliffsbackport.goats.enabled")
        public boolean enabled = true;

        @Config.RequiresMcRestart
        @Config.Comment({"How often goats spawn in the biomes of spawnBiomes, next to those biomes' other animals",
                "(sheep are 12, cows 8, llamas 5). 0: goats never spawn on their own."})
        @Config.LangKey("config.cavesandcliffsbackport.goats.spawnWeight")
        @Config.RangeInt(min = 0, max = 100)
        public int spawnWeight = 10;

        @Config.RequiresMcRestart
        @Config.Comment("The biomes goats spawn in, in groups of 1 to 3, on stone, gravel, snow and packed ice.")
        @Config.LangKey("config.cavesandcliffsbackport.goats.spawnBiomes")
        public String[] spawnBiomes = {"minecraft:extreme_hills", "minecraft:smaller_extreme_hills", "minecraft:extreme_hills_with_trees",
                "minecraft:mutated_extreme_hills", "minecraft:mutated_extreme_hills_with_trees"};

        @Config.Comment("Goats ram players and mobs that stand still near them. Off, goats never ram.")
        @Config.LangKey("config.cavesandcliffsbackport.goats.ramming")
        public boolean ramming = true;
    }

    public static final class Blocks {
        @Config.RequiresMcRestart
        @Config.Comment("The light block, the Caves & Cliffs advancement and the small 1.17 changes below. Off, nothing is registered and none of the changes apply.")
        @Config.LangKey("config.cavesandcliffsbackport.blocks.enabled")
        public boolean enabled = true;

        @Config.Comment("A shovel makes a path from dirt, coarse dirt, podzol, mycelium and rooted dirt as well as from grass.")
        @Config.LangKey("config.cavesandcliffsbackport.blocks.dirtPaths")
        public boolean dirtPaths = true;

        @Config.Comment("An open shulker hit by another shulker's bullet teleports away and may leave a new shulker behind, less often the more shulkers are nearby.")
        @Config.LangKey("config.cavesandcliffsbackport.blocks.shulkerDuplication")
        public boolean shulkerDuplication = true;

        @Config.Comment("Zombies, husks and zombie villagers that die while burning drop baked potatoes, and polar bears and guardians cooked fish.")
        @Config.LangKey("config.cavesandcliffsbackport.blocks.cookedMobDrops")
        public boolean cookedMobDrops = true;

        @Config.Comment("Eating a pufferfish gives Poison II instead of Poison IV.")
        @Config.LangKey("config.cavesandcliffsbackport.blocks.pufferfishPoison")
        public boolean pufferfishPoison = true;

        @Config.Comment("Llamas do not spit at players in Peaceful difficulty.")
        @Config.LangKey("config.cavesandcliffsbackport.blocks.peacefulLlamas")
        public boolean peacefulLlamas = true;

        @Config.RequiresMcRestart
        @Config.Comment("Infested blocks break faster with a pickaxe, and infested cobblestone takes half as long to break as cobblestone.")
        @Config.LangKey("config.cavesandcliffsbackport.blocks.infestedBlocks")
        public boolean infestedBlocks = true;
    }

    public static final class Music {
        @Config.RequiresMcRestart
        @Config.Comment("The Otherside music disc and 1.18's music. Off, nothing is registered.")
        @Config.LangKey("config.cavesandcliffsbackport.music.enabled")
        public boolean enabled = true;

        @Config.RequiresMcRestart
        @Config.Comment({"The four tracks 1.18 added to the game music play among the old ones, in survival and creative:",
                "Comforting Memories, Floating Dream, Left to Bloom and One More Day."})
        @Config.LangKey("config.cavesandcliffsbackport.music.gameMusic")
        public boolean gameMusic = true;

        @Config.Comment("Lush caves, dripstone caves and the mountain biomes play their own selection of tracks, as in 1.18.")
        @Config.LangKey("config.cavesandcliffsbackport.music.biomeMusic")
        public boolean biomeMusic = true;

        @Config.RequiresMcRestart
        @Config.Comment("The five tracks 1.18 added to the title screen music play among the old ones.")
        @Config.LangKey("config.cavesandcliffsbackport.music.menuMusic")
        public boolean menuMusic = true;

        @Config.Comment({"The Otherside music disc is found in dungeon chests and in the chests of stronghold corridors.",
                "Takes effect when the world is next loaded."})
        @Config.LangKey("config.cavesandcliffsbackport.music.othersideLoot")
        public boolean othersideLoot = true;
    }

    public static final class Caves {
        @Config.Comment("Lush caves: moss, azaleas, cave vines, clay pools and dripleaf in some cave regions of newly generated chunks.")
        @Setting.NewChunks
        @Config.LangKey("config.cavesandcliffsbackport.caves.lushRegions")
        public boolean lushRegions = true;

        @Config.Comment("Dripstone caves: dripstone and pointed dripstone in some cave regions of newly generated chunks.")
        @Setting.NewChunks
        @Config.LangKey("config.cavesandcliffsbackport.caves.dripstoneRegions")
        public boolean dripstoneRegions = true;

        @Config.Comment("Cave tunnels (1.18 carver): chance per chunk as a multiple of vanilla's (0.15). 1 is vanilla, 0 none, 2 twice as many. In Caves & Cliffs worlds, and below y 0 in upgraded and hybrid worlds.")
        @Setting.NewChunks
        @Config.LangKey("config.cavesandcliffsbackport.caves.caveChance")
        @Config.RangeDouble(min = 0.0D, max = 20.0D)
        public double caveChance = 1.0D;

        @Config.Comment("Cave tunnels: the lowest y they start at (vanilla -56).")
        @Setting.NewChunks
        @Config.LangKey("config.cavesandcliffsbackport.caves.caveMinY")
        @Config.RangeInt(min = -64, max = 320)
        public int caveMinY = -56;

        @Config.Comment("Cave tunnels: the highest y they start at (vanilla 180).")
        @Setting.NewChunks
        @Config.LangKey("config.cavesandcliffsbackport.caves.caveMaxY")
        @Config.RangeInt(min = -64, max = 320)
        public int caveMaxY = 180;

        @Config.Comment("Deep cave tunnels (1.18 carver): chance per chunk as a multiple of vanilla's (0.07). 1 is vanilla, 0 none, 2 twice as many. In Caves & Cliffs worlds, and below y 0 in upgraded and hybrid worlds.")
        @Setting.NewChunks
        @Config.LangKey("config.cavesandcliffsbackport.caves.extraCaveChance")
        @Config.RangeDouble(min = 0.0D, max = 20.0D)
        public double extraCaveChance = 1.0D;

        @Config.Comment("Deep cave tunnels: the lowest y they start at (vanilla -56).")
        @Setting.NewChunks
        @Config.LangKey("config.cavesandcliffsbackport.caves.extraCaveMinY")
        @Config.RangeInt(min = -64, max = 320)
        public int extraCaveMinY = -56;

        @Config.Comment("Deep cave tunnels: the highest y they start at (vanilla 47).")
        @Setting.NewChunks
        @Config.LangKey("config.cavesandcliffsbackport.caves.extraCaveMaxY")
        @Config.RangeInt(min = -64, max = 320)
        public int extraCaveMaxY = 47;

        @Config.Comment("Canyons (1.18 carver): chance per chunk as a multiple of vanilla's (0.01). 1 is vanilla, 0 none, 2 twice as many. In Caves & Cliffs worlds, and below y 0 in upgraded and hybrid worlds.")
        @Setting.NewChunks
        @Config.LangKey("config.cavesandcliffsbackport.caves.canyonChance")
        @Config.RangeDouble(min = 0.0D, max = 20.0D)
        public double canyonChance = 1.0D;

        @Config.Comment("Canyons: the lowest y they start at (vanilla 10).")
        @Setting.NewChunks
        @Config.LangKey("config.cavesandcliffsbackport.caves.canyonMinY")
        @Config.RangeInt(min = -64, max = 320)
        public int canyonMinY = 10;

        @Config.Comment("Canyons: the highest y they start at (vanilla 67).")
        @Setting.NewChunks
        @Config.LangKey("config.cavesandcliffsbackport.caves.canyonMaxY")
        @Config.RangeInt(min = -64, max = 320)
        public int canyonMaxY = 67;

        @Config.Comment("Cheese caves: the big open caverns, in Caves & Cliffs worlds. Turning them off can now and then change where structures are, compared with vanilla on the same seed.")
        @Setting.NewChunks
        @Config.LangKey("config.cavesandcliffsbackport.caves.cheeseCaves")
        public boolean cheeseCaves = true;

        @Config.Comment("Cheese caves: the lowest y they can form at (vanilla -64: everywhere). Changing it can now and then change where structures are, compared with vanilla on the same seed.")
        @Setting.NewChunks
        @Config.LangKey("config.cavesandcliffsbackport.caves.cheeseMinY")
        @Config.RangeInt(min = -64, max = 320)
        public int cheeseMinY = -64;

        @Config.Comment("Cheese caves: the highest y they can form at (vanilla 320: everywhere). Changing it can now and then change where structures are, compared with vanilla on the same seed.")
        @Setting.NewChunks
        @Config.LangKey("config.cavesandcliffsbackport.caves.cheeseMaxY")
        @Config.RangeInt(min = -64, max = 320)
        public int cheeseMaxY = 320;

        @Config.Comment("Spaghetti caves: the long thin winding tunnels, in Caves & Cliffs worlds. Turning them off can now and then change where structures are, compared with vanilla on the same seed.")
        @Setting.NewChunks
        @Config.LangKey("config.cavesandcliffsbackport.caves.spaghettiCaves")
        public boolean spaghettiCaves = true;

        @Config.Comment("Spaghetti caves: the lowest y they can form at (vanilla -64: everywhere). Changing it can now and then change where structures are, compared with vanilla on the same seed.")
        @Setting.NewChunks
        @Config.LangKey("config.cavesandcliffsbackport.caves.spaghettiMinY")
        @Config.RangeInt(min = -64, max = 320)
        public int spaghettiMinY = -64;

        @Config.Comment("Spaghetti caves: the highest y they can form at (vanilla 320: everywhere). Changing it can now and then change where structures are, compared with vanilla on the same seed.")
        @Setting.NewChunks
        @Config.LangKey("config.cavesandcliffsbackport.caves.spaghettiMaxY")
        @Config.RangeInt(min = -64, max = 320)
        public int spaghettiMaxY = 320;

        @Config.Comment("Cave entrances: the wide tunnels that open caves to the surface, in Caves & Cliffs worlds. Turning them off can now and then change where structures are, compared with vanilla on the same seed.")
        @Setting.NewChunks
        @Config.LangKey("config.cavesandcliffsbackport.caves.entranceCaves")
        public boolean entranceCaves = true;

        @Config.Comment("Cave entrances: the lowest y they can form at (vanilla -64: everywhere). Changing it can now and then change where structures are, compared with vanilla on the same seed.")
        @Setting.NewChunks
        @Config.LangKey("config.cavesandcliffsbackport.caves.entranceMinY")
        @Config.RangeInt(min = -64, max = 320)
        public int entranceMinY = -64;

        @Config.Comment("Cave entrances: the highest y they can form at (vanilla 320: everywhere). Changing it can now and then change where structures are, compared with vanilla on the same seed.")
        @Setting.NewChunks
        @Config.LangKey("config.cavesandcliffsbackport.caves.entranceMaxY")
        @Config.RangeInt(min = -64, max = 320)
        public int entranceMaxY = 320;

        @Config.Comment("Noodle caves: the very thin squiggly tunnels, in Caves & Cliffs worlds. Turning them off can now and then change where structures are, compared with vanilla on the same seed.")
        @Setting.NewChunks
        @Config.LangKey("config.cavesandcliffsbackport.caves.noodleCaves")
        public boolean noodleCaves = true;

        @Config.Comment("Noodle caves: the lowest y they can form at (vanilla -64: everywhere). Changing it can now and then change where structures are, compared with vanilla on the same seed.")
        @Setting.NewChunks
        @Config.LangKey("config.cavesandcliffsbackport.caves.noodleMinY")
        @Config.RangeInt(min = -64, max = 320)
        public int noodleMinY = -64;

        @Config.Comment("Noodle caves: the highest y they can form at (vanilla 320: everywhere). Changing it can now and then change where structures are, compared with vanilla on the same seed.")
        @Setting.NewChunks
        @Config.LangKey("config.cavesandcliffsbackport.caves.noodleMaxY")
        @Config.RangeInt(min = -64, max = 320)
        public int noodleMaxY = 320;

        @Config.Comment("1.12 caves: chance per chunk as a multiple of vanilla's (1 in 7). 1 is vanilla, 0 none, 2 twice as many. In Default and other 1.12 world types, unless another mod replaced this generator.")
        @Setting.NewChunks
        @Config.LangKey("config.cavesandcliffsbackport.caves.oldCaveChance")
        @Config.RangeDouble(min = 0.0D, max = 20.0D)
        public double oldCaveChance = 1.0D;

        @Config.Comment("1.12 caves: the lowest y they start at (vanilla 0). Vanilla's lean toward low starts is kept.")
        @Setting.NewChunks
        @Config.LangKey("config.cavesandcliffsbackport.caves.oldCaveMinY")
        @Config.RangeInt(min = 0, max = 255)
        public int oldCaveMinY = 0;

        @Config.Comment("1.12 caves: the highest y they start at (vanilla 126).")
        @Setting.NewChunks
        @Config.LangKey("config.cavesandcliffsbackport.caves.oldCaveMaxY")
        @Config.RangeInt(min = 0, max = 255)
        public int oldCaveMaxY = 126;

        @Config.Comment("1.12 ravines: chance per chunk as a multiple of vanilla's (1 in 50). 1 is vanilla, 0 none, 2 twice as many. In Default and other 1.12 world types, unless another mod replaced this generator.")
        @Setting.NewChunks
        @Config.LangKey("config.cavesandcliffsbackport.caves.oldRavineChance")
        @Config.RangeDouble(min = 0.0D, max = 20.0D)
        public double oldRavineChance = 1.0D;

        @Config.Comment("1.12 ravines: the lowest y they start at (vanilla 20). Vanilla's lean toward low starts is kept.")
        @Setting.NewChunks
        @Config.LangKey("config.cavesandcliffsbackport.caves.oldRavineMinY")
        @Config.RangeInt(min = 0, max = 255)
        public int oldRavineMinY = 20;

        @Config.Comment("1.12 ravines: the highest y they start at (vanilla 66).")
        @Setting.NewChunks
        @Config.LangKey("config.cavesandcliffsbackport.caves.oldRavineMaxY")
        @Config.RangeInt(min = 0, max = 255)
        public int oldRavineMaxY = 66;

        @Config.Comment("Override 1.12.2 caves: worlds with 1.12 terrain (Default, Large Biomes, Amplified and others using vanilla's cave carver) get 1.18's caves in place of 1.12's, under their own 1.12 surface. Decided when a world is made: existing worlds keep 1.12 caves unless overrideExistingWorlds is on. Off: 1.12 caves everywhere.")
        @Setting.NewChunks
        @Config.LangKey("config.cavesandcliffsbackport.caves.override112Caves")
        public boolean override112Caves = true;

        @Config.Comment("With the cave override: 1.18's cheese, spaghetti, noodle and entrance caves (their switches and heights above apply).")
        @Setting.NewChunks
        @Config.LangKey("config.cavesandcliffsbackport.caves.overrideNoiseCaves")
        public boolean overrideNoiseCaves = true;

        @Config.Comment("With the cave override: 1.18's cave tunnels and canyons in place of 1.12's caves and ravines (their chances and heights above apply). Off: no carved tunnels at all, only noise caves.")
        @Setting.NewChunks
        @Config.LangKey("config.cavesandcliffsbackport.caves.overrideCarvers")
        public boolean overrideCarvers = true;

        @Config.Comment("With the cave override: 1.18's aquifers fill carved space (water pockets at their own levels, lava under y 10). Off: 1.12's rule, air with lava under y 10.")
        @Setting.NewChunks
        @Config.LangKey("config.cavesandcliffsbackport.caves.overrideAquifers")
        public boolean overrideAquifers = true;

        @Config.Comment("With the cave override: caves may open at the surface as in 1.18. Off: nothing within 8 blocks of the 1.12 surface is carved, so the surface stays exactly 1.12's.")
        @Setting.NewChunks
        @Config.LangKey("config.cavesandcliffsbackport.caves.overrideSurfaceOpenings")
        public boolean overrideSurfaceOpenings = true;

        @Config.Comment("With the cave override: worlds made before it (or with it off) get 1.18 caves in their new chunks too. Their tunnels stop where new chunks meet old ones.")
        @Setting.NewChunks
        @Config.LangKey("config.cavesandcliffsbackport.caves.overrideExistingWorlds")
        public boolean overrideExistingWorlds = false;

        @Config.Comment("Override 1.12.2 surface terrain: a new world of the Default type is made as a Caves & Cliffs world (1.18 terrain, biomes and caves, y -64 to 319). Existing worlds keep their terrain (see /cavesandcliffs upgradeworld). Chunkbase then matches its 1.18 map, not 1.12's.")
        @Setting.NewChunks
        @Config.LangKey("config.cavesandcliffsbackport.caves.override112Surface")
        public boolean override112Surface = false;
    }

    public static final class Height {
        @Config.RequiresMcRestart
        @Config.Comment({"The Caves & Cliffs world type: an overworld from y -64 to 319, as in 1.18. Other world types and",
                "dimensions join it through height.otherWorldTypes and height.dimensions; older Default worlds are",
                "upgraded to it as they open, unless height.upgradeOldWorlds is off.",
                "The range itself is fixed at y -64 to 319: a chunk keeps vanilla's 16 sections for y 0 to 255 where every",
                "1.12 mod expects them, and adds 4 above and 4 below in a 24-section layout that the save, the network, the",
                "lighting and the renderers (and their patches for Alfheim, Phosphor, Celeritas, Nothirium, OptiFine) are",
                "all built and tested for. Another range would need another layout and all of that checked again.",
                "Removing this mod from such a world keeps everything from y 0 to 255 and loses everything below and above:",
                "the bedrock is at y -64, so the bottom of the world is then open at y 0.",
                "Refuses to turn on, and says so in the log, when Cubic Chunks, Caves Not Cliffs, Farmer's Future Delight,",
                "an Alfheim other than 1.6, or a Phosphor other than 0.2.6, 0.2.7 or Hesperus 0.2.9.1 to 0.2.9.3 is installed:",
                "they change the same parts of the game."})
        @Config.LangKey("config.cavesandcliffsbackport.height.enabled")
        public boolean enabled = true;

        @Config.Comment({"Create World starts on the Caves & Cliffs world type, and a new server with no level-type in",
                "server.properties creates its world with it. Default stays in the list: it starts with the 1.12",
                "terrain, and is upgraded the next time the world opens unless height.upgradeOldWorlds is off."})
        @Config.LangKey("config.cavesandcliffsbackport.height.defaultWorldType")
        public boolean defaultWorldType = true;

        @Config.Comment({"Upgrade old worlds to y -64 to 319 as they open, as 1.18 did, without /cavesandcliffs upgradeworld.",
                "A y 0 to 255 overworld that already has chunks, of the Default type or one in height.otherWorldTypes, is",
                "upgraded when it loads: level.dat is backed up as level.dat.before-extended-height first, explored chunks",
                "keep everything from y 0 up and get deepslate, caves, ores and aquifers below as they load, and the log",
                "says what was done. It can't be undone: back up the world folder before opening an old world. Turn this",
                "off to keep worlds at y 0 to 255; /cavesandcliffs upgradeworld then upgrades one at a time."})
        @Config.LangKey("config.cavesandcliffsbackport.height.upgradeOldWorlds")
        public boolean upgradeOldWorlds = true;

        @Config.Comment({"Other world types (their names, as in level.dat: other mods' such as RTG, OTG, Biomes O' Plenty's",
                "BIOMESOP and The Lost Cities' LOSTCITIES, or vanilla's largeBiomes and amplified) whose new worlds also",
                "run from y -64 to 319.",
                "Their own terrain stays from y 0 up; below it each chunk gets 1.18's deepslate, caves, aquifers, ores,",
                "lush caves, dripstone caves and the deep dark, as 1.18 gave old worlds. Remove a name to keep its new",
                "worlds at y 0 to 255. Existing worlds of these types are upgraded as they open (height.upgradeOldWorlds)",
                "or with /cavesandcliffs upgradeworld."})
        @Config.LangKey("config.cavesandcliffsbackport.height.otherWorldTypes")
        public String[] otherWorldTypes = {"RTG", "OTG", "BIOMESOP", "LOSTCITIES", "LOSTCITIES_BOP"};

        @Setting.ListOf(Setting.Kind.ANY)
        @Config.Comment({"Dimension ids (-1 is the Nether, 1 the End, others are other mods') whose new worlds also run from",
                "y -64 to 319. Their own generator keeps making their terrain from y 0 to 255; the space below 0 and above",
                "255 starts empty, for building. Mobs try to spawn from the new bottom up, as in 1.18, so with nothing built",
                "below 0 they come a little less often. The overworld (0) follows its world type instead. A dimension that was",
                "already generated (it has region files) keeps y 0 to 255, and one made with the extended height keeps it",
                "after its id is taken out of this list. A dimension where it cannot work is left at y 0 to 255, and the",
                "log says why."})
        @Config.LangKey("config.cavesandcliffsbackport.height.dimensions")
        public String[] dimensions = {};

        @Config.RequiresWorldRestart
        @Config.Comment({"Worker threads that build the 1.18 terrain of a Caves & Cliffs world ahead of the server thread.",
                "0: the computer's cores less two, from 1 to 6."})
        @Config.LangKey("config.cavesandcliffsbackport.height.terrainThreads")
        @Config.RangeInt(min = 0, max = 32)
        public int terrainThreads = 0;

        @Config.RequiresWorldRestart
        @Config.Comment({"New Caves & Cliffs worlds with 1.18 terrain also get the newer versions' biomes the installed backports",
                "have blocks for: 1.19's mangrove swamps and deep dark with Wild Update Backport, 1.20's cherry groves with",
                "Trails & Tales Backport, 1.21.4's pale gardens with Tricky Trials Backport, placed where those versions place",
                "them. Worlds keep the biomes they were made with."})
        @Config.LangKey("config.cavesandcliffsbackport.height.newerBiomes")
        public boolean newerBiomes = true;

        @Config.Comment({"With Tricky Trials Backport, new worlds place pale gardens as 1.21.5 and later do (the default: the",
                "newest version installed). On: as 1.21.4 does, for comparing seeds with 1.21.4. Read when a world is made."})
        @Config.LangKey("config.cavesandcliffsbackport.height.paleGarden1214")
        public boolean paleGarden1214 = false;

        @Setting.NewChunks
        @Config.Comment({"New chunks of Caves & Cliffs worlds and hybrid worlds (height.otherWorldTypes) get one flat layer of",
                "bedrock at y -64 and none above it, instead of 1.18's uneven floor from y -64 to -60. For mods that",
                "need a flat floor (quarries, void and bedrock miners). Chunks made before it is turned on keep their bedrock.",
                "The Nether is not this mod's terrain and keeps its own bedrock."})
        @Config.LangKey("config.cavesandcliffsbackport.height.flatBedrock")
        public boolean flatBedrock = false;

        @Config.Comment({"Hybrid worlds (height.otherWorldTypes): a liquid another mod's terrain keeps on y 0, the bottom of",
                "a world of 0 to 255, gets deepslate under it where a cave below would let it run out. RLCraft Dregora's",
                "parasite biomes have dead blood there. Chunks already explored are closed once, when they next load. Off:",
                "it runs down into the caves."})
        @Config.LangKey("config.cavesandcliffsbackport.height.sealOldFloor")
        public boolean sealOldFloor = true;

        @Config.RequiresWorldRestart
        @Setting.NewChunks
        @Setting.Vanilla("false")
        @Config.Comment({"Other mods' overworld biomes (Biomes O' Plenty, Defiled Lands, Traverse, any in Forge's BiomeManager)",
                "generate in Caves & Cliffs worlds with 1.18 terrain: each takes the place of the 1.18 biome closest to it,",
                "in some regions, with its own top blocks, plants, trees and mobs. The log lists which takes whose place.",
                "Off, or with no such mod installed, the terrain is exactly 1.18's."})
        @Config.LangKey("config.cavesandcliffsbackport.height.moddedBiomes")
        public boolean moddedBiomes = true;

        @Config.RequiresWorldRestart
        @Setting.NewChunks
        @Setting.ListOf(Setting.Kind.ANY)
        @Config.Comment("Biomes (modid:name) or whole mods (modid) left out of the 1.18 terrain.")
        @Config.LangKey("config.cavesandcliffsbackport.height.moddedBiomesExcluded")
        public String[] moddedBiomesExcluded = {};

        @Config.RequiresWorldRestart
        @Setting.NewChunks
        @Setting.ListOf(Setting.Kind.BIOME)
        @Config.Comment({"The 1.18 biome a modded biome takes the place of, where the automatic choice is wrong:",
                "modid:name=1.18 name, for example biomesoplenty:grove=forest."})
        @Config.LangKey("config.cavesandcliffsbackport.height.moddedBiomeHosts")
        public String[] moddedBiomeHosts = {};

        @Config.RequiresWorldRestart
        @Setting.NewChunks
        @Config.Comment({"The size of the regions modded biomes come in, as TerraBlender's overworld_region_size: each step",
                "doubles them. Biomes O' Plenty places its biomes through TerraBlender's regions from 1.18 on."})
        @Config.LangKey("config.cavesandcliffsbackport.height.terraBlenderRegionSize")
        @Config.RangeInt(min = 2, max = 6)
        public int terraBlenderRegionSize = 3;

        @Config.RequiresWorldRestart
        @Setting.NewChunks
        @Config.Comment("The weight of vanilla's regions, as TerraBlender's vanilla_overworld_region_weight.")
        @Config.LangKey("config.cavesandcliffsbackport.height.vanillaRegionWeight")
        @Config.RangeInt(min = 0, max = 1000)
        public int vanillaRegionWeight = 10;

        @Config.RequiresWorldRestart
        @Setting.NewChunks
        @Config.Comment("The weight of Biomes O' Plenty's regions, as its bop_overworld_region_weight.")
        @Config.LangKey("config.cavesandcliffsbackport.height.bopRegionWeight")
        @Config.RangeInt(min = 0, max = 1000)
        public int bopRegionWeight = 13;

        @Config.RequiresWorldRestart
        @Setting.NewChunks
        @Config.Comment("The weight of Biomes O' Plenty's rare regions, as its bop_overworld_rare_region_weight.")
        @Config.LangKey("config.cavesandcliffsbackport.height.bopRareRegionWeight")
        @Config.RangeInt(min = 0, max = 1000)
        public int bopRareRegionWeight = 2;

        @Config.RequiresWorldRestart
        @Setting.NewChunks
        @Config.Comment({"The weight of the region every other mod's biomes share (Defiled Lands, Traverse, any in Forge's",
                "BiomeManager), each in the place of the 1.18 biomes it fits."})
        @Config.LangKey("config.cavesandcliffsbackport.height.otherModsRegionWeight")
        @Config.RangeInt(min = 0, max = 1000)
        public int otherModsRegionWeight = 3;

        @Setting.NewChunks
        @Config.Comment({"Other mods' overworld ores move down in Caves & Cliffs worlds with 1.18 terrain, as 1.18 moved vanilla's:",
                "an ore another mod generates at y 0 to 63 is placed at twice that minus 64 (y 10 at -44, y 40 at 16), in",
                "stone, deepslate or tuff, and those mods' veins below y 64 are doubled so each block of rock keeps the mod's",
                "own share of ore. Ores above y 63, Nether and End ores, and everything that is not an ore stay where the mod",
                "puts them."})
        @Config.LangKey("config.cavesandcliffsbackport.height.moddedOreHeights")
        public boolean moddedOreHeights = true;

        @Config.RequiresMcRestart
        @Setting.NewChunks
        @Config.Comment({"With Ore Stone Variants installed: worlds with 1.18 terrain have 1.18's ores and stones only, in 1.18's amounts",
                "and at its heights, and an ore in granite, diorite or andesite is that mod's block for it. In deepslate its ores are",
                "deepslate ores, in Default worlds too, and its ores drop raw ore where the plain ore does. Off: both mods' ores generate."})
        @Config.LangKey("config.cavesandcliffsbackport.height.oreStoneVariants")
        public boolean oreStoneVariants = true;

        @Setting.NewChunks
        @Config.Comment({"Large ore veins for other mods' metals in Caves & Cliffs worlds with 1.18 terrain, made as 1.18 makes the",
                "copper and iron veins: long ribbons of the mod's ore (its deepslate form in deepslate) with 2% raw ore blocks, in",
                "granite or tuff. They go where the rock is plain stone or deepslate, so vanilla's veins stay as they are.",
                "Only metals with a raw ore (deepslate.moddedRawOres) and an ore in the game get veins."})
        @Config.LangKey("config.cavesandcliffsbackport.height.moddedOreVeins")
        public boolean moddedOreVeins = true;

        @Setting.NewChunks
        @Config.Comment({"The metals that get veins, by ore dictionary name, each with its band: upper (y 0 to 50 in granite, like",
                "copper) or lower (y -60 to -8 in tuff, like iron). A band's metals share its veins, each in regions of its own.",
                "A third part picks the ore when several mods have one (Tin=upper=thermalfoundation:ore:1); else the first found."})
        @Config.LangKey("config.cavesandcliffsbackport.height.moddedOreVeinMetals")
        public String[] moddedOreVeinMetals = {"Tin=upper", "Aluminum=upper", "Zinc=upper", "Nickel=upper", "Lead=lower",
                "Silver=lower", "Osmium=lower", "Uranium=lower", "Thorium=lower", "Yellorium=lower"};

        @Setting.NewChunks
        @Config.Comment({"How much rock the modded veins take, as a share of what vanilla's copper and iron veins take: 1 is about",
                "the same, 2 twice, 0.5 half."})
        @Config.LangKey("config.cavesandcliffsbackport.height.moddedOreVeinFrequency")
        @Config.RangeDouble(min = 0.0D, max = 4.0D)
        public double moddedOreVeinFrequency = 1.0D;
    }

    public static final class Changes {
        @Config.Comment("Monsters spawn only where block light is 0 (1.18), from spawners too.")
        @Config.LangKey("config.cavesandcliffsbackport.changes.monsterSpawnLight")
        public boolean monsterSpawnLight = true;

        @Config.Comment("Each player has a mob cap of their own (1.18): mobs within 128 blocks of a player count toward that player's cap, and mobs spawn near a player only while that player's cap has room. The world's cap still applies.")
        @Config.LangKey("config.cavesandcliffsbackport.changes.localMobCap")
        public boolean localMobCap = true;

        @Setting.NewChunks
        @Config.Comment("Mineshafts as 1.17 builds them: logs hold up bridges from the ground below, or a fence and chain hang them from the ceiling; cobwebs only where they touch two solid blocks; supports are not cut by other passages.")
        @Config.LangKey("config.cavesandcliffsbackport.changes.mineshaftSupports")
        public boolean mineshaftSupports = true;

        @Config.Comment("Experience orbs of the same size merge into one (1.17), which gives its experience one orb at a time, and orbs stop following players who have died.")
        @Config.LangKey("config.cavesandcliffsbackport.changes.experienceOrbs")
        public boolean experienceOrbs = true;

        @Config.Comment("Rabbits spawn on grass blocks, snow, snow blocks and sand, wolves on grass blocks, snow and snow blocks (1.18).")
        @Config.LangKey("config.cavesandcliffsbackport.changes.snowSpawns")
        public boolean snowSpawns = true;

        @Setting.NewChunks
        @Config.Comment("Strongholds under the ocean are buried in the seabed instead of standing open in the water (1.17), in Default worlds. Caves & Cliffs worlds always bury them.")
        @Config.LangKey("config.cavesandcliffsbackport.changes.strongholdBurial")
        public boolean strongholdBurial = true;

        @Config.Comment("Minecarts in water go half as fast, sink slowly and slow down (1.17).")
        @Config.LangKey("config.cavesandcliffsbackport.changes.minecartsInWater")
        public boolean minecartsInWater = true;

        @Config.Comment("A shulker box item destroyed by lava, fire, cactus or an explosion drops its contents (1.17).")
        @Config.LangKey("config.cavesandcliffsbackport.changes.shulkerBoxContents")
        public boolean shulkerBoxContents = true;

        @Config.Comment("Flowers, saplings, grass, ferns, dead bushes and sugar cane can be planted on mycelium, and pumpkins and melons grow onto it (1.17).")
        @Config.LangKey("config.cavesandcliffsbackport.changes.myceliumPlants")
        public boolean myceliumPlants = true;

        @Config.Comment("Names typed in an anvil can be 50 characters long instead of 35 (1.17).")
        @Config.LangKey("config.cavesandcliffsbackport.changes.anvilNames")
        public boolean anvilNames = true;

        @Setting.Client
        @Config.Comment("Absorption hearts show the withered heart under Wither and stay golden under Poison, instead of going blank (1.17).")
        @Config.LangKey("config.cavesandcliffsbackport.changes.absorptionHearts")
        public boolean absorptionHearts = true;

        @Config.Comment("Sleeping through the night clears the weather only when it is raining or snowing; on a clear night the weather keeps its timer (1.18).")
        @Config.LangKey("config.cavesandcliffsbackport.changes.sleepWeather")
        public boolean sleepWeather = true;

        @Config.Comment("Horses, donkeys and mules follow players holding a golden carrot, golden apple or enchanted golden apple, and llamas players holding a hay bale (1.18).")
        @Config.LangKey("config.cavesandcliffsbackport.changes.horseTempting")
        public boolean horseTempting = true;

        @Config.Comment("Enchanting tables give off light level 7 (1.18).")
        @Config.LangKey("config.cavesandcliffsbackport.changes.enchantingTableLight")
        public boolean enchantingTableLight = true;

        @Setting.Client
        @Config.Comment("Brushing past a wall at a shallow angle no longer stops sprinting (1.18).")
        @Config.LangKey("config.cavesandcliffsbackport.changes.sprintCollisions")
        public boolean sprintCollisions = true;
    }

    // ------------------------------------------------------------------------------------------

    /** Saves edits made in the in-game config screen. */
    @Mod.EventBusSubscriber(modid = CavesAndCliffsBackport.MOD_ID)
    public static final class EventHandler {
        private EventHandler() {
        }

        @SubscribeEvent
        public static void onConfigChanged(ConfigChangedEvent.OnConfigChangedEvent event) {
            if (CavesAndCliffsBackport.MOD_ID.equals(event.getModID())) {
                ConfigManager.sync(CavesAndCliffsBackport.MOD_ID, Config.Type.INSTANCE);
            }
        }
    }

    private ModConfig() {
    }
}
