package com.exiledradio.cavesandcliffsbackport.height.asm;

import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.FrameNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.IntInsnNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.LabelNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.VarInsnNode;

import static com.exiledradio.cavesandcliffsbackport.height.asm.Asm.*;

/**
 * HBM's Nuclear Tech: craters and fallout stop at y 0 and y 255, and fallout knows none of the deepslate ores. Six
 * 1.12.2 editions share one mod id and these class names, in two families told apart by their methods: Community,
 * Final and Reforged (chunk storage read and written directly, off the main thread), and Extended, Reloaded and
 * Hamster Reloaded (blocks through the world). Hooks in {@code height.compat.HbmHooks}.
 *
 * <p>The direct family numbers a block {@code (255 - y) << 8 | x << 4 | z}. With {@code 383 - row(y)}, where the rows
 * are in the order of the storage slots, decoding gives the row, so {@code row >>> 4} is the slot without a change.
 */
final class HbmPatches {

    private static final String HOOKS = "com/exiledradio/cavesandcliffsbackport/height/compat/HbmHooks";
    private static final String ENTITY_DESC = "Lnet/minecraft/entity/Entity;";
    private static final String STATE = "Lnet/minecraft/block/state/IBlockState;";
    private static final String STORAGES = "[Lnet/minecraft/world/chunk/storage/ExtendedBlockStorage;";
    private static final int TOP_ROW = 383;
    private static final int COLUMN_BITS = 384 * 256;
    private static final int SLOTS = 24;

    private HbmPatches() {
    }

    private static MethodInsnNode hook(String name, String desc) {
        return new MethodInsnNode(Opcodes.INVOKESTATIC, HOOKS, name, desc, false);
    }

    private static MethodNode named(ClassNode node, String name) {
        for (MethodNode m : node.methods) {
            if (m.name.equals(name)) {
                return m;
            }
        }
        return null;
    }

    /** What a method asks for the height: its entity, its world or its chunk's storages, pushed fresh at each site. */
    private interface Source {
        InsnList push(String hook, String returns);
    }

    private static Source local(int var, String desc) {
        return (name, returns) -> list(new VarInsnNode(Opcodes.ALOAD, var), hook(name, "(" + desc + ")" + returns));
    }

    private abstract static class HbmPatch extends ModCompatPatches.ModPatch {
        HbmPatch(String target) {
            super(target, "Hbm" + target.substring(target.lastIndexOf('.') + 1));
        }

        /** The class's own world field (named world or worldObj), or null with the site recorded as missed. */
        final Source worldField(ClassNode node) {
            for (FieldNode f : node.fields) {
                if (f.desc.equals(WORLD_DESC) || f.desc.equals("Lnet/minecraft/world/WorldServer;")) {
                    return (name, returns) -> {
                        InsnList l = selfField(node.name, f.name, f.desc);
                        l.add(hook(name, "(" + WORLD_DESC + ")" + returns));
                        return l;
                    };
                }
            }
            site("world", false);
            return null;
        }

        /** Each {@code y >= 0} or {@code y < 0} jump after the pattern's {@code y} load, against the world's bottom. */
        final void bottom(MethodNode m, String id, int count, int jumpAt, Source source, P... pattern) {
            for (AbstractInsnNode n : expect(id, m, count, pattern)) {
                compareWith(m, at(n, jumpAt), source.push("bottom", "I"));
            }
        }

        final void constant(MethodNode m, String id, int count, int value, InsnSupplier with) {
            for (AbstractInsnNode n : expect(id, m, count, icst(value))) {
                replace(m, n, with.get());
            }
        }

        /** {@code y >>> 4} or {@code y >> 4} as the slot of a storage array. */
        final void slots(MethodNode m, String id, int count, P... before) {
            P[] pattern = new P[before.length + 2];
            System.arraycopy(before, 0, pattern, 0, before.length);
            pattern[before.length] = icst(4);
            pattern[before.length + 1] = n -> n.getOpcode() == Opcodes.IUSHR || n.getOpcode() == Opcodes.ISHR;
            for (AbstractInsnNode n : expect(id, m, count, pattern)) {
                AbstractInsnNode four = at(n, before.length);
                m.instructions.remove(next(four));
                replace(m, four, list(slot()));
            }
        }

        /** {@code subY << 4} as the lowest y of a storage slot. */
        final void bases(MethodNode m, String id, int count, P sub) {
            for (AbstractInsnNode n : expect(id, m, count, sub, icst(4), op(Opcodes.ISHL))) {
                AbstractInsnNode four = next(n);
                m.instructions.remove(next(four));
                replace(m, four, list(layout("slotBase", "(I)I")));
            }
        }

        /** {@code 255 - y} in a block's number. */
        final void encode(MethodNode m, int count) {
            for (AbstractInsnNode n : expect(m == null ? "encode" : m.name + ".encode", m, count, icst(255), iload(-1),
                    op(Opcodes.ISUB), icst(8), op(Opcodes.ISHL))) {
                m.instructions.insert(next(n), hook("row", "(I)I"));
                replace(m, n, list(new IntInsnNode(Opcodes.SIPUSH, TOP_ROW)));
            }
        }
    }

    private interface InsnSupplier {
        InsnList get();
    }

    private static void slotCount(MethodNode m, AbstractInsnNode sixteen) {
        replace(m, sixteen, list(new IntInsnNode(Opcodes.BIPUSH, SLOTS)));
    }

    /** {@code ExplosionNukeRayParallelized}, the crater of Community, Final and Reforged (their default). */
    static final class ParallelRaysPatch extends HbmPatch {
        ParallelRaysPatch() {
            super("com.hbm.explosion.ExplosionNukeRayParallelized");
        }

        @Override
        protected void apply(ClassNode node) {
            Source world = worldField(node);
            if (world == null) {
                return;
            }
            MethodNode m = named(node, "traceSingle");
            int y = -1;
            for (AbstractInsnNode n : expect("traceSingle.top", m, 2, iload(-1), icst(256))) {
                y = ((VarInsnNode) n).var;
                replace(m, next(n), world.push("ceiling", "I"));
            }
            if (y < 0) {
                return;
            }
            bottom(m, "traceSingle.bottom", 2, 1, world, iload(y), op(Opcodes.IFLT));
            slots(m, "traceSingle.slot", 1, iload(y));
            int sub = -1;
            for (AbstractInsnNode n : expect("traceSingle.sub", m, 1, iload(y), slotCall(), istore(-1))) {
                sub = ((VarInsnNode) at(n, 2)).var;
            }
            bases(m, "traceSingle.base", 1, iload(sub));
            encode(m, 2);
            bits(m, "traceSingle.bits");
            bits(named(node, "readEntityFromNBT"), "readEntityFromNBT.bits");

            decode(named(node, "splitBySubchunk"), 1);
            decode(named(node, "buildMasksFromAgg"), 2);
            decode(named(node, "shouldDestroy"), 1);

            bases(named(node, "updateModified"), "updateModified.base", 1, iload(2));
            slots(named(node, "carveSubchunkAndSwap"), "carveSubchunkAndSwap.slot", 1, getY());
            slots(named(node, "prepareOneSub"), "prepareOneSub.slot", 1, getY());
        }

        private static P slotCall() {
            return n -> n instanceof MethodInsnNode && ((MethodInsnNode) n).name.equals("slot")
                    && ((MethodInsnNode) n).owner.equals(LAYOUT);
        }

        private void bits(MethodNode m, String id) {
            constant(m, id, 1, 65536, () -> list(new LdcInsnNode(COLUMN_BITS)));
        }

        /** {@code 255 - (index >>> 8)}: the row, whose section is the storage slot. */
        private void decode(MethodNode m, int count) {
            for (AbstractInsnNode n : expect(m == null ? "decode" : m.name + ".decode", m, count, icst(255), iload(-1),
                    icst(8), op(Opcodes.IUSHR), op(Opcodes.ISUB))) {
                replace(m, n, list(new IntInsnNode(Opcodes.SIPUSH, TOP_ROW)));
            }
        }
    }

    /** {@code ChunkUtil}: the copies of a chunk's storages that craters and fallout are written to. */
    static final class ChunkUtilPatch extends HbmPatch {
        ChunkUtilPatch() {
            super("com.hbm.util.ChunkUtil");
        }

        @Override
        protected void apply(ClassNode node) {
            bases(named(node, "copyAndCarveLocal"), "copyAndCarveLocal.base", 1, iload(3));
            bases(named(node, "copyAndModify"), "copyAndModify.base", 1, iload(2));

            MethodNode m = named(node, "checkNeighbor");
            for (AbstractInsnNode n : expect("checkNeighbor.lowest", m, 1, iload(3), op(Opcodes.IFNE))) {
                m.instructions.insert(n, list(new VarInsnNode(Opcodes.ALOAD, 5), hook("hasBelow", "(I" + STORAGES + ")Z")));
            }
            step(m, "below", Opcodes.ISUB);
            for (AbstractInsnNode n : expect("checkNeighbor.highest", m, 1, iload(3), iload(4), icst(4), op(Opcodes.ISHR),
                    icst(1), op(Opcodes.ISUB), op(Opcodes.IF_ICMPLT))) {
                m.instructions.insert(n, list(new VarInsnNode(Opcodes.ALOAD, 5), hook("underTop", "(I" + STORAGES + ")I")));
            }
            step(m, "above", Opcodes.IADD);

            swap(named(node, "applyAndSwap"));

            MethodNode buckets = null;
            for (MethodNode c : node.methods) {
                if (c.desc.equals("()[Lit/unimi/dsi/fastutil/ints/Int2ObjectOpenHashMap;")) {
                    buckets = c;
                }
            }
            for (AbstractInsnNode n : expect("buckets", buckets, 1, icst(16), op(Opcodes.ANEWARRAY))) {
                slotCount(buckets, n);
            }
        }

        /** Its variables' numbers come from the code: mixin's pass over the class moves them. */
        private void swap(MethodNode m) {
            int world = -1;
            for (AbstractInsnNode n : expect("applyAndSwap.world", m, 1, aload(-1),
                    invoke(Opcodes.INVOKEVIRTUAL, "getHeight", "func_72800_K", "()I"))) {
                world = ((VarInsnNode) n).var;
            }
            int y = -1;
            for (AbstractInsnNode n : expect("applyAndSwap.range", m, 1, iload(-1), op(Opcodes.IFLT), iload(-1), iload(-1),
                    op(Opcodes.IF_ICMPLT))) {
                y = ((VarInsnNode) n).var;
                AbstractInsnNode jump = next(n);
                replace(m, at(n, 3), local(world, WORLD_DESC).push("ceiling", "I"));
                compareWith(m, jump, local(world, WORLD_DESC).push("bottom", "I"));
            }
            slots(m, "applyAndSwap.slot", 1, iload(y));
            int sub = -1;
            for (AbstractInsnNode n : expect("applyAndSwap.slots", m, 1, iload(-1), icst(16), op(Opcodes.IF_ICMPGE))) {
                sub = ((VarInsnNode) n).var;
                slotCount(m, next(n));
            }
            bases(m, "applyAndSwap.base", 3, iload(sub));
        }

        /** {@code srcs[subY - 1]} or {@code srcs[subY + 1]}, the storage one section lower or higher. */
        private void step(MethodNode m, String way, int opcode) {
            for (AbstractInsnNode n : expect("checkNeighbor." + way, m, 1, iload(3), icst(1), op(opcode), op(Opcodes.AALOAD))) {
                m.instructions.remove(at(n, 2));
                replace(m, next(n), list(hook(way, "(I)I")));
            }
        }
    }

    /** {@code EntityFalloutRain}: the blocks around a crater, in both families. */
    static final class FalloutPatch extends HbmPatch {
        private final Source entity = local(0, ENTITY_DESC);

        FalloutPatch() {
            super("com.hbm.entity.effect.EntityFalloutRain");
        }

        @Override
        protected void apply(ClassNode node) {
            MethodNode reforged = named(node, "stompColumnToUpdatesReforged");
            if (reforged != null) {
                storages(node);
                column(reforged, 6, 5);
                top(reforged, 2);
                reforgedColumns(node);
            } else if (named(node, "stompColumnToUpdates") != null) {
                storages(node);
                MethodNode m = named(node, "stompColumnToUpdates");
                column(m, 5, 3);
                top(m, 1);
            } else if (named(node, "doFallout") != null) {
                blocks(named(node, "doFallout"), true);
                blocks(named(node, "doNoFallout"), false);
                shallow(named(node, "flood"), "flood");
                MethodNode drain = named(node, "drain");
                top(drain, 1);
                shallow(drain, "drain");
            } else {
                blocks(named(node, "stomp"), true);
            }
        }

        private void top(MethodNode m, int count) {
            constant(m, m.name + ".top", count, 255, () -> this.entity.push("top", "I"));
        }

        /** One column through the storages: its range, slots and the block the fallout rules are asked about. */
        private void column(MethodNode m, int slots, int ceilings) {
            int y = -1;
            for (AbstractInsnNode n : expect(m.name + ".loop", m, 1, icst(255), istore(-1), iload(-1), op(Opcodes.IFLT))) {
                y = ((VarInsnNode) next(n)).var;
            }
            if (y < 0) {
                return;
            }
            bottom(m, m.name + ".bottom", 1, 1, this.entity, iload(y), op(Opcodes.IFLT));
            bottom(m, m.name + ".below", 1, 1, this.entity, iload(y), op(Opcodes.IFLE));
            slots(m, m.name + ".slot", slots, iload(-1));
            constant(m, m.name + ".ceiling", ceilings, 256, () -> this.entity.push("ceiling", "I"));

            for (AbstractInsnNode n : expect(m.name + ".eval", m, 1, iload(y), aload(-1), aload(-1), aload(-1),
                    op(Opcodes.DLOAD), aload(-1), call("eval"))) {
                AbstractInsnNode state = next(n);
                m.instructions.insert(n, list(new VarInsnNode(Opcodes.ALOAD, 0), hook("fromBottom", "(I" + ENTITY_DESC + ")I")));
                m.instructions.insert(state, plain("plainOre"));
            }
            for (AbstractInsnNode n : expect(m.name + ".lookup", m, 1, aload(-1), call("lookup"))) {
                m.instructions.insert(n, plain("plainOre"));
            }
            for (AbstractInsnNode n : expect(m.name + ".lookupOreIds", m, 1, aload(-1), aload(-1), call("lookupOreIds"))) {
                m.instructions.insert(n, plain("plainOre"));
            }
        }

        private static P call(String name) {
            return n -> n instanceof MethodInsnNode && ((MethodInsnNode) n).name.equals(name);
        }

        private static MethodInsnNode plain(String name) {
            return hook(name, "(" + STATE + ")" + STATE);
        }

        /** What {@code processChunkOffThread} writes back, by slot. */
        private void storages(ClassNode node) {
            MethodNode m = named(node, "processChunkOffThread");
            int y = -1;
            for (AbstractInsnNode n : expect("processChunkOffThread.ceiling", m, 1, iload(-1), icst(256))) {
                y = ((VarInsnNode) n).var;
                replace(m, next(n), this.entity.push("ceiling", "I"));
            }
            if (y < 0) {
                return;
            }
            bottom(m, "processChunkOffThread.bottom", 1, 1, this.entity, iload(y), op(Opcodes.IFLT));
            slots(m, "processChunkOffThread.slot", 1, iload(y));
            slots(m, "processChunkOffThread.mask", 1, icst(1), iload(-1));
            for (AbstractInsnNode n : expect("processChunkOffThread.slots", m, 1, iload(-1), icst(16), op(Opcodes.IF_ICMPGE),
                    aload(-1), ModCompatPatches.own(Opcodes.GETFIELD, "bucketBySub"))) {
                slotCount(m, next(n));
            }
            for (AbstractInsnNode n : expect("processChunkOffThread.tasks", m, 1, icst(16), op(Opcodes.ANEWARRAY))) {
                slotCount(m, n);
            }
        }

        /** Reforged's own passes over a column: gaps to close, and water to add or take away. */
        private void reforgedColumns(ClassNode node) {
            slots(named(node, "getEffectiveState"), "getEffectiveState.slot", 1, iload(-1));
            MethodNode m = named(node, "scanColumnGaps");
            Source storages = local(0, STORAGES);
            bottom(m, "scanColumnGaps.bottom", 1, 3, storages, icst(255), istore(-1), iload(-1), op(Opcodes.IFLT));
            slots(m, "scanColumnGaps.slot", 1, iload(-1));
            constant(m, "scanColumnGaps.top", 2, 255, () -> storages.push("top", "I"));
            m = named(node, "floodColumnToUpdates");
            shallow(m, "floodColumnToUpdates");
            slots(m, "floodColumnToUpdates.slot", 1, iload(-1));
            m = named(node, "drainColumnToUpdates");
            if (m != null) {
                top(m, 1);
            }
            shallow(m, "drainColumnToUpdates");
            slots(m, "drainColumnToUpdates.slot", 1, iload(-1));
        }

        /** A loop down to y 2 ({@code y > 1}): down to the same height above the bottom. */
        private void shallow(MethodNode m, String id) {
            for (AbstractInsnNode n : expect(id + ".bottom", m, 1, iload(-1), icst(1), op(Opcodes.IF_ICMPLE))) {
                replace(m, next(n), this.entity.push("aboveBottom", "I"));
            }
        }

        /** The older family's column, through the world; {@code rules}: it also turns the blocks into others. */
        private void blocks(MethodNode m, boolean rules) {
            String id = m == null ? "blocks" : m.name;
            bottom(m, id + ".bottom", 1, 3, this.entity, icst(255), istore(-1), iload(-1), op(Opcodes.IFLT));
            if (m == null) {
                return;
            }
            top(m, 2);
            if (rules) {
                for (AbstractInsnNode n : expect(id + ".state", m, 1, aload(1),
                        invoke(Opcodes.INVOKEVIRTUAL, "getBlockState", "func_180495_p", null), op(Opcodes.ASTORE))) {
                    m.instructions.insert(next(n), plain("plainBlock"));
                }
            }
        }
    }

    /** The per-thread lists of {@code EntityFalloutRain}, one per storage slot. */
    static final class FalloutScratchPatch extends HbmPatch {
        FalloutScratchPatch() {
            super("com.hbm.entity.effect.EntityFalloutRain$WorkerScratch");
        }

        @Override
        protected void apply(ClassNode node) {
            MethodNode m = named(node, "<init>");
            for (AbstractInsnNode n : expect("slots", m, 1, icst(16),
                    i -> i instanceof TypeInsnNode && i.getOpcode() == Opcodes.ANEWARRAY)) {
                slotCount(m, n);
            }
            m = named(node, "clearWorkerPhase");
            for (AbstractInsnNode n : expect("clearWorkerPhase", m, 1, icst(16), op(Opcodes.IF_ICMPGE))) {
                slotCount(m, n);
            }
        }
    }

    /** {@code EntityFalloutUnderGround}: an underground blast's rays. Only Extended's check the height themselves. */
    static final class FalloutUnderGroundPatch extends HbmPatch {
        FalloutUnderGroundPatch() {
            super("com.hbm.entity.effect.EntityFalloutUnderGround");
        }

        @Override
        protected void apply(ClassNode node) {
            MethodNode m = named(node, "stompRadRay");
            if (m == null || find(m, getY(), icst(255)).isEmpty()) {
                return;
            }
            Source entity = local(0, ENTITY_DESC);
            bottom(m, "stompRadRay.bottom", 1, 1, entity, getY(), op(Opcodes.IFLT));
            constant(m, "stompRadRay.top", 1, 255, () -> entity.push("top", "I"));
        }
    }

    /** {@code ExplosionNukeRayBatched}: Extended's crater, and the other algorithm of the newer family. */
    static final class BatchedRaysPatch extends HbmPatch {
        BatchedRaysPatch() {
            super("com.hbm.explosion.ExplosionNukeRayBatched");
        }

        @Override
        protected void apply(ClassNode node) {
            Source world = worldField(node);
            if (world == null) {
                return;
            }
            MethodNode m = named(node, "cacheChunksTick");
            if (m == null) {
                m = named(node, "collectTip");
            }
            for (AbstractInsnNode n : expect("rays", m, 1, iload(-1), op(Opcodes.IFLT), iload(-1), icst(255),
                    op(Opcodes.IF_ICMPLE))) {
                AbstractInsnNode jump = next(n);
                replace(m, at(n, 3), world.push("top", "I"));
                compareWith(m, jump, world.push("bottom", "I"));
            }
            encode(named(node, "addPos"), 1);
            m = named(node, "processChunkBlocks");
            for (AbstractInsnNode n : expect("processChunkBlocks.decode", m, 1, icst(255), aload(0), op(Opcodes.GETFIELD),
                    icst(8), op(Opcodes.ISHR), op(Opcodes.ISUB))) {
                m.instructions.insert(at(n, 5), hook("rowY", "(I)I"));
                replace(m, n, list(new IntInsnNode(Opcodes.SIPUSH, TOP_ROW)));
            }
        }
    }

    /** {@code ExplosionNukeRay}: the crater of Reloaded and Hamster Reloaded, {@code y0 < 1 || y0 > 256}. */
    static final class RaysPatch extends HbmPatch {
        RaysPatch() {
            super("com.hbm.explosion.ExplosionNukeRay");
        }

        @Override
        protected void apply(ClassNode node) {
            Source world = worldField(node);
            if (world == null) {
                return;
            }
            MethodNode m = named(node, "collectTipMk6");
            for (AbstractInsnNode n : expect("collectTipMk6", m, 1, op(Opcodes.FCONST_1), op(Opcodes.FCMPG),
                    op(Opcodes.IFLT), op(Opcodes.FLOAD), ModCompatPatches.ldc(256F), op(Opcodes.FCMPL))) {
                replace(m, at(n, 4), world.push("ceiling", "I"), true);
                replace(m, n, world.push("aboveBottom", "I"), true);
            }
        }

        private static void replace(MethodNode m, AbstractInsnNode n, InsnList with, boolean toFloat) {
            if (toFloat) {
                with.add(insn(Opcodes.I2F));
            }
            Asm.replace(m, n, with);
        }
    }

    /** {@code ExplosionChaos.forEachBlockInSphere} (newer family): burning, freezing and the like around a point. */
    static final class SphereBlocksPatch extends HbmPatch {
        SphereBlocksPatch() {
            super("com.hbm.explosion.ExplosionChaos");
        }

        @Override
        protected void apply(ClassNode node) {
            MethodNode m = named(node, "forEachBlockInSphere");
            if (m == null) {
                return;
            }
            Source world = local(0, WORLD_DESC);
            for (AbstractInsnNode n : expect("forEachBlockInSphere", m, 1, iload(-1), op(Opcodes.IFLT), iload(-1), icst(255),
                    op(Opcodes.IF_ICMPLE))) {
                AbstractInsnNode jump = next(n);
                replace(m, at(n, 3), world.push("top", "I"));
                compareWith(m, jump, world.push("bottom", "I"));
            }
        }
    }

    /** {@code ExplosionTom.breakColumn}: a meteor's crater, which looks for the ground from y 256 down to 0. */
    static final class TomPatch extends HbmPatch {
        TomPatch() {
            super("com.hbm.explosion.ExplosionTom");
        }

        @Override
        protected void apply(ClassNode node) {
            Source world = worldField(node);
            if (world == null) {
                return;
            }
            MethodNode m = named(node, "breakColumn");
            bottom(m, "breakColumn.bottom", 1, 3, world, icst(256), istore(-1), iload(-1), op(Opcodes.IFLE));
            int ground = -1;
            for (AbstractInsnNode n : find(m, icst(256), istore(-1))) {
                ground = ground < 0 ? ((VarInsnNode) next(n)).var : ground;
            }
            for (AbstractInsnNode n : expect("breakColumn.none", m, 1, iload(ground), op(Opcodes.IFNE))) {
                JumpInsnNode jump = (JumpInsnNode) next(n);
                m.instructions.insertBefore(jump, world.push("bottom", "I"));
                jump.setOpcode(Opcodes.IF_ICMPNE);
            }
            constant(m, "breakColumn.ceiling", 2, 256, () -> world.push("ceiling", "I"));
        }
    }

    /** {@code if (hook(...)) return;} at the start of a method, where no local is set yet. */
    private static void leaveIf(MethodNode m, InsnList condition, AbstractInsnNode... leave) {
        LabelNode on = new LabelNode();
        condition.add(new JumpInsnNode(Opcodes.IFEQ, on));
        for (AbstractInsnNode n : leave) {
            condition.add(n);
        }
        condition.add(on);
        condition.add(new FrameNode(Opcodes.F_SAME, 0, null, 0, null));
        m.instructions.insert(condition);
    }

    /**
     * {@code WorldGenMinableNonCascade} (newer family): a vein, placed once the chunks around it are there, mostly after
     * the generator has returned. {@code ores.OreHeights} moves it then.
     */
    static final class VeinPatch extends HbmPatch {
        VeinPatch() {
            super("com.hbm.world.feature.WorldGenMinableNonCascade");
        }

        @Override
        protected void apply(ClassNode node) {
            MethodNode m = named(node, "postGenerate");
            boolean found = m != null && m.desc.equals("(" + WORLD_DESC + "Ljava/util/Random;J)V");
            site("postGenerate", found);
            if (found) {
                leaveIf(m, list(new VarInsnNode(Opcodes.ALOAD, 0), new VarInsnNode(Opcodes.ALOAD, 1), new VarInsnNode(Opcodes.ALOAD, 2),
                        new VarInsnNode(Opcodes.LLOAD, 3), hook("vein", "(Ljava/lang/Object;" + WORLD_DESC + "Ljava/util/Random;J)Z")),
                        insn(Opcodes.RETURN));
            }
        }
    }

    /**
     * {@code AbstractPhasedStructure.generate} (newer family): queues a structure or a vein. The second run of the
     * generators keeps ores only, so it must not queue each of them again.
     */
    static final class QueuePatch extends HbmPatch {
        QueuePatch() {
            super("com.hbm.world.phased.AbstractPhasedStructure");
        }

        @Override
        protected void apply(ClassNode node) {
            MethodNode m = null;
            for (MethodNode n : node.methods) {
                if (n.desc.equals("(" + WORLD_DESC + "Ljava/util/Random;Lnet/minecraft/util/math/BlockPos;Z)Z")) {
                    m = n;
                }
            }
            site("generate", m != null);
            if (m != null) {
                leaveIf(m, list(new VarInsnNode(Opcodes.ALOAD, 1), hook("secondRun", "(" + WORLD_DESC + ")Z")),
                        insn(Opcodes.ICONST_1), insn(Opcodes.IRETURN));
            }
        }
    }

    /**
     * What lies on the world's floor: depth rock and its ores (every edition), bedrock ores and bedrock oil (newer
     * family). They are made at y 0 to 7, in bedrock: each position goes down to the floor there is, and deepslate
     * counts as stone.
     */
    static final class FloorPatch extends HbmPatch {
        private static final String AT = "net/minecraft/util/math/BlockPos";
        private static final String REPLACEABLE = "(" + STATE + "Lnet/minecraft/world/IBlockAccess;L" + AT
                + ";Lcom/google/common/base/Predicate;)Z";

        private final int positions;
        private final String[] methods;

        /** @param positions how many positions the methods make, all told */
        FloorPatch(String name, int positions, String... methods) {
            super("com.hbm.world.feature." + name);
            this.positions = positions;
            this.methods = methods;
        }

        @Override
        protected void apply(ClassNode node) {
            int found = 0;
            for (String name : this.methods) {
                MethodNode m = named(node, name);
                if (m == null) {
                    continue;
                }
                int world = m.desc.startsWith("(" + WORLD_DESC) ? (m.access & Opcodes.ACC_STATIC) != 0 ? 0 : 1 : -1;
                if (world < 0) {
                    continue;
                }
                for (AbstractInsnNode n : m.instructions.toArray()) {
                    if (n instanceof MethodInsnNode) {
                        MethodInsnNode call = (MethodInsnNode) n;
                        boolean made = call.owner.equals(AT) && call.name.equals("<init>") && call.desc.equals("(III)V");
                        boolean moved = call.owner.equals(AT + "$MutableBlockPos") && call.desc.startsWith("(III)");
                        if (made || moved) {
                            m.instructions.insert(n, list(new VarInsnNode(Opcodes.ALOAD, world),
                                    hook(moved ? "moveToFloor" : "onFloor", "(L" + AT + ";" + WORLD_DESC + ")L" + AT + ";")));
                            found++;
                        } else if (call.name.equals("isReplaceableOreGen")) {
                            m.instructions.set(n, hook("replaceable", "(Lnet/minecraft/block/Block;" + REPLACEABLE.substring(1)));
                        }
                    } else if (n instanceof FieldInsnNode && ((FieldInsnNode) n).owner.equals("net/minecraft/init/Blocks")
                            && (((FieldInsnNode) n).name.equals("field_150348_b") || ((FieldInsnNode) n).name.equals("STONE"))
                            && next(n) instanceof JumpInsnNode) {
                        m.instructions.insertBefore(n, hook("stone", "(Lnet/minecraft/block/Block;)Lnet/minecraft/block/Block;"));
                    }
                }
            }
            site("positions", found == this.positions);
        }
    }

    private static InsnList tileBottom() {
        return list(new VarInsnNode(Opcodes.ALOAD, 0), hook("bottom", "(Lnet/minecraft/tileentity/TileEntity;)I"));
    }

    /** The excavator stops its drill at y 0, where bedrock ores were. */
    static final class ExcavatorPatch extends HbmPatch {
        ExcavatorPatch() {
            super("com.hbm.tileentity.machine.TileEntityMachineExcavator");
        }

        @Override
        protected void apply(ClassNode node) {
            MethodNode update = null;
            for (MethodNode m : node.methods) {
                if (m.desc.equals("()V") && !find(m, icst(4), op(Opcodes.ISUB), istore(-1)).isEmpty()) {
                    update = m;
                }
            }
            for (AbstractInsnNode n : expect("update.depth", update, 1, icst(4), op(Opcodes.ISUB), istore(-1))) {
                InsnList l = tileBottom();
                l.add(insn(Opcodes.ISUB));
                update.instructions.insert(next(n), l);
            }
            MethodNode drill = named(node, "tryDrill");
            for (AbstractInsnNode n : expect("tryDrill.floor", drill, 1, iload(2), op(Opcodes.IFNE))) {
                JumpInsnNode jump = (JumpInsnNode) next(n);
                drill.instructions.insertBefore(jump, tileBottom());
                jump.setOpcode(Opcodes.IF_ICMPNE);
            }
        }
    }

    /** The mining laser starts again from the top at y 0. */
    static final class MiningLaserPatch extends HbmPatch {
        MiningLaserPatch() {
            super("com.hbm.tileentity.machine.TileEntityMachineMiningLaser");
        }

        @Override
        protected void apply(ClassNode node) {
            int found = 0;
            for (MethodNode m : node.methods) {
                for (AbstractInsnNode n : find(m, field(Opcodes.GETFIELD, "targetY", "targetY"), op(Opcodes.IFGT))) {
                    compareWith(m, next(n), tileBottom());
                    found++;
                }
            }
            site("targetY", found == 1);
        }
    }

    /** The fracking tower's pipe ends at y 0, where bedrock oil was. */
    static final class FrackingTowerPatch extends HbmPatch {
        FrackingTowerPatch() {
            super("com.hbm.tileentity.machine.oil.TileEntityMachineFrackingTower");
        }

        @Override
        protected void apply(ClassNode node) {
            MethodNode m = named(node, "getDrillDepth");
            if (m != null) {
                constant(m, "getDrillDepth", 1, 0, HbmPatches::tileBottom);
            }
        }
    }
}
