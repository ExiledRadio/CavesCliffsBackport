package com.exiledradio.cavesandcliffsbackport.client;

import com.exiledradio.cavesandcliffsbackport.CavesAndCliffsBackport;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.IResource;
import net.minecraft.client.resources.IResourcePack;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.client.FMLClientHandler;
import org.apache.commons.io.IOUtils;

import java.io.InputStream;
import java.util.Arrays;

/**
 * Whether a resource pack replaces one of this mod's own files. Where the mod adjusts a model in code (a
 * different held model, another transform), it does so only for its own model; a pack's model is used as written.
 */
public final class PackOverrides {

    private PackOverrides() {
    }

    /**
     * @param path a path under this mod's assets, as {@code models/item/mace.json}
     * @return true when the file the game loads is not the one in this mod's jar (a pack's, with different content)
     */
    public static boolean replaced(String path) {
        ResourceLocation loc = new ResourceLocation(CavesAndCliffsBackport.MOD_ID, path);
        IResourcePack own = FMLClientHandler.instance().getResourcePackFor(CavesAndCliffsBackport.MOD_ID);
        try (IResource r = Minecraft.getMinecraft().getResourceManager().getResource(loc)) {
            if (own == null || r.getResourcePackName().equals(own.getPackName())) {
                return false;
            }
            byte[] loaded = IOUtils.toByteArray(r.getInputStream());
            try (InputStream in = own.getInputStream(loc)) {
                if (Arrays.equals(loaded, IOUtils.toByteArray(in))) {
                    return false;
                }
            }
            CavesAndCliffsBackport.LOGGER.info("{} comes from the resource pack {}; it is used as the pack has it.", loc, r.getResourcePackName());
            return true;
        } catch (Exception e) {
            return false;
        }
    }
}
