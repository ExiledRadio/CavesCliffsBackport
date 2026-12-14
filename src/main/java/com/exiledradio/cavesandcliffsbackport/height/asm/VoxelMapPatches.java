package com.exiledradio.cavesandcliffsbackport.height.asm;

import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;

import static com.exiledradio.cavesandcliffsbackport.height.asm.Asm.*;
import static com.exiledradio.cavesandcliffsbackport.height.asm.ModCompatPatches.own;

/**
 * VoxelMap 1.9.27 to 1.17.1. 1.9 takes the world to be 256 high and keeps the world map's heights in a byte; 1.17 asks
 * the world, but still looks no deeper than y 0.
 */
final class VoxelMapPatches {

    private static final String MOD = "com.mamiyaotaru.voxelmap.";

    private VoxelMapPatches() {
    }

    /** {@code Map}: the minimap. */
    static final class MinimapPatch extends MapPatch {
        MinimapPatch() {
            super(MOD + "Map", "VoxelMapMinimap");
        }

        @Override
        protected void apply(ClassNode node) {
            int clamps = 0;
            for (MethodNode m : node.methods) {
                // 1.9: the field worldHeight, always 256.
                for (AbstractInsnNode n : find(m, aload(0), own(Opcodes.GETFIELD, "worldHeight"))) {
                    m.instructions.remove(at(n, 1));
                    replace(m, n, list(mapClient("top", "()I"), insn(Opcodes.ICONST_1), insn(Opcodes.IADD)));
                }
                for (AbstractInsnNode n : find(m, op(Opcodes.ISUB), invoke("min", "min"), icst(0), invoke("max", "max"))) {
                    replace(m, at(n, 2), list(mapClient("bottom", "()I")));
                    clamps++;
                }
            }
            site("clamps", clamps == 3);

            boolean old = false;
            for (MethodNode m : node.methods) {
                if (m.name.equals("getNetherHeight")) {
                    walk(m, "getNetherHeight");
                }
                old |= m.name.equals("getSeafloorHeight") && m.desc.endsWith("[I");
            }
            MethodNode m = only(node, "getBlockHeight");
            walk(m, "getBlockHeight");
            m = only(node, "getSeafloorHeight");
            for (AbstractInsnNode n : expect("getSeafloorHeight.bottom", m, 1, iload(-1), icst(1), op(Opcodes.IF_ICMPLE))) {
                replace(m, at(n, 1), list(mapClient("bottom", "()I"), insn(Opcodes.ICONST_1), insn(Opcodes.IADD)));
            }
            m = only(node, "getPixelColor");
            if (old) {
                // seafloorHeight > 0 (twice) and underwaterTransparentHeight > 0: was one found?
                for (AbstractInsnNode n : expect("getPixelColor.underwater", m, 3, iload(-1), op(Opcodes.IFLE))) {
                    m.instructions.insert(n, mapClient("seen", "(I)I"));
                }
                // A floor at y -2 is "height" -1, which means solid rock.
                m = only(node, "getBlockHeight");
                for (AbstractInsnNode n : expect("getBlockHeight.floor", m, 1, icst(1), op(Opcodes.IADD), op(Opcodes.IRETURN))) {
                    m.instructions.insertBefore(at(n, 2), map("known", "(I)I"));
                }
            } else {
                walk(m, "getPixelColor");
                for (AbstractInsnNode n : expect("getPixelColor.seafloor", m, 1, iload(-1), icst(1), op(Opcodes.IF_ICMPLE))) {
                    replace(m, at(n, 1), list(mapClient("bottom", "()I"), insn(Opcodes.ICONST_1), insn(Opcodes.IADD)));
                }
            }
        }

        /** A walk down: {@code while (y > 0)}. */
        private void walk(MethodNode m, String id) {
            for (AbstractInsnNode n : expect(id + ".bottom", m, 1, iload(-1), op(Opcodes.IFLE))) {
                compareWith(m, next(n), list(mapClient("bottom", "()I")));
            }
        }
    }

    /** {@code PersistentMap}: the world map's columns, read and drawn. */
    static final class WorldMapPatch extends MapPatch {
        WorldMapPatch() {
            super(MOD + "persistent.PersistentMap", "VoxelMapWorldMap");
        }

        @Override
        protected void apply(ClassNode node) {
            boolean old = false;
            for (MethodNode m : node.methods) {
                old |= m.name.equals("getSeafloorHeight");
            }
            int clamps = 0;
            for (MethodNode m : node.methods) {
                for (AbstractInsnNode n : find(m, icst(255), invoke("min", "min"), icst(0), invoke("max", "max"))) {
                    replace(m, at(n, 2), list(mapClient("bottom", "()I")));
                    replace(m, n, list(mapClient("top", "()I")));
                    clamps++;
                }
            }
            site("getLight.clamp", clamps == 1);
            if (old) {
                // The shading compares two heights of which either may be a byte.
                MethodNode m = only(node, "applyHeight");
                for (AbstractInsnNode n : expect("applyHeight.slope", m, 2, iload(-1), iload(-1), op(Opcodes.ISUB), op(Opcodes.ISTORE))) {
                    replace(m, at(n, 2), list(mapClient("difference", "(II)I")));
                }
                return;
            }
            for (MethodNode m : node.methods) {
                if (m.name.equals("getPixelColor") && (m.access & Opcodes.ACC_PRIVATE) != 0) {
                    for (AbstractInsnNode n : expect("getPixelColor.solid", m, 1, iload(-1), icst(255), op(Opcodes.IF_ICMPNE))) {
                        replace(m, next(n), list(mapClient("solidHeight", "()I")));
                    }
                }
            }
        }
    }

    /** {@code CompressibleMapData} of 1.9: its one-byte heights (1.17 keeps two bytes). */
    static final class MapDataPatch extends MapPatch {
        MapDataPatch() {
            super(MOD + "persistent.CompressibleMapData", "VoxelMapData");
        }

        @Override
        protected void apply(ClassNode node) {
            for (MethodNode m : node.methods) {
                if (m.name.equals("setHeight") || m.name.equals("setTransparentHeight") || m.name.equals("setFoliageHeight")
                        || m.name.equals("setOceanFloorHeight")) {
                    for (AbstractInsnNode n : find(m, iload(3), op(Opcodes.I2B))) {
                        m.instructions.insert(n, mapClient("packSolidY", "(I)I"));
                    }
                }
            }
        }
    }

    /** {@code CachedRegion.getHeightAt} of 1.9: the y of a waypoint set on the world map. */
    static final class RegionPatch extends MapPatch {
        RegionPatch() {
            super(MOD + "persistent.CachedRegion", "VoxelMapRegion");
        }

        @Override
        protected void apply(ClassNode node) {
            MethodNode m = only(node, "getHeightAt");
            for (AbstractInsnNode n : expect("getHeightAt", m, 1, iload(-1), op(Opcodes.IRETURN))) {
                m.instructions.insert(n, list(loadInt(1), loadInt(2), mapClient("surfaceAt", "(III)I")));
            }
        }
    }

    /** {@code LevelChunkColumnSource} of 1.17: the columns its cave view and 3D map are made of. */
    static final class ColumnsPatch extends MapPatch {
        ColumnsPatch() {
            super(MOD + "persistent.columns.LevelChunkColumnSource", "VoxelMapColumns");
        }

        @Override
        protected void apply(ClassNode node) {
            end(node, "minY", 0, "minY");
            end(node, "maxY", 255, "topY");
        }

        private void end(ClassNode node, String name, int value, String heights) {
            MethodNode m = only(node, name);
            for (AbstractInsnNode n : expect(name + ".end", m, 1, icst(value), op(Opcodes.IRETURN))) {
                replace(m, n, Asm.worldInt(list(load(0), get(node, "level", WORLD_DESC)), heights));
            }
        }
    }

    /** {@code GuiPersistentMap} of 1.17: the cave view's slider and keys, and the way to a waypoint below y 0. */
    static final class ScreenPatch extends MapPatch {
        ScreenPatch() {
            super(MOD + "persistent.GuiPersistentMap", "VoxelMapScreen");
        }

        @Override
        protected void apply(ClassNode node) {
            if (method(node) == null) {
                return;
            }
            int sliders = 0;
            int keys = 0;
            int waypoints = 0;
            for (MethodNode m : node.methods) {
                // final int minY = 0; final int maxY = ...getHeight() - 1;
                for (AbstractInsnNode n : find(m, icst(0), op(Opcodes.ISTORE), aload(0), op(Opcodes.GETFIELD),
                        op(Opcodes.GETFIELD), invoke("getHeight", "func_72800_K"), icst(1), op(Opcodes.ISUB), op(Opcodes.ISTORE))) {
                    replace(m, n, list(mapClient("bottom", "()I")));
                    sliders++;
                }
                for (AbstractInsnNode n : find(m, icst(0), aload(0), op(Opcodes.GETFIELD), op(Opcodes.GETFIELD),
                        invoke("getHeight", "func_72800_K"), icst(1), op(Opcodes.ISUB), invoke("clamp", "func_76125_a"))) {
                    replace(m, n, list(mapClient("bottom", "()I")));
                    keys++;
                }
                for (AbstractInsnNode n : find(m, invoke("getY", "getY"), op(Opcodes.IFLE))) {
                    compareWith(m, next(n), list(mapClient("bottom", "()I")));
                    waypoints++;
                }
            }
            site("caveSlider", sliders == 1);
            site("caveKeys", keys == 1);
            site("waypointTeleport", waypoints == 1);
        }

        /** 1.9's screen has no cave view. */
        private static MethodNode method(ClassNode node) {
            for (MethodNode m : node.methods) {
                if (m.name.equals("setCaveY")) {
                    return m;
                }
            }
            return null;
        }
    }

    /** {@code CommandUtils.teleport} of 1.17: to a waypoint by name; one below y 0 went to the top of the world. */
    static final class TeleportPatch extends MapPatch {
        TeleportPatch() {
            super(MOD + "util.CommandUtils", "VoxelMapTeleport");
        }

        @Override
        protected void apply(ClassNode node) {
            for (MethodNode m : node.methods) {
                if (m.name.equals("teleport")) {
                    for (AbstractInsnNode n : find(m, invoke("getY", "getY"), op(Opcodes.IFLE))) {
                        compareWith(m, next(n), list(mapClient("bottom", "()I")));
                    }
                }
            }
        }
    }
}
