package com.exiledradio.cavesandcliffsbackport.selftest;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityList;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemMonsterPlacer;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.CompressedStreamTools;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.tileentity.TileEntityChest;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldServer;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.registry.EntityEntry;
import net.minecraftforge.fml.common.registry.EntityRegistry;
import net.minecraftforge.fml.common.registry.ForgeRegistries;

import java.io.File;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;
import java.util.UUID;

/**
 * A goat across two runs of one world, with any versions of the mods: whatever goat the first run has (Backport Core's
 * {@code backportcore:goat} since Core 1.6.0, or before it Caves &amp; Cliffs' {@code cavesandcliffsbackport:goat} or Wild
 * Update's {@code wildupdatebackport:goat}) loads in the second as the goat that run has, with every saved tag. Only
 * run when asked by name ({@code -Pselftest=goatcarry}), never in {@code all}. The test touches the goat only by name
 * and reflection, so the same file runs on a mod version from before the move (the release check copies it there):
 * <ol>
 *   <li>no {@code goatcarry.txt}: saves a screaming, one-horned, named goat with set cooldowns far from spawn (its
 *       chunks around it stay unloaded, so it never ticks), its whole tag in {@code goatcarry.nbt}, and a chest with a
 *       spawn egg naming the goat's entity;</li>
 *   <li>with it: finds that goat, checks it is this run's goat and that it saves back tag for tag as the first run
 *       saved it; checks the egg still names the first run's goat and hatches this run's.</li>
 * </ol>
 */
public final class GoatCarrySelfTest implements SelfTest, SelfTest.ByNameOnly {

    private static final BlockPos AT = new BlockPos(24008, 101, 24008);
    private static final String[] NAMES = {"backportcore:goat", "cavesandcliffsbackport:goat", "wildupdatebackport:goat"};

    @Override
    public String name() {
        return "goatcarry";
    }

    /** @return the goat registered in this game under its own name (an alias does not count), or null */
    static ResourceLocation goatName() {
        for (String n : NAMES) {
            ResourceLocation id = new ResourceLocation(n);
            EntityEntry e = ForgeRegistries.ENTITIES.getValue(id);
            if (e != null && id.equals(e.getRegistryName())) {
                return id;
            }
        }
        return null;
    }

    @Override
    public void run(Check c) throws Exception {
        WorldServer world = c.world;
        File txt = world.getMinecraftServer().getFile("goatcarry.txt");
        File nbt = world.getMinecraftServer().getFile("goatcarry.nbt");
        ResourceLocation name = goatName();
        String mods = "Core " + version("backportcore") + ", C&C " + version("cavesandcliffsbackport") + ", WU " + version("wildupdatebackport");
        if (!c.ok(name != null, "a goat is registered (" + mods + ")")) {
            return;
        }
        BlockPos chest = AT.add(3, 0, 0);
        if (!txt.isFile()) {
            world.getChunk(AT);
            for (BlockPos p : BlockPos.getAllInBox(AT.add(-3, -1, -3), AT.add(3, -1, 3))) {
                world.setBlockState(p, Blocks.STONE.getDefaultState(), 2);
            }
            Entity goat = EntityList.createEntityByIDFromName(name, world);
            goat.setLocationAndAngles(AT.getX() + 0.5D, AT.getY(), AT.getZ() + 0.5D, 30.0F, 0.0F);
            call(goat, "setScreamingGoat", true);
            call(goat, "setHorns", false, true);
            call(goat, "setRamCooldown", 4321);
            call(goat, "setJumpCooldown", 765);
            goat.setCustomNameTag("carried");
            call(goat, "enablePersistence");
            c.ok(world.spawnEntity(goat), "saved " + name + " at " + AT + " (" + mods + ")");
            CompressedStreamTools.write(goat.writeToNBT(new NBTTagCompound()), nbt);
            ItemStack egg = new ItemStack(Items.SPAWN_EGG);
            ItemMonsterPlacer.applyEntityIdToItemStack(egg, name);
            world.setBlockState(chest, Blocks.CHEST.getDefaultState(), 2);
            ((TileEntityChest) world.getTileEntity(chest)).setInventorySlotContents(0, egg);
            Files.write(txt.toPath(), (goat.getUniqueID() + "\n" + name).getBytes(StandardCharsets.UTF_8));
            c.ok(true, "goatcarry: saved; run again with the other versions to check it");
            return;
        }
        List<String> lines = Files.readAllLines(txt.toPath(), StandardCharsets.UTF_8);
        UUID id = UUID.fromString(lines.get(0).trim());
        ResourceLocation was = new ResourceLocation(lines.get(1).trim());
        world.getChunk(AT);
        Entity e = world.getEntityFromUuid(id);
        if (!c.ok(e != null, "the goat saved as " + was + " loaded (" + mods + ")")) {
            return;
        }
        EntityEntry entry = EntityRegistry.getEntry(e.getClass());
        c.eq(name, entry == null ? null : entry.getRegistryName(), "as this game's goat");
        if (!was.equals(name)) {
            c.ok(ForgeRegistries.ENTITIES.getValue(was) == entry, was + " is now an alias of " + name);
        }
        c.ok((Boolean) call(e, "isScreamingGoat"), "still screaming");
        c.ok(!(Boolean) call(e, "hasLeftHorn") && (Boolean) call(e, "hasRightHorn"), "still with only its right horn");
        c.eq(4321, call(e, "getRamCooldown"), "its ram cooldown");
        c.eq(765, call(e, "getJumpCooldown"), "its long jump cooldown");
        c.eq("carried", e.getCustomNameTag(), "and its name");
        NBTTagCompound saved = CompressedStreamTools.read(nbt);
        NBTTagCompound now = e.writeToNBT(new NBTTagCompound());
        c.ok(saved.equals(now), "it saves back tag for tag" + diff(saved, now));

        TileEntity te = world.getTileEntity(chest);
        ItemStack egg = te instanceof TileEntityChest ? ((TileEntityChest) te).getStackInSlot(0) : ItemStack.EMPTY;
        if (c.ok(egg.getItem() == Items.SPAWN_EGG, "the spawn egg in the chest")) {
            c.eq(was.toString(), egg.getTagCompound().getCompoundTag("EntityTag").getString("id"), "its tag still names " + was);
            Entity hatched = ItemMonsterPlacer.spawnCreature(world, ItemMonsterPlacer.getNamedIdFrom(egg), AT.getX() + 0.5D, AT.getY(), AT.getZ() - 2.5D);
            c.ok(hatched != null && hatched.getClass() == entry.getEntityClass(), "and hatches " + name);
            if (hatched != null) {
                hatched.setDead();
            }
        }
        c.ok(txt.delete() && nbt.delete(), "goatcarry files removed");
    }

    private static String version(String mod) {
        return Loader.isModLoaded(mod) ? Loader.instance().getIndexedModList().get(mod).getVersion() : "absent";
    }

    private static String diff(NBTTagCompound a, NBTTagCompound b) {
        StringBuilder out = new StringBuilder();
        for (String key : a.getKeySet()) {
            if (!String.valueOf(a.getTag(key)).equals(String.valueOf(b.getTag(key)))) {
                out.append(" ").append(key).append(": ").append(a.getTag(key)).append(" -> ").append(b.getTag(key)).append(";");
            }
        }
        for (String key : b.getKeySet()) {
            if (!a.hasKey(key)) {
                out.append(" +").append(key).append(";");
            }
        }
        return out.length() == 0 ? "" : " (differs:" + out + ")";
    }

    static Object call(Object target, String name, Object... args) throws ReflectiveOperationException {
        for (Class<?> k = target.getClass(); k != null; k = k.getSuperclass()) {
            for (Method m : k.getDeclaredMethods()) {
                if (m.getName().equals(name) && m.getParameterCount() == args.length) {
                    m.setAccessible(true);
                    return m.invoke(target, args);
                }
            }
        }
        throw new NoSuchMethodException(name);
    }
}
