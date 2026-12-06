package com.exiledradio.cavesandcliffsbackport.selftest;

import com.exiledradio.cavesandcliffsbackport.CavesAndCliffsBackport;
import com.exiledradio.cavesandcliffsbackport.terrain.StateMap;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.event.RegistryEvent;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

/**
 * A 1.18 name two mods register: Lost Infinity's {@code lostinfinity:kelp} (a dry plant for its own dimension) sorted
 * before Update Aquatic's {@code updateaquaticbackport:kelp} by id, so 1.18 oceans got Lost Infinity's kelp and air
 * pockets. Stand-ins, registered only in a test build: {@code aaastandin:kelp} (outside the family, first by id) and,
 * when Update Aquatic is not loaded, a stand-in under its id. The family member's must win.
 */
@Mod.EventBusSubscriber(modid = CavesAndCliffsBackport.MOD_ID)
public final class KelpClashSelfTest implements SelfTest {

    private static Block outsider;
    private static Block family;

    @SubscribeEvent
    public static void blocks(RegistryEvent.Register<Block> event) {
        outsider = new Block(Material.PLANTS).setRegistryName(new ResourceLocation("aaastandin", "kelp"));
        event.getRegistry().register(outsider);
        if (!Loader.isModLoaded("updateaquaticbackport")) {
            family = new Block(Material.PLANTS).setRegistryName(new ResourceLocation("updateaquaticbackport", "kelp"));
            event.getRegistry().register(family);
        }
    }

    @Override
    public String name() {
        return "kelpclash";
    }

    @Override
    public void run(Check check) {
        Block kelp = StateMap.modernBlock("kelp");
        ResourceLocation id = kelp == null ? null : kelp.getRegistryName();
        check.eq("updateaquaticbackport:kelp", String.valueOf(id), "1.18 kelp is the family's, not another mod's");
        check.ok(kelp != outsider, "aaastandin:kelp is never picked over a family kelp");
    }
}
