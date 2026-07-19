package me.divine.apefuscator.flow;

import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.*;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * A bare-bones control flow graph for a single {@link MethodNode}.
 * <p>
 * {@link #build(MethodNode)} partitions the method's instructions into {@link BasicBlock}s and links them
 * with fall-through, jump, switch and exception-handler edges. This is analysis only: it never mutates the
 * method. It exists as the foundation for control-flow transforms (flattening, block reordering, bogus
 * control flow) which consume {@link #blocks()}.
 */
public final class ControlFlowGraph implements Opcodes {

    private final MethodNode method;
    private final List<BasicBlock> blocks;

    private ControlFlowGraph(MethodNode method, List<BasicBlock> blocks) {
        this.method = method;
        this.blocks = blocks;
    }

    public MethodNode method() {
        return method;
    }

    /** The basic blocks in original instruction order. The first is the method entry. */
    public List<BasicBlock> blocks() {
        return blocks;
    }

    public BasicBlock entryBlock() {
        return blocks.isEmpty() ? null : blocks.get(0);
    }

    public static ControlFlowGraph build(MethodNode method) {
        InsnList insns = method.instructions;
        if (insns.size() == 0)
            return new ControlFlowGraph(method, Collections.emptyList());

        Set<AbstractInsnNode> leaders = findLeaders(method);
        List<BasicBlock> blocks = new ArrayList<>();

        // insn -> owning block, and (leader) label -> block it starts. Identity keyed: ASM nodes have no
        // value equality, and two distinct labels/instructions must never collide.
        Map<AbstractInsnNode, BasicBlock> insnToBlock = new IdentityHashMap<>();
        Map<LabelNode, BasicBlock> labelToBlock = new IdentityHashMap<>();

        BasicBlock current = null;
        int id = 0;
        for (AbstractInsnNode insn = insns.getFirst(); insn != null; insn = insn.getNext()) {
            if (current == null || leaders.contains(insn)) {
                current = new BasicBlock(id++);
                blocks.add(current);
                if (insn instanceof LabelNode) {
                    current.setEntryLabel((LabelNode) insn);
                    labelToBlock.put((LabelNode) insn, current);
                }
            }
            current.instructions().add(insn);
            insnToBlock.put(insn, current);
        }

        linkEdges(blocks, labelToBlock);
        linkExceptionEdges(method, insnToBlock, labelToBlock);

        return new ControlFlowGraph(method, blocks);
    }

    /**
     * A leader is the first instruction of a block. The leaders are: the method's first instruction, every
     * branch/switch target, the handler (and start) of every try/catch, and whatever falls right after a
     * branch, switch, return or throw.
     */
    private static Set<AbstractInsnNode> findLeaders(MethodNode method) {
        Set<AbstractInsnNode> leaders = Collections.newSetFromMap(new IdentityHashMap<>());
        InsnList insns = method.instructions;

        leaders.add(insns.getFirst());

        for (AbstractInsnNode insn = insns.getFirst(); insn != null; insn = insn.getNext()) {
            if (insn instanceof JumpInsnNode) {
                leaders.add(((JumpInsnNode) insn).label);
                addNext(leaders, insn);
            } else if (insn instanceof TableSwitchInsnNode) {
                TableSwitchInsnNode ts = (TableSwitchInsnNode) insn;
                leaders.add(ts.dflt);
                leaders.addAll(ts.labels);
                addNext(leaders, insn);
            } else if (insn instanceof LookupSwitchInsnNode) {
                LookupSwitchInsnNode ls = (LookupSwitchInsnNode) insn;
                leaders.add(ls.dflt);
                leaders.addAll(ls.labels);
                addNext(leaders, insn);
            } else if (isBlockTerminator(insn.getOpcode())) {
                addNext(leaders, insn);
            }
        }

        for (TryCatchBlockNode tcb : method.tryCatchBlocks) {
            leaders.add(tcb.start);
            leaders.add(tcb.handler);
        }

        return leaders;
    }

    private static void linkEdges(List<BasicBlock> blocks, Map<LabelNode, BasicBlock> labelToBlock) {
        for (int i = 0; i < blocks.size(); i++) {
            BasicBlock block = blocks.get(i);
            BasicBlock fallThrough = (i + 1 < blocks.size()) ? blocks.get(i + 1) : null;
            AbstractInsnNode last = block.lastInsn();

            if (last == null) {
                // Label/frame-only block: control simply falls into the next block.
                link(block, fallThrough);
                continue;
            }

            int op = last.getOpcode();
            if (last instanceof JumpInsnNode) {
                link(block, labelToBlock.get(((JumpInsnNode) last).label));
                if (op != GOTO && op != JSR) // conditional branch also falls through
                    link(block, fallThrough);
            } else if (last instanceof TableSwitchInsnNode) {
                TableSwitchInsnNode ts = (TableSwitchInsnNode) last;
                link(block, labelToBlock.get(ts.dflt));
                for (LabelNode label : ts.labels)
                    link(block, labelToBlock.get(label));
            } else if (last instanceof LookupSwitchInsnNode) {
                LookupSwitchInsnNode ls = (LookupSwitchInsnNode) last;
                link(block, labelToBlock.get(ls.dflt));
                for (LabelNode label : ls.labels)
                    link(block, labelToBlock.get(label));
            } else if (!isBlockTerminator(op)) {
                // Not a return/throw and not a branch: ordinary fall-through.
                link(block, fallThrough);
            }
            // returns and athrow have no in-method successors.
        }
    }

    /** Any instruction in a try region can throw, so it may branch to that region's handler. */
    private static void linkExceptionEdges(MethodNode method,
                                           Map<AbstractInsnNode, BasicBlock> insnToBlock,
                                           Map<LabelNode, BasicBlock> labelToBlock) {
        for (TryCatchBlockNode tcb : method.tryCatchBlocks) {
            BasicBlock handler = labelToBlock.get(tcb.handler);
            if (handler == null)
                continue;
            for (AbstractInsnNode n = tcb.start; n != null && n != tcb.end; n = n.getNext()) {
                link(insnToBlock.get(n), handler);
            }
        }
    }

    private static void link(BasicBlock from, BasicBlock to) {
        if (from != null && to != null)
            from.link(to);
    }

    private static void addNext(Set<AbstractInsnNode> leaders, AbstractInsnNode insn) {
        AbstractInsnNode next = insn.getNext();
        if (next != null)
            leaders.add(next);
    }

    /** True for returns and athrow: instructions that end a block without falling through. */
    private static boolean isBlockTerminator(int opcode) {
        return (opcode >= IRETURN && opcode <= RETURN) || opcode == ATHROW;
    }
}
