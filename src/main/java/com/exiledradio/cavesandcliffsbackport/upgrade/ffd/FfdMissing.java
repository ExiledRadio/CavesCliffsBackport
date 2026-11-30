package com.exiledradio.cavesandcliffsbackport.upgrade.ffd;

import com.exiledradio.cavesandcliffsbackport.CavesAndCliffsBackport;
import net.minecraft.block.Block;
import net.minecraft.enchantment.Enchantment;
import net.minecraft.item.Item;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionType;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.SoundEvent;
import net.minecraft.world.biome.Biome;
import net.minecraftforge.event.RegistryEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.registry.EntityEntry;
import net.minecraftforge.fml.common.registry.ForgeRegistries;
import net.minecraftforge.fml.common.registry.VillagerRegistry;
import net.minecraftforge.registries.IForgeRegistry;
import net.minecraftforge.registries.IForgeRegistryEntry;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * A world saved with Farmer's Future Delight, opened without it: its names are missing. Blocks and biomes are
 * stored by number in chunks, so the conversion ({@link FfdConversion}) rewrites those numbers itself and their
 * names are dropped here. Items, entities, enchantments and potions are remapped to the backport's (Forge keeps the
 * FFD name as an alias, so a stack or mob anywhere loads as ours); one with no installed counterpart is dropped
 * rather than left to FML's missing-entries prompt, which would stop a dedicated server until someone answers it.
 *
 * <p>Only when the conversion can run ({@link FfdConversion#possible()}); otherwise FML asks as it would.
 */
@Mod.EventBusSubscriber(modid = CavesAndCliffsBackport.MOD_ID)
public final class FfdMissing {

    private FfdMissing() {
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void blocks(RegistryEvent.MissingMappings<Block> event) {
        if (!FfdConversion.possible()) {
            return;
        }
        int n = 0;
        for (RegistryEvent.MissingMappings.Mapping<Block> m : event.getAllMappings()) {
            if (FfdTable.isFfd(m.key)) {
                m.ignore();
                n++;
            }
        }
        if (n > 0) {
            FfdConversion.sawFfdWorld();
            CavesAndCliffsBackport.LOGGER.info("Farmer's Future Delight world: its {} blocks are converted with its chunks.", n);
        }
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void items(RegistryEvent.MissingMappings<Item> event) {
        if (!FfdConversion.possible()) {
            return;
        }
        List<ResourceLocation> names = new ArrayList<>();
        for (RegistryEvent.MissingMappings.Mapping<Item> m : event.getAllMappings()) {
            if (FfdTable.isFfd(m.key)) {
                names.add(m.key);
            }
        }
        Map<String, Integer> shared = FfdTable.get().itemTargetCounts(names);
        int remapped = 0;
        List<String> lost = new ArrayList<>();
        for (RegistryEvent.MissingMappings.Mapping<Item> m : event.getAllMappings()) {
            if (!FfdTable.isFfd(m.key)) {
                continue;
            }
            Object[] t = FfdTable.get().item(m.key.toString());
            Item target = t == null ? null : ForgeRegistries.ITEMS.getValue(new ResourceLocation((String) t[0]));
            // A target two FFD items share (FFD's five dyes are 1.12's one) cannot take two ids: the conversion
            // rewrites those stacks by name, and anything it does not reach is dropped.
            if (target != null && shared.getOrDefault((String) t[0], 0) == 1 && ForgeRegistries.ITEMS.getKey(target) != null) {
                m.remap(target);
                remapped++;
            } else {
                m.ignore();
                if (target == null) {
                    lost.add(m.key.getPath());
                }
            }
        }
        if (remapped > 0 || !lost.isEmpty()) {
            CavesAndCliffsBackport.LOGGER.info("Farmer's Future Delight world: {} items remapped to the backports'; {} with no "
                    + "installed counterpart are removed: {}", remapped, lost.size(), lost);
        }
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void biomes(RegistryEvent.MissingMappings<Biome> event) {
        ignoreAll(event);
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void sounds(RegistryEvent.MissingMappings<SoundEvent> event) {
        ignoreAll(event);
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void professions(RegistryEvent.MissingMappings<VillagerRegistry.VillagerProfession> event) {
        ignoreAll(event);
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void entities(RegistryEvent.MissingMappings<EntityEntry> event) {
        if (!FfdConversion.possible()) {
            return;
        }
        for (RegistryEvent.MissingMappings.Mapping<EntityEntry> m : event.getAllMappings()) {
            if (FfdTable.isFfd(m.key) && m.getAction() == RegistryEvent.MissingMappings.Action.DEFAULT) {
                String t = FfdTable.get().entity(m.key.toString());
                remapOrIgnore(m, ForgeRegistries.ENTITIES, t);
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void enchantments(RegistryEvent.MissingMappings<Enchantment> event) {
        others(event, ForgeRegistries.ENCHANTMENTS, "ENCHANTMENTS");
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void potions(RegistryEvent.MissingMappings<Potion> event) {
        others(event, ForgeRegistries.POTIONS, "POTIONS");
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void potionTypes(RegistryEvent.MissingMappings<PotionType> event) {
        others(event, ForgeRegistries.POTION_TYPES, "POTION_TYPES");
    }

    private static <T extends IForgeRegistryEntry<T>> void others(RegistryEvent.MissingMappings<T> event,
            IForgeRegistry<T> reg, String name) {
        if (!FfdConversion.possible()) {
            return;
        }
        for (RegistryEvent.MissingMappings.Mapping<T> m : event.getAllMappings()) {
            if (FfdTable.isFfd(m.key)) {
                remapOrIgnore(m, reg, FfdTable.get().other(name, m.key.toString()));
            }
        }
    }

    private static <T extends IForgeRegistryEntry<T>> void remapOrIgnore(RegistryEvent.MissingMappings.Mapping<T> m,
            IForgeRegistry<T> reg, String target) {
        T t = target == null ? null : FfdTable.present(reg, target);
        if (t != null) {
            m.remap(t);
        } else {
            m.ignore();
        }
    }

    private static <T extends IForgeRegistryEntry<T>> void ignoreAll(RegistryEvent.MissingMappings<T> event) {
        if (!FfdConversion.possible()) {
            return;
        }
        for (RegistryEvent.MissingMappings.Mapping<T> m : event.getAllMappings()) {
            if (FfdTable.isFfd(m.key)) {
                m.ignore();
            }
        }
    }
}
