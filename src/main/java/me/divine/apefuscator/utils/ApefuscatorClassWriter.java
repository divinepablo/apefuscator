package me.divine.apefuscator.utils;

import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.tree.ClassNode;

import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/**
 * A {@link ClassWriter} whose {@link #getCommonSuperClass(String, String)} resolves types against the
 * obfuscator's in-memory {@link ClassNode} map first, only falling back to the runtime classpath for
 * types we don't own (JDK / library classes).
 * <p>
 * This is what makes {@link ClassWriter#COMPUTE_FRAMES} usable in an obfuscation pipeline: the default
 * implementation resolves supertypes with {@link Class#forName}, which fails for classes that only exist
 * in the jar being processed (or under a renamed name). Frame computation needs a correct common
 * supertype at every control-flow join, so a bad resolver produces {@code VerifyError}s at load time.
 */
public final class ApefuscatorClassWriter extends ClassWriter {

    private static final String OBJECT = "java/lang/Object";

    private final Map<String, ClassNode> classMap;

    public ApefuscatorClassWriter(int flags, Map<String, ClassNode> classMap) {
        super(flags);
        this.classMap = classMap;
    }

    @Override
    protected String getCommonSuperClass(String type1, String type2) {
        if (type1.equals(type2))
            return type1;
        if (OBJECT.equals(type1) || OBJECT.equals(type2))
            return OBJECT;

        // Collect the superclass chain of type1 (inclusive), then walk type2's chain until we hit one.
        // Only superclasses are considered (interfaces merge to Object), matching ASM's default semantics.
        Set<String> supers = new LinkedHashSet<>();
        for (String t = type1; t != null && supers.add(t); t = getSuperName(t)) {
            // supers.add returns false on a cycle, terminating the loop.
        }

        Set<String> visited = new LinkedHashSet<>();
        for (String t = type2; t != null && visited.add(t); t = getSuperName(t)) {
            if (supers.contains(t))
                return t;
        }

        return OBJECT;
    }

    /**
     * Returns the internal name of {@code type}'s superclass, or {@code null} for {@code java/lang/Object}
     * and unresolvable types. In-memory classes win; everything else is resolved reflectively.
     */
    private String getSuperName(String type) {
        if (type == null || OBJECT.equals(type))
            return null;

        ClassNode node = classMap.get(type);
        if (node != null)
            return node.superName; // null for Object; interfaces carry "java/lang/Object"

        try {
            Class<?> c = Class.forName(type.replace('/', '.'), false, getClass().getClassLoader());
            if (c.isInterface())
                return OBJECT;
            Class<?> superClass = c.getSuperclass();
            return superClass == null ? null : superClass.getName().replace('.', '/');
        } catch (Throwable t) {
            // Type isn't on our classpath and isn't one of ours: degrade to Object rather than crash.
            // This can widen a frame but never produces invalid bytecode.
            return OBJECT;
        }
    }
}
