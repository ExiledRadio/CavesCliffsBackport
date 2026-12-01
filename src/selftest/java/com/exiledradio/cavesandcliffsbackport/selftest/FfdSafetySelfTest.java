package com.exiledradio.cavesandcliffsbackport.selftest;

import com.exiledradio.cavesandcliffsbackport.upgrade.ffd.FfdConversion;
import net.minecraft.block.Block;
import net.minecraft.nbt.CompressedStreamTools;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.world.chunk.storage.RegionFile;
import net.minecraftforge.fml.common.registry.ForgeRegistries;
import net.minecraft.util.ResourceLocation;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.nio.file.Files;
import java.util.Arrays;

/**
 * The Farmer's Future Delight conversion when a region file fails ({@code upgrade.ffd.FfdConversion},
 * docs/FFD_WORLDS.md), on a small FFD world made here in a temporary folder (one FFD block, saved under a free id, in
 * one chunk of {@code region/r.0.0.mca}); the game's own world is not touched.
 *
 * <ol>
 *   <li>With {@code -Dcavesandcliffsbackport.ffd.fail} naming the file: it is backed up to {@code ffd-backup/}, left
 *       as it was, the state file says {@code partial} and lists it, and its chunks are converted as they are read.</li>
 *   <li>Without: the next start converts it, the state says {@code converted}, the backup is still the original.</li>
 * </ol>
 */
public final class FfdSafetySelfTest implements SelfTest {

    private static final String FFD_BLOCK = "farmers_future_delight:chiseled_deepslate";
    private static final String OUR_BLOCK = "cavesandcliffsbackport:chiseled_deepslate";
    private static final int OLD_ID = 4000;

    @Override
    public String name() {
        return "ffdsafety";
    }

    @Override
    public void run(Check check) throws Exception {
        if (!FfdConversion.possible()) {
            check.fail("the conversion cannot run in this game (extended height off?)");
            return;
        }
        Block ours = ForgeRegistries.BLOCKS.getValue(new ResourceLocation(OUR_BLOCK));
        if (!check.ok(ours != null, OUR_BLOCK + " is registered")) {
            return;
        }
        int ourId = Block.getIdFromBlock(ours);
        File dir = Files.createTempDirectory("ffdsafety").toFile();
        String old = System.getProperty(FfdConversion.FAIL_PROPERTY);
        try {
            makeWorld(dir);
            File region = new File(dir, "region/r.0.0.mca");
            byte[] original = Files.readAllBytes(region.toPath());
            File state = new File(dir, "data/" + FfdConversion.STATE_FILE);
            File backup = new File(dir, FfdConversion.BACKUP_DIR + "/region/r.0.0.mca");

            // 1. The file fails.
            System.setProperty(FfdConversion.FAIL_PROPERTY, "region/r.0.0.mca");
            FfdConversion.worldConstructed(check.world, dir, check.world.getWorldInfo());
            NBTTagCompound s = read(state);
            check.ok(s != null, "a state file is written");
            if (s != null) {
                check.eq(FfdConversion.PARTIAL, s.getString("State"), "state after a failure");
                NBTTagList failed = s.getTagList("Failed", 8);
                check.eq(1, failed.tagCount(), "failed files");
                check.eq("region/r.0.0.mca", failed.getStringTagAt(0), "the failed file");
            }
            check.ok(new File(dir, FfdConversion.BACKUP).isFile(), "level.dat is backed up");
            check.ok(backup.isFile() && Arrays.equals(original, Files.readAllBytes(backup.toPath())),
                    "the failed region file is backed up, as it was");
            check.ok(Arrays.equals(original, Files.readAllBytes(region.toPath())), "the failed region file is left as it was");
            check.ok(FfdConversion.lazyActive(), "chunks of the failed region are converted as they load");

            // Its chunk, read by the game: converted before a block of it is read.
            NBTTagCompound level = readChunk(region).getCompoundTag("Level");
            check.eq(OLD_ID, blockAt0(level), "the chunk on disk still has the FFD id");
            FfdConversion.readChunk(check.world, dir, level);
            check.eq(ourId, blockAt0(level), "the chunk as read has " + OUR_BLOCK);
            check.ok(level.getBoolean(FfdConversion.MARK), "the chunk as read is marked converted");
            // A chunk of another world is not touched.
            NBTTagCompound other = readChunk(region).getCompoundTag("Level");
            FfdConversion.readChunk(check.world, new File(dir, "elsewhere"), other);
            check.eq(OLD_ID, blockAt0(other), "a chunk of another world is left alone");

            // 2. The cause is gone: the next start converts it.
            System.clearProperty(FfdConversion.FAIL_PROPERTY);
            FfdConversion.worldConstructed(check.world, dir, check.world.getWorldInfo());
            s = read(state);
            check.eq(FfdConversion.CONVERTED, s == null ? null : s.getString("State"), "state after the retry");
            check.eq(0, s == null ? -1 : s.getTagList("Failed", 8).tagCount(), "failed files after the retry");
            check.ok(!FfdConversion.lazyActive(), "nothing is left to convert as it loads");
            NBTTagCompound after = readChunk(region).getCompoundTag("Level");
            check.eq(ourId, blockAt0(after), "the retried file has " + OUR_BLOCK);
            check.ok(after.getBoolean(FfdConversion.MARK), "the retried chunk is marked converted");
            check.ok(Arrays.equals(original, Files.readAllBytes(backup.toPath())), "the backup is still the original");

            // 3. A third start does nothing.
            byte[] converted = Files.readAllBytes(region.toPath());
            FfdConversion.worldConstructed(check.world, dir, check.world.getWorldInfo());
            check.ok(Arrays.equals(converted, Files.readAllBytes(region.toPath())), "a converted world is not converted again");
        } finally {
            if (old == null) {
                System.clearProperty(FfdConversion.FAIL_PROPERTY);
            } else {
                System.setProperty(FfdConversion.FAIL_PROPERTY, old);
            }
            // The open world's own conversion state: the temporary world's is never the open world's.
            FfdConversion.worldConstructed(check.world, new File(dir, "none"), check.world.getWorldInfo());
            delete(dir);
        }
    }

    /** level.dat with the FFD block at {@link #OLD_ID}, and region/r.0.0.mca with chunk 0, 0 holding it at 0, 0, 0. */
    private static void makeWorld(File dir) throws Exception {
        NBTTagCompound root = new NBTTagCompound();
        NBTTagCompound data = new NBTTagCompound();
        data.setString("generatorName", "default");
        root.setTag("Data", data);
        NBTTagList ids = new NBTTagList();
        NBTTagCompound e = new NBTTagCompound();
        e.setString("K", FFD_BLOCK);
        e.setInteger("V", OLD_ID);
        ids.appendTag(e);
        NBTTagCompound blocks = new NBTTagCompound();
        blocks.setTag("ids", ids);
        NBTTagCompound registries = new NBTTagCompound();
        registries.setTag("minecraft:blocks", blocks);
        NBTTagCompound fml = new NBTTagCompound();
        fml.setTag("Registries", registries);
        root.setTag("FML", fml);
        try (FileOutputStream out = new FileOutputStream(new File(dir, "level.dat"))) {
            CompressedStreamTools.writeCompressed(root, out);
        }

        NBTTagCompound sec = new NBTTagCompound();
        sec.setByte("Y", (byte) 0);
        byte[] ids2 = new byte[4096];
        byte[] meta = new byte[2048];
        byte[] add = new byte[2048];
        ids2[0] = (byte) (OLD_ID & 255);
        add[0] = (byte) (OLD_ID >> 8);
        sec.setByteArray("Blocks", ids2);
        sec.setByteArray("Data", meta);
        sec.setByteArray("Add", add);
        sec.setByteArray("BlockLight", new byte[2048]);
        sec.setByteArray("SkyLight", new byte[2048]);
        NBTTagList sections = new NBTTagList();
        sections.appendTag(sec);
        NBTTagCompound level = new NBTTagCompound();
        level.setInteger("xPos", 0);
        level.setInteger("zPos", 0);
        level.setBoolean("TerrainPopulated", true);
        level.setTag("Sections", sections);
        level.setTag("Entities", new NBTTagList());
        level.setTag("TileEntities", new NBTTagList());
        NBTTagCompound chunk = new NBTTagCompound();
        chunk.setTag("Level", level);
        File regions = new File(dir, "region");
        regions.mkdirs();
        RegionFile rf = new RegionFile(new File(regions, "r.0.0.mca"));
        try (DataOutputStream s = rf.getChunkDataOutputStream(0, 0)) {
            CompressedStreamTools.write(chunk, s);
        }
        rf.close();
    }

    private static NBTTagCompound readChunk(File region) throws Exception {
        RegionFile rf = new RegionFile(region);
        try (DataInputStream s = rf.getChunkDataInputStream(0, 0)) {
            return CompressedStreamTools.read(s);
        } finally {
            rf.close();
        }
    }

    /** The block id at 0, 0, 0 of a chunk's section 0. */
    private static int blockAt0(NBTTagCompound level) {
        NBTTagList sections = level.getTagList("Sections", 10);
        for (int i = 0; i < sections.tagCount(); i++) {
            NBTTagCompound sec = sections.getCompoundTagAt(i);
            if (sec.getByte("Y") == 0) {
                int id = sec.getByteArray("Blocks")[0] & 255;
                if (sec.hasKey("Add", 7)) {
                    id |= (sec.getByteArray("Add")[0] & 15) << 8;
                }
                return id;
            }
        }
        return -1;
    }

    private static NBTTagCompound read(File f) throws Exception {
        if (!f.isFile()) {
            return null;
        }
        try (FileInputStream in = new FileInputStream(f)) {
            return CompressedStreamTools.readCompressed(in);
        }
    }

    private static void delete(File f) {
        File[] kids = f.listFiles();
        if (kids != null) {
            for (File k : kids) {
                delete(k);
            }
        }
        f.delete();
    }
}
