package me.divine.apefuscator.utils;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.analysis.Analyzer;
import org.objectweb.asm.tree.analysis.AnalyzerException;
import org.objectweb.asm.tree.analysis.BasicValue;
import org.objectweb.asm.tree.analysis.Frame;
import org.objectweb.asm.tree.analysis.SimpleVerifier;
import org.objectweb.asm.util.Textifier;
import org.objectweb.asm.util.TraceMethodVisitor;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Verifies a class's bytecode with ASM's {@link Analyzer}/{@link SimpleVerifier} and, on failure, dumps a
 * human-readable trace of every instruction annotated with the local-variable and operand-stack frame that
 * held at that point (the same "bytecode with stack" listing produced by
 * {@link org.objectweb.asm.util.CheckClassAdapter}).
 * <p>
 * The verifier is class-map aware: like {@link ApefuscatorClassWriter}, it resolves supertypes/interfaces
 * against the obfuscator's in-memory {@link ClassNode} map before falling back to the runtime classpath.
 * Without this, verification of any jar that references its own (or renamed) classes fails spuriously with
 * {@code ClassNotFoundException}, because {@link SimpleVerifier} resolves types with {@link Class#forName}.
 * <p>
 * This catches the kind of malformed frames that surface as a {@link VerifyError} at class-load time — the
 * exact failure mode a transformer can introduce — without having to run the obfuscated jar.
 */
public final class BytecodeVerifier {

    private BytecodeVerifier() {
    }

    /** Outcome of verifying a single class. */
    public static final class Result {
        private final boolean verified;
        private final String report;
        private final List<String> failedMethods;

        Result(boolean verified, String report, List<String> failedMethods) {
            this.verified = verified;
            this.report = report;
            this.failedMethods = failedMethods;
        }

        /** True if every method verified cleanly. */
        public boolean isVerified() {
            return verified;
        }

        /** The full bytecode-with-stack listing plus any analyzer errors. */
        public String getReport() {
            return report;
        }

        /** Names+descriptors of the methods that failed to verify (empty when {@link #isVerified()}). */
        public List<String> getFailedMethods() {
            return failedMethods;
        }
    }

    /**
     * Verifies {@code classNode}, resolving types against {@code classMap}, and writes the resulting
     * bytecode-with-stack listing to {@code outFile}.
     *
     * @return true if the class verified cleanly.
     */
    public static boolean verifyToFile(ClassNode classNode, Map<String, ClassNode> classMap, Path outFile) {
        Result result = verify(classNode, classMap);
        writeReport(result, outFile);
        return result.isVerified();
    }

    /**
     * Parses {@code classBytes} (e.g. the output of {@link ClassUtil#classToBytes}) and verifies the result.
     * Verifying the written bytes is the most faithful check: it sees exactly what a JVM would load,
     * including frames recomputed by {@code COMPUTE_FRAMES}.
     */
    public static Result verifyBytes(byte[] classBytes, Map<String, ClassNode> classMap) {
        ClassNode classNode = new ClassNode();
        new ClassReader(classBytes).accept(classNode, ClassReader.EXPAND_FRAMES);
        return verify(classNode, classMap);
    }

    /** Verifies {@code classNode}, resolving types against {@code classMap}. */
    public static Result verify(ClassNode classNode, Map<String, ClassNode> classMap) {
        StringWriter stringWriter = new StringWriter();
        PrintWriter printWriter = new PrintWriter(stringWriter);
        List<String> failedMethods = new ArrayList<>();

        printWriter.println("// class " + classNode.name
                + (classNode.superName != null ? " extends " + classNode.superName : ""));

        Type currentClass = Type.getObjectType(classNode.name);
        Type currentSuperClass = classNode.superName == null ? null : Type.getObjectType(classNode.superName);
        List<Type> currentInterfaces = new ArrayList<>();
        if (classNode.interfaces != null) {
            for (String itf : classNode.interfaces) {
                currentInterfaces.add(Type.getObjectType(itf));
            }
        }
        boolean isInterface = (classNode.access & Opcodes.ACC_INTERFACE) != 0;

        for (MethodNode method : classNode.methods) {
            SimpleVerifier verifier = new ClassMapVerifier(
                    currentClass, currentSuperClass, currentInterfaces, isInterface, classMap);
            verifier.setClassLoader(BytecodeVerifier.class.getClassLoader());
            Analyzer<BasicValue> analyzer = new Analyzer<>(verifier);

            AnalyzerException failure = null;
            try {
                analyzer.analyze(classNode.name, method);
            } catch (AnalyzerException e) {
                failure = e;
                failedMethods.add(method.name + method.desc);
            } catch (RuntimeException e) {
                // A resolver blow-up (bad constant pool, unresolved type, ...) is still a verification failure.
                failure = new AnalyzerException(null, "analysis crashed: " + e);
                failedMethods.add(method.name + method.desc);
            }

            printMethod(method, analyzer, failure, printWriter);
        }

        printWriter.flush();
        return new Result(failedMethods.isEmpty(), stringWriter.toString(), failedMethods);
    }

    /** Writes {@code result}'s report to {@code outFile}, creating parent directories as needed. */
    public static void writeReport(Result result, Path outFile) {
        try {
            if (outFile.getParent() != null) {
                Files.createDirectories(outFile.getParent());
            }
            Files.write(outFile, result.getReport().getBytes(StandardCharsets.UTF_8));
        } catch (Exception e) {
            throw new RuntimeException("Could not write verification report to " + outFile, e);
        }
    }

    // ---- dump formatting (mirrors CheckClassAdapter's private printAnalyzerResult) --------------------

    private static void printMethod(MethodNode method, Analyzer<BasicValue> analyzer,
                                    AnalyzerException failure, PrintWriter pw) {
        Frame<BasicValue>[] frames = analyzer.getFrames();
        Textifier textifier = new Textifier();
        TraceMethodVisitor traceMethodVisitor = new TraceMethodVisitor(textifier);

        pw.println();
        pw.println("  " + method.name + method.desc + (failure != null ? "   <<< FAILED VERIFICATION" : ""));

        for (int i = 0; i < method.instructions.size(); ++i) {
            AbstractInsnNode insn = method.instructions.get(i);
            insn.accept(traceMethodVisitor);

            StringBuilder frameText = new StringBuilder();
            Frame<BasicValue> frame = frames[i];
            if (frame == null) {
                frameText.append('?');
            } else {
                for (int j = 0; j < frame.getLocals(); ++j) {
                    frameText.append(shortName(frame.getLocal(j).toString())).append(' ');
                }
                frameText.append(" : ");
                for (int j = 0; j < frame.getStackSize(); ++j) {
                    frameText.append(shortName(frame.getStack(j).toString())).append(' ');
                }
            }
            while (frameText.length() < method.maxStack + method.maxLocals + 1) {
                frameText.append(' ');
            }

            pw.print(zeroPad(i));
            pw.print(" [" + frameText + "] " + textifier.text.get(textifier.text.size() - 1));
        }

        // Print try/catch handler ranges too — they influence the frames above.
        for (int i = 0; i < method.tryCatchBlocks.size(); ++i) {
            method.tryCatchBlocks.get(i).accept(traceMethodVisitor);
            pw.print("       " + textifier.text.get(textifier.text.size() - 1));
        }

        if (failure != null) {
            pw.println("  !! " + failure.getMessage());
        }
        pw.flush();
    }

    private static String zeroPad(int value) {
        return String.valueOf(value + 100000).substring(1);
    }

    private static String shortName(String name) {
        int slash = name.lastIndexOf('/');
        int end = name.length();
        if (end > 0 && name.charAt(end - 1) == ';') {
            end--;
        }
        return name.substring(slash == -1 ? 0 : slash + 1, end);
    }

    // ---- class-map aware verifier --------------------------------------------------------------------

    /**
     * A {@link SimpleVerifier} whose hierarchy queries consult the obfuscator's {@link ClassNode} map before
     * the runtime classpath. Reflection is tried first (correct + fast for JDK/library types) and only when
     * it can't find a type — i.e. it's one of ours or a renamed class — do we walk the in-memory map.
     */
    private static final class ClassMapVerifier extends SimpleVerifier {

        private static final String OBJECT = "java/lang/Object";

        private final Map<String, ClassNode> classMap;

        ClassMapVerifier(Type currentClass, Type currentSuperClass, List<Type> currentClassInterfaces,
                         boolean isInterface, Map<String, ClassNode> classMap) {
            super(Opcodes.ASM9, currentClass, currentSuperClass, currentClassInterfaces, isInterface);
            this.classMap = classMap;
        }

        @Override
        protected boolean isInterface(Type type) {
            if (type.getSort() == Type.OBJECT) {
                ClassNode node = classMap.get(type.getInternalName());
                if (node != null) {
                    return (node.access & Opcodes.ACC_INTERFACE) != 0;
                }
            }
            return super.isInterface(type);
        }

        @Override
        protected Type getSuperClass(Type type) {
            ClassNode node = classMap.get(type.getInternalName());
            if (node != null) {
                return node.superName == null ? null : Type.getObjectType(node.superName);
            }
            return super.getSuperClass(type);
        }

        @Override
        protected boolean isAssignableFrom(Type type1, Type type2) {
            if (type1.equals(type2)) {
                return true;
            }
            // Arrays and primitives: let the default handle them (recurses into element types, which we
            // still intercept). Only object types need map-based hierarchy resolution.
            if (type1.getSort() != Type.OBJECT || type2.getSort() != Type.OBJECT) {
                try {
                    return super.isAssignableFrom(type1, type2);
                } catch (RuntimeException e) {
                    return OBJECT.equals(type1.getInternalName());
                }
            }
            if (OBJECT.equals(type1.getInternalName())) {
                return true;
            }
            // If neither participant is one of ours, reflection knows the answer.
            if (!classMap.containsKey(type1.getInternalName()) && !classMap.containsKey(type2.getInternalName())) {
                try {
                    return super.isAssignableFrom(type1, type2);
                } catch (RuntimeException e) {
                    return false;
                }
            }
            // Otherwise walk type2's supertype closure (map first, reflection for JDK ancestors).
            return collectSupertypes(type2.getInternalName()).contains(type1.getInternalName());
        }

        /** All supertypes of {@code internalName} (classes and interfaces), inclusive, transitively. */
        private Set<String> collectSupertypes(String internalName) {
            Set<String> seen = new HashSet<>();
            Deque<String> queue = new ArrayDeque<>();
            queue.add(internalName);
            while (!queue.isEmpty()) {
                String current = queue.poll();
                if (!seen.add(current)) {
                    continue;
                }
                for (String parent : directSupertypes(current)) {
                    if (parent != null && !seen.contains(parent)) {
                        queue.add(parent);
                    }
                }
            }
            return seen;
        }

        /** Direct superclass + interfaces of {@code internalName}; in-memory classes win over reflection. */
        private List<String> directSupertypes(String internalName) {
            List<String> result = new ArrayList<>();
            if (OBJECT.equals(internalName)) {
                return result;
            }
            ClassNode node = classMap.get(internalName);
            if (node != null) {
                result.add(node.superName == null ? OBJECT : node.superName);
                if (node.interfaces != null) {
                    result.addAll(node.interfaces);
                }
                return result;
            }
            try {
                Class<?> c = Class.forName(internalName.replace('/', '.'), false, getClass().getClassLoader());
                if (c.getSuperclass() != null) {
                    result.add(c.getSuperclass().getName().replace('.', '/'));
                } else if (!c.isInterface()) {
                    result.add(OBJECT);
                }
                for (Class<?> itf : c.getInterfaces()) {
                    result.add(itf.getName().replace('.', '/'));
                }
            } catch (Throwable t) {
                // Unknown, unresolvable type: degrade to Object rather than crash the whole verification.
                result.add(OBJECT);
            }
            return result;
        }
    }
}
