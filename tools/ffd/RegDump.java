package regdump;

import java.io.*;
import java.lang.reflect.*;
import java.util.*;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.event.FMLServerStartedEvent;
import net.minecraftforge.registries.IForgeRegistry;
import net.minecraftforge.registries.IForgeRegistryEntry;

@Mod(modid = "regdump", name = "RegDump", version = "1", acceptableRemoteVersions = "*")
public class RegDump {
    static Method find(Class<?> c, String a, String b, Class<?>... p) throws Exception {
        try { return c.getMethod(a, p); } catch (NoSuchMethodException e) { return c.getMethod(b, p); }
    }

    @Mod.EventHandler
    public void started(FMLServerStartedEvent e) throws Exception {
        String filter = System.getProperty("regdump.filter", "");
        Class<?> regs = Class.forName("net.minecraftforge.fml.common.registry.ForgeRegistries");
        Class<?> blockC = Class.forName("net.minecraft.block.Block");
        Class<?> itemC = Class.forName("net.minecraft.item.Item");
        Class<?> stackC = Class.forName("net.minecraft.item.ItemStack");
        Method fromMeta = find(blockC, "getStateFromMeta", "func_176203_a", int.class);
        Method metaFrom = find(blockC, "getMetaFromState", "func_176201_c", Class.forName("net.minecraft.block.state.IBlockState"));
        Method subtypes = find(itemC, "getHasSubtypes", "func_77614_k");
        Method key = find(itemC, "getUnlocalizedName", "func_77667_c", stackC);
        Constructor<?> mk = stackC.getConstructor(itemC, int.class, int.class);
        try (PrintWriter out = new PrintWriter(new FileWriter("regdump.txt"))) {
            for (Object o : ((IForgeRegistry<?>) regs.getField("BLOCKS").get(null)).getValuesCollection()) {
                String name = String.valueOf(((IForgeRegistryEntry<?>) o).getRegistryName());
                if (!name.startsWith(filter)) continue;
                for (int m = 0; m < 16; m++) {
                    String s;
                    try {
                        Object st = fromMeta.invoke(o, m);
                        int back = (Integer) metaFrom.invoke(o, st);
                        s = st + (back != m ? " (=" + back + ")" : "");
                    } catch (Throwable t) { s = "ERR " + t; }
                    out.println("B\t" + name + "\t" + m + "\t" + s + "\t" + o.getClass().getName());
                }
            }
            for (Object o : ((IForgeRegistry<?>) regs.getField("ITEMS").get(null)).getValuesCollection()) {
                String name = String.valueOf(((IForgeRegistryEntry<?>) o).getRegistryName());
                if (!name.startsWith(filter)) continue;
                boolean sub = (Boolean) subtypes.invoke(o);
                int n = sub ? 16 : 1;
                for (int m = 0; m < n; m++) {
                    String k;
                    try { k = String.valueOf(key.invoke(o, mk.newInstance(o, 1, m))); } catch (Throwable t) { k = "ERR " + t; }
                    out.println("I\t" + name + "\t" + m + "\t" + k + "\t" + sub + "\t" + o.getClass().getName());
                }
            }
            for (String r : new String[] {"BIOMES", "ENCHANTMENTS", "POTIONS", "POTION_TYPES", "ENTITIES"}) {
                for (Object o : ((IForgeRegistry<?>) regs.getField(r).get(null)).getValuesCollection()) {
                    String name = String.valueOf(((IForgeRegistryEntry<?>) o).getRegistryName());
                    if (name.startsWith(filter)) out.println("R\t" + r + "\t" + name);
                }
            }
        }
        System.out.println("REGDUMP DONE");
    }
}
