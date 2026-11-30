package ffdprobe;

import java.lang.reflect.*;
import java.util.*;
import net.minecraftforge.common.DimensionManager;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.event.FMLServerStartedEvent;

@Mod(modid = "ffdprobe", name = "FFDProbe", version = "1", acceptableRemoteVersions = "*")
public class Probe {
    static Method m(Class<?> c, String a, String b, Class<?>... p) throws Exception {
        for (Class<?> k = c; k != null; k = k.getSuperclass()) {
            for (String n : new String[] {a, b}) {
                try { Method x = k.getDeclaredMethod(n, p); x.setAccessible(true); return x; } catch (NoSuchMethodException e) { }
            }
        }
        throw new NoSuchMethodException(a + "/" + b);
    }

    @Mod.EventHandler
    public void started(FMLServerStartedEvent e) throws Exception {
        Object world = DimensionManager.getWorld(0);
        Class<?> W = Class.forName("net.minecraft.world.World");
        Class<?> BP = Class.forName("net.minecraft.util.math.BlockPos");
        Class<?> NBT = Class.forName("net.minecraft.nbt.NBTTagCompound");
        Class<?> TE = Class.forName("net.minecraft.tileentity.TileEntity");
        Class<?> CH = Class.forName("net.minecraft.world.chunk.Chunk");
        Constructor<?> bp = BP.getConstructor(int.class, int.class, int.class);
        Method chunk = m(W, "getChunk", "func_72964_e", int.class, int.class);
        Method state = m(W, "getBlockState", "func_180495_p", BP);
        Method tile = m(W, "getTileEntity", "func_175625_s", BP);
        Method write = m(TE, "writeToNBT", "func_189515_b", NBT);
        Method dirty = m(CH, "markDirty", "func_76630_e");
        Method lists = m(CH, "getEntityLists", "func_177429_s");
        int r = Integer.getInteger("ffdprobe.r", 3);
        for (int cx = 4 - r; cx <= 4 + r; cx++) for (int cz = -4 - r; cz <= -4 + r; cz++) {
            Object c = chunk.invoke(world, cx, cz);
            dirty.invoke(c);
        }
        int[][] pos = {{60,-61,-60},{61,-61,-60},{62,-61,-60},{63,-61,-60},{64,-61,-60},{65,-61,-60},{66,-61,-60},{67,-61,-60},{68,-61,-60},
            {60,-60,-62},{62,-60,-62},{60,8,-60},{61,8,-60},{62,8,-60},{63,8,-60},{64,8,-60},{60,8,-62},
            {60,300,-60},{61,300,-60},{62,300,-60},{63,300,-60},{64,300,-60},{60,300,-62},{60,-64,-60},{60,-63,-60},{60,319,-60}};
        for (int[] p : pos) {
            Object at = bp.newInstance(p[0], p[1], p[2]);
            Object st = state.invoke(world, at);
            Object te = tile.invoke(world, at);
            String tes = "";
            if (te != null) tes = " TE " + write.invoke(te, NBT.newInstance());
            System.out.println("PROBE block " + p[0] + " " + p[1] + " " + p[2] + " = " + st + tes);
        }
        for (int cx = 2; cx <= 5; cx++) for (int cz = -6; cz <= -3; cz++) {
            Object c = chunk.invoke(world, cx, cz);
            for (Object list : (Object[]) lists.invoke(c)) {
                for (Object ent : (Iterable<?>) list) {
                    String n = String.valueOf(m(Class.forName("net.minecraft.entity.Entity"), "getName", "func_70005_c_").invoke(ent));
                    if (n.startsWith("Marker")) {
                        Field y = null;
                        for (Class<?> k = ent.getClass(); k != null && y == null; k = k.getSuperclass()) {
                            for (String f : new String[] {"posY", "field_70163_u"}) { try { y = k.getDeclaredField(f); } catch (NoSuchFieldException x) { } }
                        }
                        System.out.println("PROBE entity " + n + " " + ent.getClass().getName() + " y=" + y.get(ent));
                    }
                }
            }
        }
        System.out.println("PROBE DONE");
    }
}
