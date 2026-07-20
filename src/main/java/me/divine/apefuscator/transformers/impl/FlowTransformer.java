package me.divine.apefuscator.transformers.impl;

import me.divine.apefuscator.Apefuscator;
import me.divine.apefuscator.flow.BasicBlock;
import me.divine.apefuscator.flow.ControlFlowGraph;
import me.divine.apefuscator.transformers.Transformer;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.*;
import org.objectweb.asm.tree.analysis.Analyzer;
import org.objectweb.asm.tree.analysis.AnalyzerException;
import org.objectweb.asm.tree.analysis.BasicInterpreter;
import org.objectweb.asm.tree.analysis.BasicValue;
import org.objectweb.asm.tree.analysis.Frame;

import java.util.*;

public class FlowTransformer extends Transformer implements Opcodes {

    private final int LEVEL = 1;
    private Logger LOGGER = LogManager.getLogger(FlowTransformer.class);
    private Locals currentLocals = null;
    private int flowMask = 0b0000;
    public static int FLATTEN = 0b0001;
    public static int TRYCATCH = 0b0010;
    public static int OPAQUE = 0b0100;

    public FlowTransformer() {
        this(FLATTEN | TRYCATCH | OPAQUE);
    }
    public FlowTransformer(int mask) {
        super("Flow", "weird thing");
        this.flowMask = mask;
    }

    Map<LabelNode, AbstractInsnNode> mapLabelTargets(InsnList insns) {
        Map<LabelNode, AbstractInsnNode> target = new HashMap<>();
        List<LabelNode> pending = new ArrayList<>();
        for (AbstractInsnNode in = insns.getFirst(); in != null; in = in.getNext()) {
            if (in instanceof LabelNode) pending.add(((LabelNode) in));
            else if (in.getOpcode() >= 0) {            // real instruction
                for (LabelNode l : pending) target.put(l, in);
                pending.clear();
            }
        }
        return target;
    }

    private InsnList randomError(Apefuscator apefuscator) {
        InsnList insnList = new InsnList();

//        int choice = apefuscator.getRandom().nextInt(3);
        int choice = 3;

        switch (choice) {
            case 0: {
                insnList.add(new IntInsnNode(Opcodes.BIPUSH, apefuscator.getRandom().nextInt(-0xFF, -1)));
                insnList.add(new IntInsnNode(Opcodes.NEWARRAY, Opcodes.T_INT));
                insnList.add(new VarInsnNode(Opcodes.ASTORE, currentLocals.alloc(1)));
                break;
            }
            case 1: {
                insnList.add(new InsnNode(Opcodes.ACONST_NULL));
                int alloc = currentLocals.alloc(1);
                int alloc2 = currentLocals.alloc(1);
                insnList.add(new VarInsnNode(Opcodes.ASTORE, alloc));
                insnList.add(new VarInsnNode(Opcodes.ALOAD, alloc));
                insnList.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, "java/lang/String", "length", "()I"));
                insnList.add(new VarInsnNode(Opcodes.ISTORE, alloc2));
                break;
            }
//            case 2: {
//                int alloc = currentLocals.alloc(1);
//                int alloc2 = currentLocals.alloc(1);
//                insnList.add(new IntInsnNode(Opcodes.BIPUSH, apefuscator.getRandom().nextInt(1000)));
//                insnList.add(new VarInsnNode(Opcodes.ISTORE, alloc));
//                insnList.add(new InsnNode(Opcodes.ICONST_0));
//                insnList.add(new VarInsnNode(Opcodes.ISTORE, alloc2));
//                insnList.add(new VarInsnNode(Opcodes.ILOAD, alloc));
//                insnList.add(new VarInsnNode(Opcodes.ILOAD, alloc2));
//                insnList.add(new InsnNode(Opcodes.IDIV));
//                insnList.add(new VarInsnNode(Opcodes.ISTORE, currentLocals.alloc(1)));
//                break;
//            }
            case 2: {

                insnList.add(new InsnNode(Opcodes.ICONST_1));
                insnList.add(new IntInsnNode(Opcodes.NEWARRAY, Opcodes.T_INT));
                int alloc = currentLocals.alloc(1);
                insnList.add(new VarInsnNode(Opcodes.ASTORE, alloc));
                insnList.add(new VarInsnNode(Opcodes.ALOAD, alloc));
                insnList.add(new IntInsnNode(Opcodes.BIPUSH, apefuscator.getRandom().nextInt(1000)));
                insnList.add(new InsnNode(Opcodes.IALOAD));
                insnList.add(new VarInsnNode(Opcodes.ISTORE, currentLocals.alloc(1))); // IALOAD yields an int

                break;
            }
            case 3:
                insnList.add(new InsnNode(Opcodes.ACONST_NULL));
                insnList.add(new InsnNode(Opcodes.ATHROW));
                break;

        }

        return insnList;
    }

    private InsnList randomSlop(Apefuscator apefuscator) {
        // Assuming 'methodNode' is the MethodNode you are adding to
// Locals locals = new Locals(methodNode);

// Allocate local variables (note size 2 for doubles)
        int var1 = currentLocals.alloc(1); // int
        int var2 = currentLocals.alloc(1); // int
        int var3 = currentLocals.alloc(1); // int[][]
        int var4 = currentLocals.alloc(1); // Random
        int var5 = currentLocals.alloc(1); // int (loop counter i)
        int var6 = currentLocals.alloc(1); // int (loop counter j)
        int var7 = currentLocals.alloc(2); // double
        int var9 = currentLocals.alloc(2); // double

        InsnList insnList = new InsnList();

        insnList.add(new IntInsnNode(SIPUSH, 800));
        insnList.add(new VarInsnNode(ISTORE, var1));
        insnList.add(new IntInsnNode(SIPUSH, 400));
        insnList.add(new VarInsnNode(ISTORE, var2));
        insnList.add(new VarInsnNode(ILOAD, var1));
        insnList.add(new VarInsnNode(ILOAD, var2));
        insnList.add(new MultiANewArrayInsnNode("[[I", 2));
        insnList.add(new VarInsnNode(ASTORE, var3));
        insnList.add(new TypeInsnNode(NEW, "java/util/Random"));
        insnList.add(new InsnNode(DUP));
// Used L/D literals instead of deprecated new Long/new Double
        insnList.add(new LdcInsnNode(42L));
        insnList.add(new MethodInsnNode(INVOKESPECIAL, "java/util/Random", "<init>", "(J)V", false));
        insnList.add(new VarInsnNode(ASTORE, var4));
        insnList.add(new InsnNode(ICONST_0));
        insnList.add(new VarInsnNode(ISTORE, var5));
        LabelNode label0 = new LabelNode();
        insnList.add(label0);
        insnList.add(new VarInsnNode(ILOAD, var5));
        insnList.add(new VarInsnNode(ILOAD, var1));
        LabelNode label1 = new LabelNode();
        insnList.add(new JumpInsnNode(IF_ICMPGE, label1));
        insnList.add(new InsnNode(ICONST_0));
        insnList.add(new VarInsnNode(ISTORE, var6));
        LabelNode label2 = new LabelNode();
        insnList.add(label2);
        insnList.add(new VarInsnNode(ILOAD, var6));
        insnList.add(new VarInsnNode(ILOAD, var2));
        LabelNode label3 = new LabelNode();
        insnList.add(new JumpInsnNode(IF_ICMPGE, label3));
        insnList.add(new VarInsnNode(ILOAD, var5));
        insnList.add(new InsnNode(I2D));
        insnList.add(new LdcInsnNode(0.05D));
        insnList.add(new InsnNode(DMUL));
        insnList.add(new MethodInsnNode(INVOKESTATIC, "java/lang/Math", "sin", "(D)D", false));
        insnList.add(new LdcInsnNode(50.0D));
        insnList.add(new InsnNode(DMUL));
        insnList.add(new VarInsnNode(ILOAD, var5));
        insnList.add(new InsnNode(I2D));
        insnList.add(new LdcInsnNode(0.02D));
        insnList.add(new InsnNode(DMUL));
        insnList.add(new MethodInsnNode(INVOKESTATIC, "java/lang/Math", "cos", "(D)D", false));
        insnList.add(new LdcInsnNode(20.0D));
        insnList.add(new InsnNode(DMUL));
        insnList.add(new InsnNode(DADD));
        insnList.add(new VarInsnNode(DSTORE, var7));
        insnList.add(new VarInsnNode(ILOAD, var5));
        insnList.add(new InsnNode(I2D));
        insnList.add(new LdcInsnNode(0.1D));
        insnList.add(new InsnNode(DMUL));
        insnList.add(new VarInsnNode(ILOAD, var6));
        insnList.add(new InsnNode(I2D));
        insnList.add(new LdcInsnNode(0.1D));
        insnList.add(new InsnNode(DMUL));
        insnList.add(new InsnNode(DADD));
        insnList.add(new MethodInsnNode(INVOKESTATIC, "java/lang/Math", "sin", "(D)D", false));
        insnList.add(new LdcInsnNode(100.0D));
        insnList.add(new InsnNode(DMUL));
        insnList.add(new VarInsnNode(DSTORE, var9));
        insnList.add(new VarInsnNode(ILOAD, var6));
        insnList.add(new InsnNode(I2D));
        insnList.add(new VarInsnNode(ILOAD, var2));
        insnList.add(new InsnNode(ICONST_2));
        insnList.add(new InsnNode(IDIV));
        insnList.add(new InsnNode(I2D));
        insnList.add(new VarInsnNode(DLOAD, var7));
        insnList.add(new InsnNode(DADD));
        insnList.add(new InsnNode(DCMPL));
        LabelNode label4 = new LabelNode();
        insnList.add(new JumpInsnNode(IFLE, label4));
        insnList.add(new VarInsnNode(ILOAD, var6));
        insnList.add(new InsnNode(I2D));
        insnList.add(new VarInsnNode(ILOAD, var2));
        insnList.add(new InsnNode(ICONST_2));
        insnList.add(new InsnNode(IDIV));
        insnList.add(new InsnNode(I2D));
        insnList.add(new VarInsnNode(DLOAD, var7));
        insnList.add(new InsnNode(DADD));
        insnList.add(new LdcInsnNode(15.0D));
        insnList.add(new InsnNode(DADD));
        insnList.add(new InsnNode(DCMPG));
        insnList.add(new JumpInsnNode(IFGE, label4));
        insnList.add(new VarInsnNode(ALOAD, var3));
        insnList.add(new VarInsnNode(ILOAD, var5));
        insnList.add(new InsnNode(AALOAD));
        insnList.add(new VarInsnNode(ILOAD, var6));
        insnList.add(new InsnNode(ICONST_1));
        insnList.add(new InsnNode(IASTORE));
        LabelNode label5 = new LabelNode();
        insnList.add(new JumpInsnNode(GOTO, label5));
        insnList.add(label4);
        insnList.add(new VarInsnNode(DLOAD, var9));
        insnList.add(new LdcInsnNode(85.0D));
        insnList.add(new InsnNode(DCMPL));
        insnList.add(new JumpInsnNode(IFLE, label5));
        insnList.add(new VarInsnNode(ILOAD, var6));
        insnList.add(new InsnNode(I2D));
        insnList.add(new VarInsnNode(ILOAD, var2));
        insnList.add(new InsnNode(ICONST_2));
        insnList.add(new InsnNode(IDIV));
        insnList.add(new InsnNode(I2D));
        insnList.add(new VarInsnNode(DLOAD, var7));
        insnList.add(new InsnNode(DADD));
        insnList.add(new LdcInsnNode(10.0D));
        insnList.add(new InsnNode(DSUB));
        insnList.add(new InsnNode(DCMPL));
        insnList.add(new JumpInsnNode(IFLE, label5));
        insnList.add(new VarInsnNode(ALOAD, var3));
        insnList.add(new VarInsnNode(ILOAD, var5));
        insnList.add(new InsnNode(AALOAD));
        insnList.add(new VarInsnNode(ILOAD, var6));
        insnList.add(new InsnNode(ICONST_2));
        insnList.add(new InsnNode(IASTORE));
        insnList.add(label5);
        insnList.add(new IincInsnNode(var6, 1));
        insnList.add(new JumpInsnNode(GOTO, label2));
        insnList.add(label3);
        insnList.add(new IincInsnNode(var5, 1));
        insnList.add(new JumpInsnNode(GOTO, label0));
        insnList.add(label1);

        // IMPORTANT: Commit the new local count after insertion
        // locals.commit(methodNode);
        return insnList;
    }

    @Override
    public void transform(Apefuscator obfuscator) {

        if ((flowMask & OPAQUE) != 0) {
            injectOpaquePredicate(obfuscator);
        }

        obfuscator.classes().forEach(classNode ->
        classNode.methods.forEach(methodNode -> {
            if ((methodNode.access & (ACC_ABSTRACT | ACC_NATIVE)) != 0) return;
            if (methodNode.instructions.size() == 0) return;


            currentLocals = new Locals(methodNode); // reset per method so allocs don't collide


            ControlFlowGraph cfg = ControlFlowGraph.build(methodNode);


            if ((flowMask & FLATTEN) != 0)
                flatten(obfuscator, classNode, methodNode, cfg);


            cfg = ControlFlowGraph.build(methodNode);
            if ((flowMask & TRYCATCH) != 0)
                tryCatchSpam(obfuscator, classNode, methodNode, cfg);

            currentLocals.commit(methodNode);
        }));
    }

    private void flatten(Apefuscator obfuscator, ClassNode classNode, MethodNode methodNode, ControlFlowGraph cfg) {
        if (methodNode.name.equals("<init>") || methodNode.name.equals("<clinit>")) return;
        if (!methodNode.tryCatchBlocks.isEmpty()) return; // exception ranges unsupported here

        // Drop unreachable trailing label-only blocks (the method-end label most methods carry): they have
        // no real instruction and no successor, and would otherwise abort flattening for no reason.
        List<BasicBlock> blocks = new ArrayList<>();
        for (BasicBlock b : cfg.blocks())
            if (!(b.lastInsn() == null && b.successors().isEmpty()))
                blocks.add(b);
        if (blocks.size() < 2) return;

        Map<LabelNode, BasicBlock> labelToBlock = new IdentityHashMap<>();
        for (BasicBlock b : blocks)
            if (b.entryLabel() != null) labelToBlock.put(b.entryLabel(), b);

        // Validate before mutating: resolvable branch targets and every non-returning block has a
        // successor. If anything is off, leave the method alone rather than half-rewrite it.
        for (BasicBlock b : blocks) {
            if (b.first() == null) return;
            AbstractInsnNode term = b.lastInsn();
            int op = term == null ? -1 : term.getOpcode();
            boolean exits = term != null && ((op >= IRETURN && op <= RETURN) || op == ATHROW);
            if (!exits && b.successors().isEmpty()) return;
            if (term instanceof JumpInsnNode) {
                if (labelToBlock.get(((JumpInsnNode) term).label) == null) return;
            } else if (term instanceof TableSwitchInsnNode) {
                TableSwitchInsnNode ts = (TableSwitchInsnNode) term;
                if (labelToBlock.get(ts.dflt) == null) return;
                for (LabelNode l : ts.labels) if (labelToBlock.get(l) == null) return;
            } else if (term instanceof LookupSwitchInsnNode) {
                LookupSwitchInsnNode ls = (LookupSwitchInsnNode) term;
                if (labelToBlock.get(ls.dflt) == null) return;
                for (LabelNode l : ls.labels) if (labelToBlock.get(l) == null) return;
            }
        }

        // The local-variable table references labels we drop/relocate, and flattening destroys the
        // original scoping anyway — strip it so the dropped trailing labels leave no dangling references.
        methodNode.localVariables = null;

        // Assign a distinct random state and a case label to each block.
        Map<BasicBlock, Integer> stateOf = new IdentityHashMap<>();
        Map<BasicBlock, LabelNode> caseOf = new IdentityHashMap<>();
        Set<Integer> used = new HashSet<>();
        for (BasicBlock b : blocks) {
            int key;
            do { key = obfuscator.getRandom().nextInt(); } while (!used.add(key));
            stateOf.put(b, key);
            caseOf.put(b, new LabelNode());
        }

        // Dispatch switch: keys sorted ascending (required by LOOKUPSWITCH), parallel with case labels.
        List<BasicBlock> sorted = new ArrayList<>(blocks);
        sorted.sort(Comparator.comparingInt(stateOf::get));
        int[] keys = new int[sorted.size()];
        LabelNode[] caseLabels = new LabelNode[sorted.size()];
        for (int i = 0; i < sorted.size(); i++) {
            keys[i] = stateOf.get(sorted.get(i));
            caseLabels[i] = caseOf.get(sorted.get(i));
        }

        int stateVar = currentLocals.alloc(1);
        LabelNode dispatch = new LabelNode();
        LabelNode dfault = new LabelNode();

        InsnList body = new InsnList();
        body.add(new LdcInsnNode(stateOf.get(cfg.entryBlock()))); // start at the entry block's state
        body.add(new VarInsnNode(ISTORE, stateVar));
        body.add(dispatch);
        body.add(new VarInsnNode(ILOAD, stateVar));
        body.add(new LookupSwitchInsnNode(dfault, keys, caseLabels));

        for (BasicBlock b : sorted) {
            body.add(caseOf.get(b));
            AbstractInsnNode term = b.lastInsn();
            for (AbstractInsnNode n : new ArrayList<>(b.instructions())) {
                if (n == term) continue; // terminator handled separately
                methodNode.instructions.remove(n);
                body.add(n);
            }
            emitTerminator(body, b, term, labelToBlock, stateOf, stateVar, dispatch, methodNode);
        }

        body.add(dfault);
        body.add(new InsnNode(ACONST_NULL));
        body.add(new InsnNode(ATHROW));

        methodNode.instructions = body;
    }

    /** Rewrites block {@code b}'s terminator into state assignment(s) + goto dispatch (or leaves exits). */
    private void emitTerminator(InsnList body, BasicBlock b, AbstractInsnNode term,
                                Map<LabelNode, BasicBlock> labelToBlock, Map<BasicBlock, Integer> stateOf,
                                int stateVar, LabelNode dispatch, MethodNode methodNode) {
        if (term == null) { // pure fall-through block
            emitGoto(body, b.successors().get(0), stateOf, stateVar, dispatch);
            return;
        }
        methodNode.instructions.remove(term);
        int op = term.getOpcode();
        if (op == GOTO) {
            emitGoto(body, labelToBlock.get(((JumpInsnNode) term).label), stateOf, stateVar, dispatch);
        } else if (term instanceof JumpInsnNode) { // conditional branch
            JumpInsnNode jin = (JumpInsnNode) term;
            BasicBlock target = labelToBlock.get(jin.label);
            BasicBlock fall = otherSuccessor(b, target);
            LabelNode taken = new LabelNode();
            jin.label = taken;                                      // condition-true path
            body.add(jin);
            emitGoto(body, fall, stateOf, stateVar, dispatch);      // condition false: fall-through
            body.add(taken);
            emitGoto(body, target, stateOf, stateVar, dispatch);    // condition true: jump target
        } else if (term instanceof TableSwitchInsnNode || term instanceof LookupSwitchInsnNode) {
            emitSwitch(body, term, labelToBlock, stateOf, stateVar, dispatch);
        } else if ((op >= IRETURN && op <= RETURN) || op == ATHROW) {
            body.add(term); // exits the method; leave as-is
        } else {
            body.add(term); // ordinary instruction, then fall through
            emitGoto(body, b.successors().get(0), stateOf, stateVar, dispatch);
        }
    }

    /** Retargets each switch case to a stub that sets the target block's state and jumps to dispatch. */
    private void emitSwitch(InsnList body, AbstractInsnNode term, Map<LabelNode, BasicBlock> labelToBlock,
                            Map<BasicBlock, Integer> stateOf, int stateVar, LabelNode dispatch) {
        Map<LabelNode, LabelNode> stubs = new IdentityHashMap<>();
        if (term instanceof LookupSwitchInsnNode) {
            LookupSwitchInsnNode ls = (LookupSwitchInsnNode) term;
            ls.dflt = stubs.computeIfAbsent(ls.dflt, k -> new LabelNode());
            for (int i = 0; i < ls.labels.size(); i++)
                ls.labels.set(i, stubs.computeIfAbsent(ls.labels.get(i), k -> new LabelNode()));
        } else {
            TableSwitchInsnNode ts = (TableSwitchInsnNode) term;
            ts.dflt = stubs.computeIfAbsent(ts.dflt, k -> new LabelNode());
            for (int i = 0; i < ts.labels.size(); i++)
                ts.labels.set(i, stubs.computeIfAbsent(ts.labels.get(i), k -> new LabelNode()));
        }
        body.add(term);
        for (Map.Entry<LabelNode, LabelNode> e : stubs.entrySet()) {
            body.add(e.getValue());
            emitGoto(body, labelToBlock.get(e.getKey()), stateOf, stateVar, dispatch);
        }
    }

    private void emitGoto(InsnList body, BasicBlock target, Map<BasicBlock, Integer> stateOf,
                          int stateVar, LabelNode dispatch) {
        body.add(new LdcInsnNode(stateOf.get(target))); // LDC handles arbitrary int state values
        body.add(new VarInsnNode(ISTORE, stateVar));
        body.add(new JumpInsnNode(GOTO, dispatch));
    }

    private BasicBlock otherSuccessor(BasicBlock b, BasicBlock target) {
        for (BasicBlock s : b.successors())
            if (s != target) return s;
        return target; // conditional whose branch target is also its fall-through
    }

    private void tryCatchSpam(Apefuscator obfuscator, ClassNode classNode, MethodNode methodNode, ControlFlowGraph cfg) {

        if (methodNode.name.equals("<init>") || methodNode.name.equals("<clinit>")) return;
        Set<AbstractInsnNode> stackEmptyEntries = stackEmptyInsns(classNode.name, methodNode);
        if (stackEmptyEntries == null) return; // couldn't analyse the method; leave it untouched

        cfg.blocks().forEach(basicBlock -> {
            if (basicBlock.successors().isEmpty() || basicBlock.entryLabel() == null)
                return;
            if (!stackEmptyEntries.contains(basicBlock.entryLabel()))
                return; // entry has operands on the stack; can't survive an exception handler

            LabelNode entry = basicBlock.entryLabel(); // all predecessors already target this
            LabelNode handler = new LabelNode();

            InsnList trampoline = new InsnList();
            trampoline.add(randomError(obfuscator)); // flavour junk; if it throws early, same handler
            trampoline.add(handler);
            trampoline.add(new InsnNode(POP));
            methodNode.instructions.insert(entry, trampoline); // after entry, before the real code

            methodNode.tryCatchBlocks.add(
                    new TryCatchBlockNode(entry, handler, handler, "java/lang/Throwable"));
        });
    }

    /**
     * Runs a stack-height analysis and returns the set of {@link LabelNode}s reached with an empty operand
     * stack. Returns {@code null} if the method can't be analysed (in which case it should be left alone).
     * Computed against the current instruction list, so call it before mutating.
     */
    private Set<AbstractInsnNode> stackEmptyInsns(String owner, MethodNode methodNode) {
        // Injection (opaque predicate, randomSlop) grows the operand stack without updating maxStack, and
        // the Analyzer enforces maxStack. Give it a safe over-estimate (stack slots can't exceed twice the
        // instruction count); COMPUTE_FRAMES recomputes the real maxStack at save time regardless.
        methodNode.maxStack = Math.max(methodNode.maxStack, 2 * methodNode.instructions.size() + 16);

        Frame<BasicValue>[] frames;
        try {
            frames = new Analyzer<>(new BasicInterpreter()).analyze(owner, methodNode);
        } catch (AnalyzerException e) {
            return null;
        }
        Set<AbstractInsnNode> result = Collections.newSetFromMap(new IdentityHashMap<>());
        int i = 0;
        for (AbstractInsnNode insn = methodNode.instructions.getFirst(); insn != null; insn = insn.getNext(), i++) {
            if (frames[i] != null && frames[i].getStackSize() == 0)
                result.add(insn);
        }
        return result;
    }

    /**
     * WIP opaque-predicate + bogus-flow injection (guarded by {@code (y*y+y) % 2 == 0}, always true).
     * Retained from the previous pass; not wired into {@link #transform} yet — the CFG is the foundation
     * this will build on next.
     */
    @SuppressWarnings("unused")
    private void injectOpaquePredicate(Apefuscator obfuscator) {
        obfuscator.classes().forEach(classNode -> {
            String opaqueName = "oppyea";
            classNode.fields.add(new FieldNode(Opcodes.ACC_PRIVATE | Opcodes.ACC_STATIC, opaqueName, "I", null, (int) (Math.random() * 0x1000)));
            classNode.methods.forEach(methodNode -> {
                if ((methodNode.access & (ACC_ABSTRACT | ACC_NATIVE)) != 0) return;
                if (methodNode.instructions.size() == 0) return;
//                int nextLocal = methodNode.maxLocals;
                currentLocals = new Locals(methodNode);
                InsnList opaque = new InsnList();
                LabelNode whenTrue = new LabelNode();
                opaque.add(new FieldInsnNode(GETSTATIC, classNode.name, opaqueName, "I"));
                opaque.add(new FieldInsnNode(GETSTATIC, classNode.name, opaqueName, "I"));
                opaque.add(new InsnNode(IMUL));
                opaque.add(new FieldInsnNode(GETSTATIC, classNode.name, opaqueName, "I"));
                opaque.add(new InsnNode(IADD));                 // y*y + y
                opaque.add(new InsnNode(ICONST_2));
                opaque.add(new InsnNode(IREM));
                opaque.add(new JumpInsnNode(IFEQ, whenTrue));   // (y*y+y) % 2 == 0, always
                opaque.add(randomSlop(obfuscator));
                opaque.add(whenTrue);
                methodNode.instructions.insert(opaque);
                currentLocals.commit(methodNode); // record randomSlop's locals in maxLocals
            });
        });
    }

    final class Locals {
        private int next;
        Locals(MethodNode m) { this.next = m.maxLocals; }
        int alloc(int size) { int s = next; next += size; return s; }   // size 2 for long/double
        void commit(MethodNode m) { m.maxLocals = Math.max(m.maxLocals, next); }
    }
}
