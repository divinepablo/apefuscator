package me.divine.apefuscator.transformers.impl;

import me.divine.apefuscator.Apefuscator;
import me.divine.apefuscator.transformers.Transformer;
import me.divine.apefuscator.utils.ObfUtils;
import org.objectweb.asm.Handle;
import org.objectweb.asm.Label;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InvokeDynamicInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

import java.util.ArrayList;
import java.util.List;

/**
 * Hides the call graph. Every {@code INVOKESTATIC}/{@code INVOKEVIRTUAL}/
 * {@code INVOKEINTERFACE} is rewritten to an {@code invokedynamic} that carries only
 * an <em>encrypted</em> owner/name/descriptor as bootstrap arguments. A generated
 * bootstrap class ({@code lol/smd/ApeBootstrap}) decrypts them at link time and
 * resolves the real {@link java.lang.invoke.MethodHandle} through the caller's
 * {@code Lookup} (so original access rights are preserved). Decompilers see only
 * {@code invokedynamic call(...) bsm} with no visible target.
 *
 * <p>Skipped for correctness: {@code INVOKESPECIAL} (super/private/&lt;init&gt;),
 * array receivers, signature-polymorphic {@code java/lang/invoke/*} calls, and the
 * generated helper classes.</p>
 */
public class InvokeDynamicTransformer extends Transformer {

    private static final String BOOTSTRAP_OWNER = "lol/smd/ApeBootstrap";
    private static final int KEY = 0x5F;
    private static final String BSM_DESC =
            "(Ljava/lang/invoke/MethodHandles$Lookup;Ljava/lang/String;Ljava/lang/invoke/MethodType;"
                    + "ILjava/lang/String;Ljava/lang/String;Ljava/lang/String;)Ljava/lang/invoke/CallSite;";

    public InvokeDynamicTransformer() {
        super("InvokeDynamic", "Hides method calls behind invokedynamic + a runtime bootstrap");
    }

    @Override
    public void transform(Apefuscator obfuscator) {
        if (obfuscator.getClassMap().get(BOOTSTRAP_OWNER) == null) {
            obfuscator.getClassMap().put(BOOTSTRAP_OWNER, createBootstrapClass(pickVersion(obfuscator)));
        }
        Handle bsm = new Handle(H_INVOKESTATIC, BOOTSTRAP_OWNER, "bootstrap", BSM_DESC, false);

        int[] hidden = {0};
        obfuscator.classes().forEach(classNode -> {
            if (classNode.name.startsWith("lol/smd/")) {
                return; // never rewrite the helper classes
            }
            classNode.methods.forEach(methodNode -> {
                if (!ObfUtils.canTransform(methodNode)) {
                    return;
                }
                List<MethodInsnNode> targets = new ArrayList<>();
                for (AbstractInsnNode insn : methodNode.instructions.toArray()) {
                    if (insn instanceof MethodInsnNode && shouldHide((MethodInsnNode) insn)) {
                        targets.add((MethodInsnNode) insn);
                    }
                }
                for (MethodInsnNode min : targets) {
                    methodNode.instructions.insertBefore(min, toIndy(min, bsm));
                    methodNode.instructions.remove(min);
                    hidden[0]++;
                }
            });
        });
        obfuscator.getLogger().info("Hid {} method calls behind invokedynamic", hidden[0]);
    }

    private boolean shouldHide(MethodInsnNode min) {
        int op = min.getOpcode();
        if (op != INVOKESTATIC && op != INVOKEVIRTUAL && op != INVOKEINTERFACE) {
            return false; // INVOKESPECIAL and everything else stays as-is
        }
        if (min.owner.startsWith("[")) {
            return false; // array receiver (e.g. clone())
        }
        if (min.owner.startsWith("java/lang/invoke/")) {
            return false; // signature-polymorphic (MethodHandle/VarHandle)
        }
        if (min.owner.startsWith("lol/smd/")) {
            return false; // generated helpers
        }
        return min.name.charAt(0) != '<'; // never <init>/<clinit>
    }

    private InvokeDynamicInsnNode toIndy(MethodInsnNode min, Handle bsm) {
        int tag = (min.getOpcode() == INVOKESTATIC) ? 0 : 1;
        String indyDesc;
        if (tag == 0) {
            indyDesc = min.desc;
        } else {
            // invokedynamic has no receiver slot: prepend the owner as argument 0.
            Type ret = Type.getReturnType(min.desc);
            Type[] args = Type.getArgumentTypes(min.desc);
            Type[] withReceiver = new Type[args.length + 1];
            withReceiver[0] = Type.getObjectType(min.owner);
            System.arraycopy(args, 0, withReceiver, 1, args.length);
            indyDesc = Type.getMethodDescriptor(ret, withReceiver);
        }
        return new InvokeDynamicInsnNode("call", indyDesc, bsm,
                tag, enc(min.owner), enc(min.name), enc(min.desc));
    }

    private static String enc(String s) {
        char[] a = s.toCharArray();
        for (int i = 0; i < a.length; i++) {
            a[i] = (char) (a[i] ^ KEY);
        }
        return new String(a);
    }

    private int pickVersion(Apefuscator obfuscator) {
        // invokedynamic needs >= 51 (Java 7); use 52 (Java 8) to be safe.
        return V1_8;
    }

    // ------------------------------------------------------------------
    // Generated bootstrap class
    // ------------------------------------------------------------------

    private ClassNode createBootstrapClass(int version) {
        ClassNode cn = new ClassNode(Opcodes.ASM8);
        cn.version = version;
        cn.access = ACC_PUBLIC | ACC_FINAL | ACC_SUPER;
        cn.name = BOOTSTRAP_OWNER;
        cn.superName = "java/lang/Object";

        MethodNode decrypt = new MethodNode(ACC_PRIVATE | ACC_STATIC, "d",
                "(Ljava/lang/String;)Ljava/lang/String;", null, null);
        generateDecrypt(decrypt);
        cn.methods.add(decrypt);

        MethodNode bootstrap = new MethodNode(ACC_PUBLIC | ACC_STATIC, "bootstrap", BSM_DESC,
                null, new String[]{"java/lang/Throwable"});
        generateBootstrap(bootstrap);
        cn.methods.add(bootstrap);

        return cn;
    }

    /** char[] a = s.toCharArray(); for(i) a[i]^=KEY; return new String(a); */
    private void generateDecrypt(MethodNode mv) {
        mv.visitCode();
        mv.visitVarInsn(ALOAD, 0);
        mv.visitMethodInsn(INVOKEVIRTUAL, "java/lang/String", "toCharArray", "()[C", false);
        mv.visitVarInsn(ASTORE, 1);
        mv.visitInsn(ICONST_0);
        mv.visitVarInsn(ISTORE, 2);
        Label loop = new Label();
        Label end = new Label();
        mv.visitLabel(loop);
        mv.visitVarInsn(ILOAD, 2);
        mv.visitVarInsn(ALOAD, 1);
        mv.visitInsn(ARRAYLENGTH);
        mv.visitJumpInsn(IF_ICMPGE, end);
        mv.visitVarInsn(ALOAD, 1);
        mv.visitVarInsn(ILOAD, 2);
        mv.visitVarInsn(ALOAD, 1);
        mv.visitVarInsn(ILOAD, 2);
        mv.visitInsn(CALOAD);
        mv.visitIntInsn(BIPUSH, KEY);
        mv.visitInsn(IXOR);
        mv.visitInsn(I2C);
        mv.visitInsn(CASTORE);
        mv.visitIincInsn(2, 1);
        mv.visitJumpInsn(GOTO, loop);
        mv.visitLabel(end);
        mv.visitTypeInsn(NEW, "java/lang/String");
        mv.visitInsn(DUP);
        mv.visitVarInsn(ALOAD, 1);
        mv.visitMethodInsn(INVOKESPECIAL, "java/lang/String", "<init>", "([C)V", false);
        mv.visitInsn(ARETURN);
        mv.visitMaxs(0, 0); // recomputed by COMPUTE_FRAMES at save time
        mv.visitEnd();
    }

    /**
     * ClassLoader loader = caller.lookupClass().getClassLoader();
     * Class<?> owner = Class.forName(d(encOwner).replace('/','.'), false, loader);
     * MethodType mt = MethodType.fromMethodDescriptorString(d(encDesc), loader);
     * String name = d(encName);
     * MethodHandle h = (tag == 0) ? caller.findStatic(owner, name, mt)
     *                             : caller.findVirtual(owner, name, mt);
     * return new ConstantCallSite(h.asType(type));
     */
    private void generateBootstrap(MethodNode mv) {
        final String LOOKUP = "java/lang/invoke/MethodHandles$Lookup";
        mv.visitCode();

        // loader -> local 7
        mv.visitVarInsn(ALOAD, 0);
        mv.visitMethodInsn(INVOKEVIRTUAL, LOOKUP, "lookupClass", "()Ljava/lang/Class;", false);
        mv.visitMethodInsn(INVOKEVIRTUAL, "java/lang/Class", "getClassLoader", "()Ljava/lang/ClassLoader;", false);
        mv.visitVarInsn(ASTORE, 7);

        // owner class -> local 8
        mv.visitVarInsn(ALOAD, 4);
        mv.visitMethodInsn(INVOKESTATIC, BOOTSTRAP_OWNER, "d", "(Ljava/lang/String;)Ljava/lang/String;", false);
        mv.visitIntInsn(BIPUSH, '/');
        mv.visitIntInsn(BIPUSH, '.');
        mv.visitMethodInsn(INVOKEVIRTUAL, "java/lang/String", "replace", "(CC)Ljava/lang/String;", false);
        mv.visitInsn(ICONST_0);
        mv.visitVarInsn(ALOAD, 7);
        mv.visitMethodInsn(INVOKESTATIC, "java/lang/Class", "forName",
                "(Ljava/lang/String;ZLjava/lang/ClassLoader;)Ljava/lang/Class;", false);
        mv.visitVarInsn(ASTORE, 8);

        // method type -> local 9
        mv.visitVarInsn(ALOAD, 6);
        mv.visitMethodInsn(INVOKESTATIC, BOOTSTRAP_OWNER, "d", "(Ljava/lang/String;)Ljava/lang/String;", false);
        mv.visitVarInsn(ALOAD, 7);
        mv.visitMethodInsn(INVOKESTATIC, "java/lang/invoke/MethodType", "fromMethodDescriptorString",
                "(Ljava/lang/String;Ljava/lang/ClassLoader;)Ljava/lang/invoke/MethodType;", false);
        mv.visitVarInsn(ASTORE, 9);

        // real name -> local 10
        mv.visitVarInsn(ALOAD, 5);
        mv.visitMethodInsn(INVOKESTATIC, BOOTSTRAP_OWNER, "d", "(Ljava/lang/String;)Ljava/lang/String;", false);
        mv.visitVarInsn(ASTORE, 10);

        // handle -> local 11
        Label virtual = new Label();
        Label have = new Label();
        mv.visitVarInsn(ILOAD, 3);
        mv.visitJumpInsn(IFNE, virtual);
        mv.visitVarInsn(ALOAD, 0);
        mv.visitVarInsn(ALOAD, 8);
        mv.visitVarInsn(ALOAD, 10);
        mv.visitVarInsn(ALOAD, 9);
        mv.visitMethodInsn(INVOKEVIRTUAL, LOOKUP, "findStatic",
                "(Ljava/lang/Class;Ljava/lang/String;Ljava/lang/invoke/MethodType;)Ljava/lang/invoke/MethodHandle;", false);
        mv.visitJumpInsn(GOTO, have);
        mv.visitLabel(virtual);
        mv.visitVarInsn(ALOAD, 0);
        mv.visitVarInsn(ALOAD, 8);
        mv.visitVarInsn(ALOAD, 10);
        mv.visitVarInsn(ALOAD, 9);
        mv.visitMethodInsn(INVOKEVIRTUAL, LOOKUP, "findVirtual",
                "(Ljava/lang/Class;Ljava/lang/String;Ljava/lang/invoke/MethodType;)Ljava/lang/invoke/MethodHandle;", false);
        mv.visitLabel(have);
        mv.visitVarInsn(ASTORE, 11);

        // return new ConstantCallSite(handle.asType(type))
        mv.visitTypeInsn(NEW, "java/lang/invoke/ConstantCallSite");
        mv.visitInsn(DUP);
        mv.visitVarInsn(ALOAD, 11);
        mv.visitVarInsn(ALOAD, 2);
        mv.visitMethodInsn(INVOKEVIRTUAL, "java/lang/invoke/MethodHandle", "asType",
                "(Ljava/lang/invoke/MethodType;)Ljava/lang/invoke/MethodHandle;", false);
        mv.visitMethodInsn(INVOKESPECIAL, "java/lang/invoke/ConstantCallSite", "<init>",
                "(Ljava/lang/invoke/MethodHandle;)V", false);
        mv.visitInsn(ARETURN);
        mv.visitMaxs(0, 0); // recomputed by COMPUTE_FRAMES at save time
        mv.visitEnd();
    }
}
