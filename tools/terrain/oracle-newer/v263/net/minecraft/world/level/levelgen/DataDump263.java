package net.minecraft.world.level.levelgen;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import net.minecraft.SharedConstants;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.resources.RegistryOps;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;

/**
 * Vanilla 26.3's placed features as JSON (through PlacedFeature.DIRECT_CODEC, inline features resolved), for porting
 * their data. Arguments: name [name...] (placed feature paths), or "all" for every one.
 */
public final class DataDump263 {
    public static void main(String[] args) throws Exception {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        HolderLookup.Provider lookup = VanillaRegistries.createWorldLookup();
        RegistryOps<JsonElement> ops = RegistryOps.create(com.mojang.serialization.JsonOps.INSTANCE, lookup);
        java.util.Set<String> want = new java.util.HashSet<>(java.util.Arrays.asList(args));
        com.google.gson.Gson gson = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
        lookup.lookupOrThrow(Registries.PLACED_FEATURE).listElements().forEach(r -> {
            String n = r.key().identifier().getPath();
            if (want.contains("all") || want.contains(n)) {
                PlacedFeature pf = r.value();
                JsonElement e = PlacedFeature.DIRECT_CODEC.encodeStart(ops, pf).getOrThrow();
                System.out.println("### " + n);
                System.out.println(gson.toJson(e));
            }
        });
        lookup.lookupOrThrow(Registries.FEATURE).listElements().forEach(r -> {
            String n = r.key().identifier().getPath();
            if (want.contains("all") || want.contains("f:" + n)) {
                JsonElement e = net.minecraft.world.level.levelgen.feature.Feature.DIRECT_CODEC.encodeStart(ops, r.value()).getOrThrow();
                System.out.println("### f:" + n);
                System.out.println(gson.toJson(e));
            }
        });
    }
}
