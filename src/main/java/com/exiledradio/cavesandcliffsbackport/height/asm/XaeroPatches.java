package com.exiledradio.cavesandcliffsbackport.height.asm;

import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.MultiANewArrayInsnNode;
import org.objectweb.asm.tree.VarInsnNode;

import java.util.List;

import static com.exiledradio.cavesandcliffsbackport.height.asm.Asm.*;
import static com.exiledradio.cavesandcliffsbackport.height.asm.ModCompatPatches.ldc;
import static com.exiledradio.cavesandcliffsbackport.height.asm.ModCompatPatches.own;

/**
 * Xaero's World Map (1.30.0 to 1.47.0) and Xaero's Minimap (23.4.0 to 26.6.0): the cave view's start and depth, the
 * walk down each column, and the heights both keep. Their map files keep their format: see {@code MapHooks.packHeight}.
 */
final class XaeroPatches {

    private XaeroPatches() {
    }

    /**
     * {@code getCaving(x, y, z, world)}, which both mods have: whether the player is under a roof, and where the cave
     * view starts. Answers the local holding the player's y, or -1.
     */
    private static int caving(MapPatch p, MethodNode m) {
        if (m == null) {
            return -1;
        }
        int world = p.param(m, WORLD_DESC);
        int y = -1;
        // int y = Math.max((int) playerY + 1, 0);
        for (AbstractInsnNode n : p.expect("getCaving.y", m, 1, op(Opcodes.D2I), icst(1), op(Opcodes.IADD), icst(0),
                MapPatch.invoke("max", "max"), istore(-1))) {
            y = MapPatch.var(at(n, 5));
            MapPatch.bottom(m, at(n, 3), world);
            replace(m, n, list(MapPatch.load(world), MapPatch.map("floorY", "(D" + WORLD_DESC + ")I")));
        }
        // if (y <= 255 && y >= 0)
        for (AbstractInsnNode n : p.expect("getCaving.range", m, 1, iload(y), icst(255), op(Opcodes.IF_ICMPGT), iload(y),
                op(Opcodes.IFGE))) {
            MapPatch.belowBottom(m, at(n, 4), world);
            MapPatch.top(m, at(n, 1), world);
        }
        // if (top < 0) return; if (top > 255) top = 255;
        for (AbstractInsnNode n : p.expect("getCaving.top", m, 1, op(Opcodes.IFGE), iload(-1), op(Opcodes.IRETURN),
                iload(-1), icst(255), op(Opcodes.IF_ICMPLE), icst(255), istore(-1))) {
            MapPatch.top(m, at(n, 6), world);
            MapPatch.top(m, at(n, 4), world);
            MapPatch.belowBottom(m, n, world);
        }
        p.sections(m, "getCaving.sections", 1, 2);
        return y;
    }

    // ---------------------------------------------------------------------------------------------
    // Xaero's World Map
    // ---------------------------------------------------------------------------------------------

    static final class CaveStartPatch extends MapPatch {
        CaveStartPatch() {
            super("xaero.map.misc.CaveStartCalculator", "XaeroMapCaveStart");
        }

        @Override
        protected void apply(ClassNode node) {
            caving(this, only(node, "getCaving"));
        }
    }

    /** {@code MapProcessor.updateCaveStart}: the cave start is kept inside the world. */
    static final class ProcessorPatch extends MapPatch {
        ProcessorPatch() {
            super("xaero.map.MapProcessor", "XaeroMapProcessor");
        }

        @Override
        protected void apply(ClassNode node) {
            MethodNode m = only(node, "updateCaveStart");
            // MathHelper.clamp(start, 0, this.world.getHeight() - 1)
            for (AbstractInsnNode n : expect("updateCaveStart.clamp", m, 1, icst(0), aload(0),
                    own(Opcodes.GETFIELD, "world"), invoke("getHeight", "func_72800_K"), icst(1), op(Opcodes.ISUB),
                    invoke("clamp", "func_76125_a"))) {
                FieldInsnNode world = (FieldInsnNode) at(n, 2);
                replace(m, n, Asm.worldInt(list(load(0),
                        new FieldInsnNode(Opcodes.GETFIELD, world.owner, world.name, world.desc)), "minY"));
            }
        }
    }

    /** {@code MapWriter}: the map is drawn from loaded chunks here. */
    static final class WriterPatch extends MapPatch {
        WriterPatch() {
            super("xaero.map.MapWriter", "XaeroMapWriter");
        }

        @Override
        protected void apply(ClassNode node) {
            MethodNode m = only(node, "writeChunk");
            if (m == null) {
                return;
            }
            int world = param(m, WORLD_DESC);
            // int lowH = 0; if (cave) { lowH = start + 1 - depth; if (lowH < 0) lowH = 0; }
            int low = -1;
            for (AbstractInsnNode n : expect("writeChunk.low", m, 1, op(Opcodes.ISUB), istore(-1), iload(-1),
                    op(Opcodes.IFGE), icst(0), istore(-1))) {
                low = var(at(n, 1));
                belowBottom(m, at(n, 3), world);
            }
            for (AbstractInsnNode n : expect("writeChunk.lows", m, 2, icst(0), istore(low))) {
                bottom(m, n, world);
            }

            m = only(node, "loadPixel");
            if (m == null) {
                return;
            }
            world = param(m, WORLD_DESC);
            // lightPos.setY(Math.min(255, h + 1))
            int h = -1;
            for (AbstractInsnNode n : expect("loadPixel.light", m, 1, icst(255), iload(-1), icst(1), op(Opcodes.IADD),
                    invoke("min", "min"))) {
                h = var(at(n, 1));
                top(m, n, world);
            }
            // h = 0 where nothing was found
            for (AbstractInsnNode n : expect("loadPixel.none", m, 1, icst(0), istore(h))) {
                bottom(m, n, world);
            }
            sections(only(node, "getSectionBasedHeight"), "getSectionBasedHeight", 1, 2);
        }
    }

    /** {@code MapBlock}: its two height bytes become shorts, saved with their high bits. */
    static final class BlockPatch extends MapPatch {
        BlockPatch() {
            super("xaero.map.region.MapBlock", "XaeroMapBlock");
        }

        @Override
        protected void apply(ClassNode node) {
            for (String name : new String[] {"signed_height", "signed_topHeight"}) {
                FieldNode f = ModCompatPatches.field(node, name);
                if (!site(name, f != null && f.desc.equals("B"))) {
                    return;
                }
                f.desc = "S";
            }
            int narrowed = 0;
            int masked = 0;
            for (MethodNode m : node.methods) {
                for (AbstractInsnNode i = m.instructions.getFirst(); i != null; i = i.getNext()) {
                    if (!(i instanceof FieldInsnNode) || !((FieldInsnNode) i).name.startsWith("signed_")
                            || !((FieldInsnNode) i).owner.equals(node.name)) {
                        continue;
                    }
                    ((FieldInsnNode) i).desc = "S";
                    if (i.getOpcode() == Opcodes.GETFIELD) {
                        if (icst(255).m(next(i)) && at(i, 2).getOpcode() == Opcodes.IAND) {
                            m.instructions.remove(at(i, 2));
                            m.instructions.remove(next(i));
                            masked++;
                        } else if (m.desc.equals("()B")) {
                            m.instructions.insert(i, insn(Opcodes.I2B));
                        }
                    } else if (i.getPrevious() != null && i.getPrevious().getOpcode() == Opcodes.I2B) {
                        replace(m, i.getPrevious(), list(insn(Opcodes.I2S)));
                        narrowed++;
                    }
                }
            }
            site("heights", masked == 2 && narrowed == 2);

            MethodNode m = only(node, "getParametres");
            for (AbstractInsnNode n : expect("getParametres.height", m, 1, invoke("getHeight", "getHeight"), icst(12),
                    op(Opcodes.ISHL))) {
                m.instructions.remove(at(n, 2));
                replace(m, next(n), list(map("packHeight", "(I)I")));
            }
            for (AbstractInsnNode n : expect("getParametres.topHeight", m, 1, op(Opcodes.IRETURN))) {
                m.instructions.insertBefore(n, list(load(0), get(node, "signed_height", "S"), load(0),
                        get(node, "signed_topHeight", "S"), map("packTopHeight", "(III)I")));
            }
            // What the slopes and the map texture are given: never the "no height" value.
            int effective = 0;
            for (MethodNode e : node.methods) {
                if (e.desc.equals("(Z)I") && (e.name.equals("getEffectiveHeight") || e.name.equals("getEffectiveTopHeight"))) {
                    for (AbstractInsnNode n : find(e, op(Opcodes.IRETURN))) {
                        e.instructions.insertBefore(n, list(map("known", "(I)I")));
                        effective++;
                    }
                }
            }
            site("effective", effective == 2);
        }
    }

    /** {@code MapSaveLoad.loadPixel}: reads them back. */
    static final class SavePatch extends MapPatch {
        SavePatch() {
            super("xaero.map.file.MapSaveLoad", "XaeroMapSave");
        }

        @Override
        protected void apply(ClassNode node) {
            MethodNode m = only(node, "loadPixel");
            int parameters = -1;
            for (AbstractInsnNode n : expect("loadPixel.height", m, 1, iload(-1), icst(12), op(Opcodes.ISHR), icst(255),
                    op(Opcodes.IAND), invoke("setHeight", "setHeight"))) {
                parameters = var(n);
                m.instructions.remove(at(n, 4));
                m.instructions.remove(at(n, 3));
                m.instructions.remove(at(n, 2));
                replace(m, next(n), list(map("unpackHeight", "(I)I")));
            }
            for (AbstractInsnNode n : expect("loadPixel.topHeight", m, 1, invoke("read", "read"),
                    invoke("setTopHeight", "setTopHeight"))) {
                m.instructions.insert(n, list(loadInt(parameters), map("unpackTopHeight", "(II)I")));
            }
        }
    }

    /** {@code RegionTexture}: the heights kept beside a map texture, 9 bits each. */
    static final class TexturePatch extends MapPatch {
        TexturePatch() {
            super("xaero.map.region.texture.RegionTexture", "XaeroMapTexture");
        }

        @Override
        protected void apply(ClassNode node) {
            for (String name : new String[] {"Height", "TopHeight"}) {
                // return value >> 8 == 0 ? -1 : value & 255;
                MethodNode m = only(node, "get" + name);
                for (AbstractInsnNode n : expect("get" + name + ".decode", m, 1, iload(-1), icst(8), op(Opcodes.ISHR),
                        op(Opcodes.IFNE), icst(-1), op(Opcodes.IRETURN), iload(-1), icst(255), op(Opcodes.IAND),
                        op(Opcodes.IRETURN))) {
                    m.instructions.remove(at(n, 8));
                    replace(m, at(n, 7), list(map("decodeHeight", "(I)I")));
                    m.instructions.remove(at(n, 2));
                    m.instructions.remove(at(n, 1));
                }
                // int value = 256 | height & 255;
                m = only(node, "put" + name);
                for (AbstractInsnNode n : expect("put" + name + ".encode", m, 1, icst(256), iload(-1), icst(255),
                        op(Opcodes.IAND), op(Opcodes.IOR))) {
                    m.instructions.remove(at(n, 4));
                    m.instructions.remove(at(n, 3));
                    replace(m, at(n, 2), list(map("encodeHeight", "(I)I")));
                    m.instructions.remove(n);
                }
            }
        }
    }

    /** {@code MapTileChunk.readCacheData}: caches of old versions hold a height as a byte, y 128-255 as negative. */
    static final class OldCachePatch extends MapPatch {
        OldCachePatch() {
            super("xaero.map.region.MapTileChunk", "XaeroMapOldCache");
        }

        @Override
        protected void apply(ClassNode node) {
            MethodNode m = only(node, "readCacheData");
            for (AbstractInsnNode n : expect("readCacheData.heights", m, 2, op(Opcodes.BALOAD),
                    invoke("putHeight", "putHeight"))) {
                m.instructions.insert(n, list(new org.objectweb.asm.tree.IntInsnNode(Opcodes.SIPUSH, 255), insn(Opcodes.IAND)));
            }
        }
    }

    /** {@code WorldDataReader.buildTile}: the map is drawn from a singleplayer world's saved chunks here. */
    static final class SavedChunkPatch extends MapPatch {
        SavedChunkPatch() {
            super("xaero.map.file.worldsave.WorldDataReader", "XaeroMapSavedChunks");
        }

        @Override
        protected void apply(ClassNode node) {
            MethodNode m = only(node, "buildTile");
            int sections = -1;
            for (AbstractInsnNode n : expect("buildTile.sections", m, 1, ldc("Sections"), icst(10),
                    invoke("getTagList", "func_150295_c"), op(Opcodes.ASTORE))) {
                sections = var(at(n, 3));
                replace(m, at(n, 2), list(map("savedSections", "(Lnet/minecraft/nbt/NBTTagCompound;Ljava/lang/String;I)"
                        + LIST_DESC)));
            }
            if (sections < 0) {
                return;
            }
            int top = -1;
            for (AbstractInsnNode n : expect("buildTile.topField", m, 1, own(Opcodes.GETFIELD, "topH"), op(Opcodes.ASTORE))) {
                top = var(next(n));
            }
            for (AbstractInsnNode n : expect("buildTile.top", m, 1, aload(top), iload(-1), icst(0), op(Opcodes.IASTORE))) {
                savedBottom(m, at(n, 2), sections);
            }
            // (fullCave ? 255 : caveStart) >> 4 << 4
            List<AbstractInsnNode> fullCave = find(m, icst(255), op(Opcodes.GOTO));
            // Before 1.37 it was the world's own height.
            if (!fullCave.isEmpty()) {
                site("buildTile.fullCave", fullCave.size() == 1);
                replace(m, fullCave.get(0), list(load(sections), map("savedTop", "(" + LIST_DESC + ")I")));
            }
            int low = -1;
            for (AbstractInsnNode n : expect("buildTile.low", m, 1, op(Opcodes.ISUB), istore(-1), iload(-1),
                    op(Opcodes.IFGE), icst(0), istore(-1))) {
                low = var(at(n, 1));
                compareWith(m, at(n, 3), list(load(sections), map("savedBottom", "(" + LIST_DESC + ")I")));
            }
            for (AbstractInsnNode n : expect("buildTile.lows", m, 2, icst(0), istore(low))) {
                savedBottom(m, n, sections);
            }
            // !ignoreHeightmaps && heightMapValue > 0
            for (AbstractInsnNode n : expect("buildTile.heightMap", m, 1, iload(-1), op(Opcodes.IFGT), iload(-1), istore(-1),
                    op(Opcodes.GOTO), iload(-1), icst(3), op(Opcodes.IADD))) {
                compareWith(m, next(n), list(load(sections), map("savedBottom", "(" + LIST_DESC + ")I")));
            }
            // h = 0; stateId = 0; state = air, where nothing was found
            for (AbstractInsnNode n : expect("buildTile.none", m, 1, icst(0), istore(-1), icst(0), istore(-1),
                    op(Opcodes.GETSTATIC))) {
                savedBottom(m, n, sections);
            }
        }

        private static void savedBottom(MethodNode m, AbstractInsnNode n, int sections) {
            replace(m, n, list(load(sections), map("savedBottom", "(" + LIST_DESC + ")I")));
        }
    }

    /** {@code GuiCaveModeOptions.createSlider}: the cave start slider (a plain 0-255 option before 1.39). */
    static final class SliderPatch extends MapPatch {
        SliderPatch() {
            super("xaero.map.gui.GuiCaveModeOptions", "XaeroMapCaveSlider");
        }

        @Override
        protected void apply(ClassNode node) {
            MethodNode m = only(node, "createSlider");
            if (m == null || find(m, icst(255)).isEmpty()) {
                return;
            }
            for (AbstractInsnNode n : expect("createSlider.range", m, 1, icst(0), istore(-1), icst(255), istore(-1))) {
                replace(m, at(n, 2), list(mapClient("top", "()I")));
                replace(m, n, list(mapClient("bottom", "()I")));
            }
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Xaero's Minimap
    // ---------------------------------------------------------------------------------------------

    /** {@code MinimapTile}: its height bytes become shorts. */
    static final class MinimapTilePatch extends MapPatch {
        MinimapTilePatch() {
            super("xaero.common.minimap.region.MinimapTile", "XaeroMinimapTile");
        }

        @Override
        protected void apply(ClassNode node) {
            FieldNode f = ModCompatPatches.field(node, "heights");
            if (!site("heights", f != null && f.desc.equals("[[B"))) {
                return;
            }
            f.desc = "[[S";
            int made = 0;
            int read = 0;
            int written = 0;
            for (MethodNode m : node.methods) {
                for (AbstractInsnNode i = m.instructions.getFirst(); i != null; i = i.getNext()) {
                    if (!(i instanceof FieldInsnNode) || !((FieldInsnNode) i).name.equals("heights")
                            || !((FieldInsnNode) i).owner.equals(node.name)) {
                        continue;
                    }
                    ((FieldInsnNode) i).desc = "[[S";
                    if (i.getOpcode() == Opcodes.PUTFIELD) {
                        if (i.getPrevious() instanceof MultiANewArrayInsnNode) {
                            ((MultiANewArrayInsnNode) i.getPrevious()).desc = "[[S";
                            made++;
                        }
                        continue;
                    }
                    AbstractInsnNode access = at(i, 4);
                    if (access != null && access.getOpcode() == Opcodes.BALOAD && at(access, 2).getOpcode() == Opcodes.IAND) {
                        m.instructions.remove(at(access, 2));
                        m.instructions.remove(next(access));
                        replace(m, access, list(insn(Opcodes.SALOAD)));
                        read++;
                    } else if (at(i, 5) != null && at(i, 5).getOpcode() == Opcodes.I2B
                            && at(i, 6).getOpcode() == Opcodes.BASTORE) {
                        replace(m, at(i, 6), list(insn(Opcodes.SASTORE)));
                        replace(m, at(i, 5), list(insn(Opcodes.I2S)));
                        written++;
                    }
                }
            }
            site("heights.use", made == 1 && read == 1 && written == 1);
        }
    }

    static final class MinimapWriterPatch extends MapPatch {
        MinimapWriterPatch() {
            super("xaero.common.minimap.write.MinimapWriter", "XaeroMinimapWriter");
        }

        @Override
        protected void apply(ClassNode node) {
            MethodNode m = only(node, "getCaving");
            int y = caving(this, m);
            // int defaultCaveStart = y + 3;
            for (AbstractInsnNode n : expect("getCaving.default", m, 1, iload(y), icst(3), op(Opcodes.IADD), istore(-1))) {
                m.instructions.insert(at(n, 2), list(map("caveStart", "(I)I")));
            }
            // potentialResult = Math.min(i, defaultCaveStart);
            for (AbstractInsnNode n : expect("getCaving.result", m, 1, invoke("min", "min"), istore(-1))) {
                m.instructions.insert(n, list(map("caveStart", "(I)I")));
            }

            m = only(node, "loadBlockColor");
            if (m == null) {
                return;
            }
            int world = param(m, WORLD_DESC);
            // int bottom = caving != -1 ? highY + 1 - caveDepth : 0; int lowY = bottom; if (lowY < 0) lowY = 0;
            for (AbstractInsnNode n : expect("loadBlockColor.low", m, 1, op(Opcodes.ISUB), op(Opcodes.GOTO), icst(0),
                    istore(-1), iload(-1), istore(-1), iload(-1), op(Opcodes.IFGE), icst(0), istore(-1))) {
                bottom(m, at(n, 8), world);
                belowBottom(m, at(n, 7), world);
                bottom(m, at(n, 2), world);
            }
            // this.blockY = 0;
            for (AbstractInsnNode n : expect("loadBlockColor.blockY", m, 1, icst(0), own(Opcodes.PUTFIELD, "blockY"))) {
                bottom(m, n, world);
            }

            m = only(node, "findBlock");
            if (m == null) {
                return;
            }
            world = param(m, WORLD_DESC);
            for (AbstractInsnNode n : expect("findBlock.light", m, 1, icst(255), aload(0), own(Opcodes.GETFIELD, "blockY"),
                    icst(1), op(Opcodes.IADD), invoke("min", "min"))) {
                top(m, n, world);
            }
            for (AbstractInsnNode n : expect("findBlock.code", m, 1, own(Opcodes.GETFIELD, "blockY"), op(Opcodes.I2L),
                    icst(21), op(Opcodes.LSHL))) {
                m.instructions.remove(at(n, 3));
                replace(m, at(n, 2), list(map("codeHeight", "(J)J")));
            }
            sections(only(node, "getSectionBasedHeight"), "getSectionBasedHeight", 1, 2);
        }
    }
}
