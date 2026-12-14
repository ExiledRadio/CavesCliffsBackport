package com.exiledradio.cavesandcliffsbackport.height.asm;

import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;

import static com.exiledradio.cavesandcliffsbackport.height.asm.Asm.*;
import static com.exiledradio.cavesandcliffsbackport.height.asm.ModCompatPatches.own;

/**
 * MapWriter 2.8.17 and 2.8.18: its copies of chunks hold 16 sections, its drawing stops at y 0, and the height it shades
 * by is the alpha byte of the map picture (see {@code client.MapClientHooks}).
 */
final class MapWriterPatches {

    private static final String REGION = "mapwriter.region.";

    private MapWriterPatches() {
    }

    static final class RenderPatch extends MapPatch {
        RenderPatch() {
            super(REGION + "ChunkRender", "MapWriterRender");
        }

        @Override
        protected void apply(ClassNode node) {
            MethodNode m = only(node, "getColumnColour");
            for (AbstractInsnNode n : expect("getColumnColour.bottom", m, 1, iload(3), op(Opcodes.IFLE))) {
                compareWith(m, next(n), list(mapClient("bottom", "()I")));
            }
            for (AbstractInsnNode n : expect("getColumnColour.height", m, 1, iload(3), icst(255), op(Opcodes.IAND))) {
                m.instructions.remove(at(n, 2));
                replace(m, next(n), list(mapClient("packY", "(I)I")));
            }
            m = only(node, "getHeightShading");
            for (AbstractInsnNode n : expect("getHeightShading", m, 2, iload(0), iload(-1), op(Opcodes.ISUB))) {
                replace(m, at(n, 2), list(mapClient("difference", "(II)I")));
            }
            m = only(node, "renderUnderground");
            for (AbstractInsnNode n : expect("renderUnderground.start", m, 1, icst(0), iload(-1), invoke("max", "max"),
                    icst(255), invoke("min", "min"))) {
                replace(m, at(n, 3), list(mapClient("top", "()I")));
                replace(m, n, list(mapClient("bottom", "()I")));
            }
        }
    }

    static final class UndergroundPatch extends MapPatch {
        UndergroundPatch() {
            super("mapwriter.map.UndergroundTexture", "MapWriterUnderground");
        }

        @Override
        protected void apply(ClassNode node) {
            MethodNode m = only(node, "renderToTexture");
            for (AbstractInsnNode n : expect("renderToTexture.height", m, 1, icst(24), op(Opcodes.ISHR), icst(255),
                    op(Opcodes.IAND))) {
                m.instructions.insert(at(n, 3), list(loadInt(1), mapClient("near", "(II)I")));
            }
        }
    }

    /** {@code MwChunk}: a chunk's copy, and the chunks MapWriter saves of its own. */
    static final class ChunkCopyPatch extends MapPatch {
        ChunkCopyPatch() {
            super(REGION + "MwChunk", "MapWriterChunk");
        }

        @Override
        protected void apply(ClassNode node) {
            MethodNode m = only(node, "getBlockState");
            for (AbstractInsnNode n : expect("getBlockState.slot", m, 1, iload(-1), icst(4), op(Opcodes.ISHR), icst(15),
                    op(Opcodes.IAND))) {
                m.instructions.remove(at(n, 4));
                m.instructions.remove(at(n, 3));
                m.instructions.remove(at(n, 2));
                replace(m, next(n), list(load(0), get(node, "dataArray", SECTIONS_DESC),
                        map("copySlot", "(I" + SECTIONS_DESC + ")I")));
            }
            m = only(node, "<init>");
            int data = param(m, SECTIONS_DESC);
            for (AbstractInsnNode n : expect("top", m, 1, own(Opcodes.PUTFIELD, "maxY"))) {
                m.instructions.insertBefore(n, list(load(data), map("copyTop", "(I" + SECTIONS_DESC + ")I")));
            }
            m = only(node, "read");
            // Its own files: sections -4 to 19 fit an array of 24 whatever world the player is in by now.
            for (AbstractInsnNode n : expect("read.sections", m, 2, icst(16), op(Opcodes.ANEWARRAY))) {
                replace(m, n, list(new org.objectweb.asm.tree.IntInsnNode(Opcodes.BIPUSH, 24)));
            }
            for (AbstractInsnNode n : expect("read.slot", m, 1, aload(-1), iload(-1), aload(-1), op(Opcodes.AASTORE))) {
                m.instructions.insert(next(n), map("copySlot", "(I)I"));
            }
        }
    }
}
