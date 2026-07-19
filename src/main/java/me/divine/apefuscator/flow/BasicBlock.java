package me.divine.apefuscator.flow;

import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.LabelNode;

import java.util.ArrayList;
import java.util.List;

/**
 * A basic block: a maximal straight-line run of instructions with a single entry (the first instruction)
 * and a single exit (the last instruction). Control only enters at the top and leaves at the bottom.
 * <p>
 * The instruction list holds the actual {@link AbstractInsnNode}s from the owning method (labels, frames
 * and line numbers included), so a block can be spliced back into an {@code InsnList} as-is.
 */
public final class BasicBlock {

    private final int id;
    private final List<AbstractInsnNode> instructions = new ArrayList<>();
    private final List<BasicBlock> successors = new ArrayList<>();
    private final List<BasicBlock> predecessors = new ArrayList<>();

    /** The label this block starts with, if any. Jump targets always have one; fall-through blocks may not. */
    private LabelNode entryLabel;

    BasicBlock(int id) {
        this.id = id;
    }

    public int id() {
        return id;
    }

    public List<AbstractInsnNode> instructions() {
        return instructions;
    }

    public List<BasicBlock> successors() {
        return successors;
    }

    public List<BasicBlock> predecessors() {
        return predecessors;
    }

    public LabelNode entryLabel() {
        return entryLabel;
    }

    void setEntryLabel(LabelNode entryLabel) {
        this.entryLabel = entryLabel;
    }

    public AbstractInsnNode first() {
        return instructions.isEmpty() ? null : instructions.get(0);
    }

    public AbstractInsnNode last() {
        return instructions.isEmpty() ? null : instructions.get(instructions.size() - 1);
    }

    /** The last real bytecode instruction (skipping labels, frames and line numbers), or {@code null}. */
    public AbstractInsnNode lastInsn() {
        for (int i = instructions.size() - 1; i >= 0; i--) {
            AbstractInsnNode insn = instructions.get(i);
            if (insn.getOpcode() >= 0)
                return insn;
        }
        return null;
    }

    void link(BasicBlock successor) {
        if (!successors.contains(successor))
            successors.add(successor);
        if (!successor.predecessors.contains(this))
            successor.predecessors.add(this);
    }

    @Override
    public String toString() {
        return "B" + id + "(" + instructions.size() + " insns, -> "
                + successors.size() + " succ, <- " + predecessors.size() + " pred)";
    }
}
