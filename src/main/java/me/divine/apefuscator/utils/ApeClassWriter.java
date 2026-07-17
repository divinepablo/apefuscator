package me.divine.apefuscator.utils;

import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.tree.ClassNode;

import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * A {@link ClassWriter} that can recompute stack-map frames ({@code COMPUTE_FRAMES})
 * without loading classes off the runtime classpath.
 *
 * <p>The default {@code getCommonSuperClass} resolves types with {@code Class.forName},
 * which throws for the classes inside the jar being obfuscated (they are not on our
 * classpath). This implementation resolves the type hierarchy from the in-memory
 * {@code ClassNode} map first, falls back to the runtime for JDK types, and finally
 * degrades to {@code java/lang/Object} so frame computation never crashes.</p>
 */
public class ApeClassWriter extends ClassWriter {

    private static final String OBJECT = "java/lang/Object";

    private final Map<String, ClassNode> classes;

    public ApeClassWriter(int flags, Map<String, ClassNode> classes) {
        super(flags);
        this.classes = classes;
    }

    @Override
    protected String getCommonSuperClass(String type1, String type2) {
        if (type1.equals(type2)) {
            return type1;
        }
        if (OBJECT.equals(type1) || OBJECT.equals(type2)) {
            return OBJECT;
        }

        // Collect the superclass chain of type1 (including itself).
        Set<String> supers = new HashSet<>();
        String current = type1;
        while (current != null) {
            supers.add(current);
            current = superOf(current);
        }

        // Walk type2's chain until we meet the first shared ancestor.
        current = type2;
        while (current != null) {
            if (supers.contains(current)) {
                return current;
            }
            current = superOf(current);
        }

        return OBJECT;
    }

    /**
     * Returns the internal name of the direct superclass of {@code type}, or {@code null}
     * once {@code java/lang/Object} (or an unresolvable type) is reached.
     */
    private String superOf(String type) {
        if (type == null || OBJECT.equals(type)) {
            return null;
        }

        ClassNode node = classes.get(type);
        if (node != null) {
            return node.superName; // null only for Object / malformed, which ends the walk
        }

        // Not part of the jar: resolve JDK / classpath types at runtime.
        try {
            Class<?> clazz = Class.forName(type.replace('/', '.'), false, getClass().getClassLoader());
            if (clazz.isInterface()) {
                return OBJECT;
            }
            Class<?> superClass = clazz.getSuperclass();
            return superClass == null ? null : superClass.getName().replace('.', '/');
        } catch (Throwable t) {
            // Unknown type (e.g. a provided-scope dependency not in the jar). Treat as Object
            // so frame computation degrades gracefully instead of throwing mid-write.
            return OBJECT;
        }
    }
}
