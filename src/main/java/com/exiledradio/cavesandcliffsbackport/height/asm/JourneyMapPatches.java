package com.exiledradio.cavesandcliffsbackport.height.asm;

import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

import java.util.List;

import static com.exiledradio.cavesandcliffsbackport.height.asm.Asm.*;
import static com.exiledradio.cavesandcliffsbackport.height.asm.ModCompatPatches.ldc;
import static com.exiledradio.cavesandcliffsbackport.height.asm.ModCompatPatches.own;

/**
 * JourneyMap 5.5.2 to 5.7.1p3: its renderers stop at y 0, its cave layers are 0 to 15, and its waypoints are kept at
 * y 0-255. The renderers ask the chunk they draw for its world; the screens ask for the player's.
 * JourneyMap 6 reads the world's height itself and needs far less (the last three classes here).
 */
final class JourneyMapPatches {

    private static final String CHUNK = "journeymap/client/model/ChunkMD";
    private static final String CHUNK_PARAM = "L" + CHUNK + ";";
    private static final String HEIGHT_DESC = "(" + CHUNK_PARAM
            + "ILjava/lang/Integer;ILjava/lang/Integer;Ljava/lang/Integer;)Ljava/lang/Integer;";
    private static final String RENDER = "journeymap.client.cartography.render.";

    private JourneyMapPatches() {
    }

    /** {@code chunkMd.getWorld()}, or {@code this.getWorld()} of another class that has it. */
    private static InsnList world(int var, String owner) {
        return list(MapPatch.load(var), new MethodInsnNode(Opcodes.INVOKEVIRTUAL, owner, "getWorld", "()" + WORLD_DESC, false));
    }

    /**
     * If the class is JourneyMap 5's. JourneyMap 6 kept several names but moved {@code ChunkMD}, {@code MapState} and
     * {@code Waypoint}; its classes of those names need none of these patches.
     */
    private static boolean five(ClassNode node) {
        for (MethodNode m : node.methods) {
            if (named(m.desc)) {
                return true;
            }
            for (AbstractInsnNode n = m.instructions.getFirst(); n != null; n = n.getNext()) {
                if (n instanceof MethodInsnNode && (named(((MethodInsnNode) n).owner + ";") || named(((MethodInsnNode) n).desc))) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean named(String desc) {
        return desc.contains(CHUNK_PARAM.substring(1)) || desc.contains("journeymap/client/model/MapState;")
                || desc.contains("journeymap/client/model/Waypoint;");
    }

    private abstract static class RendererPatch extends MapPatch {
        RendererPatch(String name) {
            super(RENDER + name, "JourneyMap" + name);
        }

        /** The first {@code fixed} of the method's {@code count} calls of {@code Math.max(0, y)}: not below the bottom. */
        final void floors(MethodNode m, String id, int fixed, int count) {
            List<AbstractInsnNode> all = expect(id + ".floor", m, count, invoke("max", "max"));
            for (int i = 0; i < fixed && i < all.size(); i++) {
                InsnList in = world(param(m, CHUNK_PARAM), CHUNK);
                in.add(map("floor", "(II" + WORLD_DESC + ")I"));
                replace(m, all.get(i), in);
            }
        }

        /** {@code y <compare> 0} for a y loaded by {@code load}: against the world's bottom. */
        final void compares(MethodNode m, String id, int count, P load, int jump) {
            for (AbstractInsnNode n : expect(id, m, count, load, op(jump))) {
                InsnList in = Asm.worldInt(world(param(m, CHUNK_PARAM), CHUNK), "minY");
                JumpInsnNode j = (JumpInsnNode) next(n);
                if (jump == Opcodes.IFEQ || jump == Opcodes.IFNE) {
                    m.instructions.insertBefore(j, in);
                    j.setOpcode(jump == Opcodes.IFEQ ? Opcodes.IF_ICMPEQ : Opcodes.IF_ICMPNE);
                } else {
                    compareWith(m, j, in);
                }
            }
        }

        static P intValue() {
            return invoke("intValue", "intValue");
        }

        final MethodNode blockHeight(ClassNode node) {
            return method(node, "getBlockHeight", "getBlockHeight", HEIGHT_DESC);
        }
    }

    static final class BasePatch extends RendererPatch {
        BasePatch() {
            super("BaseRenderer");
        }

        @Override
        protected void apply(ClassNode node) {
            if (!five(node)) {
                return;
            }
            MethodNode m = only(node, "calculateSlope");
            compares(m, "calculateSlope.bottom", 1, iload(-1), Opcodes.IFGT);
            // slopeSum += y * 1.0F / offsetHeight
            for (AbstractInsnNode n : expect("calculateSlope.ratio", m, 1, op(Opcodes.I2F), op(Opcodes.FCONST_1),
                    op(Opcodes.FMUL), op(Opcodes.FLOAD), op(Opcodes.FDIV))) {
                InsnList in = world(param(m, CHUNK_PARAM), CHUNK);
                in.add(map("slope", "(FF" + WORLD_DESC + ")F"));
                replace(m, at(n, 4), in);
            }
            // Math.max(vSlice << 4, 0)
            m = only(node, "getVSliceBounds");
            for (AbstractInsnNode n : expect("getVSliceBounds.bottom", m, 1, icst(4), op(Opcodes.ISHL), icst(0),
                    invoke("max", "max"))) {
                replace(m, at(n, 2), Asm.worldInt(world(param(m, CHUNK_PARAM), CHUNK), "minY"));
            }
        }
    }

    static final class CavePatch extends RendererPatch {
        CavePatch() {
            super("CaveRenderer");
        }

        @Override
        protected void apply(ClassNode node) {
            if (!five(node)) {
                return;
            }
            MethodNode m = only(node, "mask");
            // The second one is a distance.
            floors(m, "mask", 1, 2);
            compares(m, "mask.void", 2, iload(-1), Opcodes.IFLE);
            compares(only(node, "renderUnderground"), "renderUnderground.void", 1, iload(-1), Opcodes.IFGE);
            compares(only(node, "buildStrata"), "buildStrata.bottom", 1, iload(-1), Opcodes.IFLT);
            m = blockHeight(node);
            compares(m, "getBlockHeight.bottom", 2, intValue(), Opcodes.IFLE);
            floors(m, "getBlockHeight", 1, 1);
        }
    }

    static final class NetherPatch extends RendererPatch {
        NetherPatch() {
            super("NetherRenderer");
        }

        @Override
        protected void apply(ClassNode node) {
            if (!five(node)) {
                return;
            }
            MethodNode m = blockHeight(node);
            compares(m, "getBlockHeight.bottom", 1, iload(-1), Opcodes.IFLE);
            floors(m, "getBlockHeight", 1, 1);
        }
    }

    static final class SurfacePatch extends RendererPatch {
        SurfacePatch() {
            super("SurfaceRenderer");
        }

        @Override
        protected void apply(ClassNode node) {
            if (!five(node)) {
                return;
            }
            MethodNode m = only(node, "renderSurface");
            floors(m, "renderSurface", 2, 2);
            // upperY != 0 && lowerY != 0
            for (AbstractInsnNode n : expect("renderSurface.void", m, 1, iload(-1), op(Opcodes.IFEQ), iload(-1),
                    op(Opcodes.IFNE))) {
                JumpInsnNode upper = (JumpInsnNode) at(n, 1);
                JumpInsnNode lower = (JumpInsnNode) at(n, 3);
                int chunk = param(m, CHUNK_PARAM);
                m.instructions.insertBefore(upper, Asm.worldInt(world(chunk, CHUNK), "minY"));
                upper.setOpcode(Opcodes.IF_ICMPEQ);
                m.instructions.insertBefore(lower, Asm.worldInt(world(chunk, CHUNK), "minY"));
                lower.setOpcode(Opcodes.IF_ICMPNE);
            }
            m = blockHeight(node);
            floors(m, "getBlockHeight", 2, 2);
            // if (y == 0) return 0;
            for (AbstractInsnNode n : expect("getBlockHeight.void", m, 1, intValue(), op(Opcodes.IFNE), icst(0),
                    invoke("valueOf", "valueOf"), op(Opcodes.ARETURN))) {
                replace(m, at(n, 2), Asm.worldInt(world(param(m, CHUNK_PARAM), CHUNK), "minY"));
            }
            compares(m, "getBlockHeight.bottom", 1, intValue(), Opcodes.IFNE);
            compares(m, "getBlockHeight.walk", 1, intValue(), Opcodes.IFLE);
        }
    }

    static final class TopoPatch extends RendererPatch {
        TopoPatch() {
            super("TopoRenderer");
        }

        @Override
        protected void apply(ClassNode node) {
            if (!five(node)) {
                return;
            }
            floors(only(node, "renderSurface"), "renderSurface", 1, 1);
            MethodNode m = blockHeight(node);
            floors(m, "getBlockHeight", 2, 2);
            compares(m, "getBlockHeight.walk", 1, intValue(), Opcodes.IFLE);
        }
    }

    /** {@code ChunkMD.ceiling}: what "underground" is measured from. */
    static final class ChunkPatch extends MapPatch {
        ChunkPatch() {
            super("journeymap.client.model.ChunkMD", "JourneyMapChunk");
        }

        @Override
        protected void apply(ClassNode node) {
            MethodNode m = only(node, "ceiling");
            for (AbstractInsnNode n : expect("ceiling.bottom", m, 1, iload(-1), op(Opcodes.IFLT))) {
                compareWith(m, next(n), Asm.worldInt(world(0, CHUNK), "minY"));
            }
            for (AbstractInsnNode n : expect("ceiling.floor", m, 1, icst(0), iload(-1), invoke("max", "max"))) {
                replace(m, n, Asm.worldInt(world(0, CHUNK), "minY"));
            }
        }
    }

    /** {@code BlockMD.getBlockMD}: every block below y 0 was "void". */
    static final class BlockPatch extends MapPatch {
        BlockPatch() {
            super("journeymap.client.model.BlockMD", "JourneyMapBlock");
        }

        @Override
        protected void apply(ClassNode node) {
            MethodNode m = method(node, "getBlockMD", "getBlockMD",
                    "(" + CHUNK_PARAM + "Lnet/minecraft/util/math/BlockPos;)Ljourneymap/client/model/BlockMD;");
            for (AbstractInsnNode n : expect("getBlockMD.void", m, 1, getY(), op(Opcodes.IFLT))) {
                compareWith(m, next(n), list(mapClient("bottom", "()I")));
            }
        }
    }

    static final class AccessPatch extends MapPatch {
        AccessPatch() {
            super("journeymap.client.world.JmBlockAccess", "JourneyMapAccess");
        }

        @Override
        protected void apply(ClassNode node) {
            MethodNode m = only(node, "isValid");
            for (AbstractInsnNode n : expect("isValid.y", m, 1, getY(), op(Opcodes.IFLT), aload(1), getY(), icst(256),
                    op(Opcodes.IF_ICMPGE))) {
                replace(m, at(n, 4), list(mapClient("top", "()I"), insn(Opcodes.ICONST_1), insn(Opcodes.IADD)));
                compareWith(m, at(n, 1), list(mapClient("bottom", "()I")));
            }
        }
    }

    /** {@code PlayerData.playerIsUnderground}: below y 0 was always underground. */
    static final class PlayerPatch extends MapPatch {
        PlayerPatch() {
            super("journeymap.client.data.PlayerData", "JourneyMapPlayer");
        }

        @Override
        protected void apply(ClassNode node) {
            MethodNode m = only(node, "playerIsUnderground");
            for (AbstractInsnNode n : expect("playerIsUnderground.bottom", m, 1, iload(-1), op(Opcodes.IFGE), icst(1),
                    op(Opcodes.IRETURN))) {
                compareWith(m, next(n), list(mapClient("bottom", "()I")));
            }
        }
    }

    /** {@code MapState.refresh}: the cave layer slider's range follows the world. */
    static final class StatePatch extends MapPatch {
        StatePatch() {
            super("journeymap.client.model.MapState", "JourneyMapLayers");
        }

        @Override
        protected void apply(ClassNode node) {
            MethodNode m = only(node, "refresh");
            // if (world != null && world.getActualHeight() != 256 && this.lastSlice.getMaxValue() != 15) { a new field from 0 }
            for (AbstractInsnNode n : expect("refresh.layers", m, 1, aload(-1), op(Opcodes.IFNULL), aload(-1),
                    invoke("getActualHeight", "func_72940_L"), icst(256), op(Opcodes.IF_ICMPEQ), aload(0),
                    own(Opcodes.GETFIELD, "lastSlice"), invoke("getMaxValue", "getMaxValue"), icst(15),
                    op(Opcodes.IF_ICMPEQ))) {
                FieldInsnNode slice = (FieldInsnNode) at(n, 7);
                String field = slice.desc.substring(1, slice.desc.length() - 1);
                replace(m, at(n, 9), list(mapClient("topLayer", "()I")));
                m.instructions.insertBefore(n, list(load(0),
                        new FieldInsnNode(Opcodes.GETFIELD, slice.owner, slice.name, slice.desc),
                        mapClient("bottomLayer", "()I"), mapClient("topLayer", "()I"),
                        new MethodInsnNode(Opcodes.INVOKEVIRTUAL, field, "range", "(II)" + slice.desc, false),
                        insn(Opcodes.POP)));
            }
        }
    }

    /** {@code Fullscreen}: the layer slider's "from y, to y". */
    static final class FullscreenPatch extends MapPatch {
        FullscreenPatch() {
            super("journeymap.client.ui.fullscreen.Fullscreen", "JourneyMapFullscreen");
        }

        @Override
        protected void apply(ClassNode node) {
            if (!five(node)) {
                return;
            }
            int found = 0;
            for (MethodNode m : node.methods) {
                for (AbstractInsnNode n : find(m, icst(4), op(Opcodes.ISHL), icst(0), invoke("max", "max"))) {
                    replace(m, at(n, 2), list(mapClient("bottom", "()I")));
                    found++;
                }
            }
            site("layerTooltip", found == 1);
        }
    }

    /** {@code WaypointLayer.onMouseMove}: the column a waypoint is picked from on the full-screen map. */
    static final class WaypointLayerPatch extends MapPatch {
        WaypointLayerPatch() {
            super("journeymap.client.ui.fullscreen.layer.WaypointLayer", "JourneyMapWaypointLayer");
        }

        @Override
        protected void apply(ClassNode node) {
            MethodNode m = only(node, "onMouseMove");
            for (AbstractInsnNode n : expect("onMouseMove.column", m, 1, dcst(-1.0D))) {
                replace(m, n, list(mapClient("bottom", "()I"), insn(Opcodes.ICONST_1), insn(Opcodes.ISUB), insn(Opcodes.I2D)));
            }
        }
    }

    /** {@code WaypointEditor}: a waypoint's y. */
    static final class WaypointEditorPatch extends MapPatch {
        WaypointEditorPatch() {
            super("journeymap.client.ui.waypoint.WaypointEditor", "JourneyMapWaypointEditor");
        }

        @Override
        protected void apply(ClassNode node) {
            MethodNode m = only(node, n("initGui", "func_73866_w_"));
            // new TextBox(y < 0 ? "" : y, ...)
            for (AbstractInsnNode n : expect("initGui.y", m, 1, iload(-1), op(Opcodes.IFGE), ldc(""))) {
                compareWith(m, next(n), list(mapClient("bottom", "()I")));
            }
            for (AbstractInsnNode n : expect("initGui.clamp", m, 1, icst(0), invoke("valueOf", "valueOf"), aload(0),
                    op(Opcodes.GETFIELD), op(Opcodes.GETFIELD), invoke("getHeight", "func_72800_K"))) {
                replace(m, n, list(mapClient("bottom", "()I")));
            }
        }
    }

    /** {@code WaypointParser}: a waypoint read from chat. */
    static final class WaypointParserPatch extends MapPatch {
        WaypointParserPatch() {
            super("journeymap.client.waypoint.WaypointParser", "JourneyMapWaypointParser");
        }

        @Override
        protected void apply(ClassNode node) {
            if (!five(node)) {
                return;
            }
            int found = 0;
            for (MethodNode m : node.methods) {
                for (AbstractInsnNode n : find(m, icst(0), icst(255), aload(-1), invoke("parseInt", "parseInt"),
                        invoke("min", "min"), invoke("max", "max"))) {
                    replace(m, at(n, 1), list(mapClient("top", "()I")));
                    replace(m, n, list(mapClient("bottom", "()I")));
                    found++;
                }
            }
            site("y", found == 1);
        }
    }

    // ---------------------------------------------------------------------------------------------
    // JourneyMap 6
    // ---------------------------------------------------------------------------------------------

    /** {@code WorldHeightHelper}: it remembers each world's bottom and top from the first time it asks. */
    static final class HeightHelperPatch extends MapPatch {
        HeightHelperPatch() {
            super("journeymap.common.chunk.WorldHeightHelper", "JourneyMapHeight");
        }

        @Override
        protected void apply(ClassNode node) {
            answer(only(node, "minY"), "bottomOr");
            answer(only(node, "maxY"), "topOr");
        }

        private void answer(MethodNode m, String hook) {
            for (AbstractInsnNode n : expect(hook, m, 1, op(Opcodes.IRETURN))) {
                m.instructions.insertBefore(n, list(load(0), map(hook, "(I" + WORLD_DESC + ")I")));
            }
        }
    }

    /** {@code JMChunkSnapshot.fromMinecraftNbt}: a saved chunk's sections below y 0 and above y 255 are in a list of their own. */
    static final class SnapshotPatch extends MapPatch {
        SnapshotPatch() {
            super("journeymap.common.chunk.JMChunkSnapshot", "JourneyMapSavedChunk");
        }

        @Override
        protected void apply(ClassNode node) {
            MethodNode m = only(node, "fromMinecraftNbt");
            for (AbstractInsnNode n : expect("sections", m, 1, ldc("Sections"), icst(10),
                    invoke("getTagList", "func_150295_c"))) {
                replace(m, at(n, 2), list(map("savedSections", "(Lnet/minecraft/nbt/NBTTagCompound;Ljava/lang/String;I)" + LIST_DESC)));
            }
        }
    }

    /** {@code PopupMenuEventHandler.resolveSafeTeleportY}: "teleport here" on a mountain. */
    static final class TeleportPatch extends MapPatch {
        TeleportPatch() {
            super("journeymap.client.event.handlers.PopupMenuEventHandler", "JourneyMapTeleport");
        }

        @Override
        protected void apply(ClassNode node) {
            for (MethodNode m : node.methods) {
                if (m.name.equals("resolveSafeTeleportY")) {
                    for (AbstractInsnNode n : expect("top", m, 1, icst(255))) {
                        replace(m, n, list(mapClient("top", "()I")));
                    }
                }
            }
        }
    }
}
