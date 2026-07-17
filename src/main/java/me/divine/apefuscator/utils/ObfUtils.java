package me.divine.apefuscator.utils;

import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.LabelNode;
import org.objectweb.asm.tree.MethodNode;

import java.util.Random;

/**
 * Shared helpers for the obfuscation transformers: a seeded RNG, junk-name
 * generation, method-eligibility checks, and opaque predicates.
 */
public final class ObfUtils implements Opcodes {

    /** Seeded so builds are reproducible; change the seed to reshuffle output. */
    public static final Random RANDOM = new Random(0xA9EF1337L);

    /** Keep transformed methods well under the 64 KB / 65535-instruction JVM ceiling. */
    public static final int MAX_METHOD_INSNS = 8000;

    private static final String[] WORDS = {
            "il", "lil", "lli", "ill", "l1l", "i1i", "ll1", "l1i", "i11", "l11"
    };

    private ObfUtils() {
    }

    public static String randomName(int length) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < length; i++) {
            sb.append(WORDS[RANDOM.nextInt(WORDS.length)]);
        }
        return sb.toString();
    }

    /**
     * True when a method has a real, rewritable body of a safe size.
     * Skips abstract / native methods (no body) and oversized methods.
     */
    public static boolean canTransform(MethodNode method) {
        if ((method.access & (ACC_ABSTRACT | ACC_NATIVE)) != 0) {
            return false;
        }
        if (method.instructions == null || method.instructions.size() == 0) {
            return false;
        }
        return method.instructions.size() <= MAX_METHOD_INSNS;
    }

    /**
     * Emits an opaque, always-true jump to {@code target} that a naive static
     * deobfuscator cannot constant-fold: for any int {@code x}, {@code x * (x + 1)}
     * is even, so {@code (x * (x + 1)) % 2 == 0} always holds. The {@code x} is
     * produced by {@code seed}, which should be a value the analyzer cannot resolve
     * statically (a field load, a hash, a method argument, ...).
     */
    public static InsnList alwaysJump(InsnList seed, LabelNode target) {
        InsnList list = new InsnList();
        list.add(seed);              // ... x
        list.add(new InsnNode(DUP)); // ... x x
        list.add(new InsnNode(ICONST_1));
        list.add(new InsnNode(IADD)); // ... x (x+1)
        list.add(new InsnNode(IMUL)); // ... x*(x+1)
        list.add(new InsnNode(ICONST_2));
        list.add(new InsnNode(IREM)); // ... (x*(x+1))%2  == 0
        list.add(new JumpInsnNode(IFEQ, target));
        return list;
    }
}
