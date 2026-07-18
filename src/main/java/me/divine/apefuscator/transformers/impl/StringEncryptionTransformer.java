package me.divine.apefuscator.transformers.impl;

import me.divine.apefuscator.Apefuscator;
import me.divine.apefuscator.transformers.Transformer;
import me.divine.apefuscator.utils.ASMUtils;
import me.divine.apefuscator.utils.RuntimeInjector;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;

import java.util.concurrent.ThreadLocalRandom;

public class StringEncryptionTransformer extends Transformer implements Opcodes {
    private static StringEncryptionTransformer instance = null;
    public StringEncryptionTransformer() {
        super("String Encryption", "Encrypts strings with a key");
        instance = this;
    }

    public static StringEncryptionTransformer getInstance() {
        return instance;
    }

    @Override
    public void transform(Apefuscator obfuscator) {
        try {
            // Make sure the decryptor is present in the output jar.
            RuntimeInjector.ensure(obfuscator, RuntimeInjector.DECRYPTOR_OWNER);

            for (ClassNode classNode : obfuscator.classes()) {
                // Never encrypt the decryptor's own strings — it can't call itself to bootstrap.
                if (RuntimeInjector.SKIP_STRING_ENCRYPTION.contains(classNode.name))
                    continue;

                classNode.methods.forEach(methodNode -> {
                    // Iterate a snapshot array: we mutate the instruction list as we go.
                    for (AbstractInsnNode instruction : methodNode.instructions.toArray()) {
                        if (instruction.getOpcode() != Opcodes.LDC)
                            continue;

                        LdcInsnNode ldc = (LdcInsnNode) instruction;
                        if (!ASMUtils.isString(ldc))
                            continue;

                        try {
                            // Replace the constant with its encrypted form and decrypt
                            // it back at runtime via a call to the injected helper.
                            // A fresh random key per call site means no two strings
                            // share a transform, so there is no single inverse to fold.
                            int key = ThreadLocalRandom.current().nextInt();
                            ldc.cst = encrypt(ASMUtils.getString(ldc), key);

                            InsnList decryptCall = new InsnList();
                            decryptCall.add(ASMUtils.getNumber(key)); // push the per-site key
                            decryptCall.add(new MethodInsnNode(
                                    Opcodes.INVOKESTATIC,
                                    RuntimeInjector.DECRYPTOR_OWNER,
                                    RuntimeInjector.DECRYPTOR_METHOD,
                                    RuntimeInjector.DECRYPTOR_DESC,
                                    false));
                            methodNode.instructions.insert(instruction, decryptCall);
                        } catch (Exception e) {
                            e.printStackTrace();
                        }
                    }
                });
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    // Keyless transform used by the InvokeDynamic pass to encode owner/name
    // constants (decoded by StringDecryptor#monkey). Kept for that path.
    public String encrypt(String input) {
        char[] a = input.toCharArray();
        for (int i = 0; i < a.length; i++) {
            a[i] = (char) (a[i] << 8);
        }
        return new String(a);
    }


    /**
     * Keyed string-constant encryption: XORs each char with a per-call-site
     * keystream seeded by {@code key}. Mirror of {@code StringDecryptor#decrypt}
     * — XOR is self-inverse and lossless across all 16-bit chars, so the two
     * must keep the exact same keystream (multiplier/increment/shift).
     */
    public String encrypt(String input, int key) {
        char[] a = input.toCharArray();
        int k = key;
        for (int i = 0; i < a.length; i++) {
            k = k * 0x9E3779B1 + 0x6D2B79F5; // advance the keystream
            a[i] = (char) (a[i] ^ (k >>> 16));
        }
        return new String(a);
    }

    public String decrypt(String input) {
        char[] a = input.toCharArray();
        for (int i = 0; i < a.length; i++) {
            a[i] = (char) (a[i] >>> 8);
        }
        return new String(a);
    }
}
