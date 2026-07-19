package me.divine.apefuscator.transformers.impl;

import me.divine.apefuscator.Apefuscator;
import me.divine.apefuscator.transformers.Transformer;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.LabelNode;
import org.objectweb.asm.tree.TryCatchBlockNode;

public class TryCatchTransformer extends Transformer {
    private final int TRY_CATCHES = 5;
    public TryCatchTransformer() {
        super("TryCatch", "Adds nested try catch");
    }

    @Override
    public void transform(Apefuscator obfuscator) {
        obfuscator.classes().forEach(classNode -> {
            classNode.methods.forEach(methodNode -> {
                LabelNode start = new LabelNode();
                LabelNode end = new LabelNode();
                LabelNode handler = new LabelNode();
                for (int i = 0; i < TRY_CATCHES; i++) {
                    methodNode.tryCatchBlocks.add(new TryCatchBlockNode(start, end, handler, "java/lang/Throwable"));
                }
                methodNode.instructions.insert(start);
                methodNode.instructions.add(end);
                methodNode.instructions.add(handler);
                methodNode.instructions.add(new InsnNode(Opcodes.ATHROW));
            });
        });
    }

}
