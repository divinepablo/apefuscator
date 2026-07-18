package me.divine.apefuscator.utils;

import me.divine.apefuscator.Apefuscator;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.ClassNode;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * Loads the helper classes bundled in {@code runtime.jar} (built from the
 * {@code runtime} source set) and injects them, on demand, into the
 * obfuscator's class map — so they are written into (and, where safe,
 * obfuscated alongside) the output jar.
 *
 * <p>Replaces hand-assembling runtime helpers in ASM: write them as plain Java,
 * let Gradle compile them, and stamp the compiled {@link ClassNode} into the
 * target here.
 *
 * <p>Each transformer injects only the helper it needs via {@link #ensure} and
 * must skip that helper in its own pass when the pass would rewrite the very
 * primitive the helper implements (see the {@code SKIP_*} sets): the string
 * decryptor can't have its own strings encrypted, and the invokedynamic
 * bootstrapper can't have its own calls turned into invokedynamic (it would
 * recurse trying to bootstrap itself).
 */
public final class RuntimeInjector {

    /** Classpath location of the embedded runtime jar (added by processResources). */
    public static final String RUNTIME_JAR = "/runtime.jar";

    /** Internal name of the string decryptor and the keyed method string call sites point at. */
    public static final String DECRYPTOR_OWNER = "runtime/StringDecryptor";
    public static final String DECRYPTOR_METHOD = "decrypt";
    public static final String DECRYPTOR_DESC = "(Ljava/lang/String;I)Ljava/lang/String;";

    /** Internal name of the invokedynamic bootstrap method holder. */
    public static final String BOOTSTRAP_OWNER = "runtime/Bootstrapper";

    /** Runtime helpers a given pass must NOT process (they implement that pass's primitive). */
    public static final Set<String> SKIP_STRING_ENCRYPTION = Set.of(DECRYPTOR_OWNER);
    public static final Set<String> SKIP_INVOKEDYNAMIC = Set.of(BOOTSTRAP_OWNER, DECRYPTOR_OWNER);

    /** Parsed contents of runtime.jar, loaded once and reused across {@link #ensure} calls. */
    private static Map<String, ClassNode> runtimeClasses;

    private RuntimeInjector() {
    }

    /**
     * Injects the runtime helper named {@code internalName} into the target's
     * class map if it is not already present, and returns it. Idempotent: the
     * helper is parsed from runtime.jar at most once and injected at most once.
     */
    public static ClassNode ensure(Apefuscator obfuscator, String internalName) {
        ClassNode present = obfuscator.getClassMap().get(internalName);
        if (present != null)
            return present;

        ClassNode node = runtimeClasses().get(internalName);
        if (node == null)
            throw new IllegalStateException(internalName + " is not in " + RUNTIME_JAR);

        obfuscator.getClassMap().put(internalName, node);
        return node;
    }

    private static Map<String, ClassNode> runtimeClasses() {
        if (runtimeClasses == null) {
            Map<String, ClassNode> map = new HashMap<>();
            for (ClassNode node : loadRuntimeClasses())
                map.put(node.name, node);
            runtimeClasses = map;
        }
        return runtimeClasses;
    }

    /**
     * Reads every {@code .class} entry from the embedded runtime jar into a
     * {@link ClassNode}. Read with flags {@code 0} so the compiled stack-map
     * frames survive a round-trip through a {@code ClassWriter(0)} on save.
     */
    public static List<ClassNode> loadRuntimeClasses() {
        List<ClassNode> nodes = new ArrayList<>();

        try (InputStream in = RuntimeInjector.class.getResourceAsStream(RUNTIME_JAR)) {
            if (in == null)
                throw new IllegalStateException(RUNTIME_JAR + " not found on classpath (did the build package it?)");

            try (ZipInputStream zip = new ZipInputStream(in)) {
                ZipEntry entry;
                while ((entry = zip.getNextEntry()) != null) {
                    if (!entry.getName().endsWith(".class"))
                        continue;

                    ClassNode node = new ClassNode();
                    new ClassReader(zip.readAllBytes()).accept(node, 0);
                    nodes.add(node);
                }
            }
        } catch (Exception e) {
            throw new RuntimeException("Failed to load " + RUNTIME_JAR, e);
        }

        return nodes;
    }
}
