package me.divine.apefuscator.transformers.impl;

import me.divine.apefuscator.Apefuscator;
import me.divine.apefuscator.transformers.Transformer;
import me.divine.apefuscator.utils.RuntimeInjector;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.objectweb.asm.Handle;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.InvokeDynamicInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;

import java.lang.invoke.CallSite;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;

public class InvokeDynamicTransformer extends Transformer {
    Logger LOGGER = LogManager.getLogger(InvokeDynamicTransformer.class);

    public InvokeDynamicTransformer() {
        super("InvokeDynamic", "Fucks up method calls");
    }



    @Override
    public void transform(Apefuscator obfuscator) {
        // Make sure the bootstrap method holder is present in the output jar.
        RuntimeInjector.ensure(obfuscator, RuntimeInjector.BOOTSTRAP_OWNER);
        RuntimeInjector.ensure(obfuscator, RuntimeInjector.DECRYPTOR_OWNER);

        obfuscator.classes().forEach(classNode -> {
            // Never rewrite the bootstrapper's own calls — it would recurse trying to bootstrap itself.
            if (RuntimeInjector.SKIP_INVOKEDYNAMIC.contains(classNode.name))
                return;

            classNode.methods.forEach(methodNode -> {
                methodNode.instructions.forEach(instruction -> {
                    if (instruction.getOpcode() != Opcodes.INVOKESTATIC && instruction.getOpcode() != Opcodes.INVOKEVIRTUAL && instruction.getOpcode() != Opcodes.INVOKEINTERFACE) return;
                    if (instruction instanceof MethodInsnNode) {
                        MethodInsnNode call = (MethodInsnNode) instruction;
                        // Array-receiver calls (e.g. int[].clone()) have an array-type owner;
                        // they can't be routed through the bootstrap's Class.forName/findVirtual,
                        // so leave them as a normal call.
                        if (call.owner.startsWith("[")) return;
                        InvokeDynamicInsnNode invokeDynamic = getIndy(call);
                        methodNode.instructions.insertBefore(instruction, invokeDynamic);
                        methodNode.instructions.remove(instruction);
                    }

                });
            });
        });
    }

    private static InvokeDynamicInsnNode getIndy(MethodInsnNode call) {
        Handle bootstrapMethod = new Handle(H_INVOKESTATIC, "runtime/Bootstrapper",
                "bootstrap",
                "(Ljava/lang/invoke/MethodHandles$Lookup;"
                        + "Ljava/lang/String;Ljava/lang/invoke/MethodType;" +
                        "Ljava/lang/String;" +
                        "Ljava/lang/String;)"
                        + "Ljava/lang/invoke/CallSite;", false);

        // For instance calls the receiver is on the stack, so it must be the first
        // parameter of the call-site descriptor (Bootstrapper drops it again for
        // findVirtual). Static calls keep their descriptor unchanged. Keeping the
        // stack shape identical also keeps the existing stack-map frames valid.
        String desc = call.desc;
        if (call.getOpcode() != Opcodes.INVOKESTATIC) {
            Type[] args = Type.getArgumentTypes(call.desc);
            Type[] withReceiver = new Type[args.length + 1];
            withReceiver[0] = Type.getObjectType(call.owner);
            System.arraycopy(args, 0, withReceiver, 1, args.length);
            desc = Type.getMethodDescriptor(Type.getReturnType(call.desc), withReceiver);
        }

        return new InvokeDynamicInsnNode("hidden", desc, bootstrapMethod, StringEncryptionTransformer.getInstance().encrypt(call.owner), StringEncryptionTransformer.getInstance().encrypt(call.name));
    }
}
