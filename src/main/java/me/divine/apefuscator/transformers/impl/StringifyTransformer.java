package me.divine.apefuscator.transformers.impl;

import me.divine.apefuscator.Apefuscator;
import me.divine.apefuscator.transformers.Transformer;
import org.objectweb.asm.Opcodes;

import org.objectweb.asm.tree.*;

public class StringifyTransformer extends Transformer {
    public StringifyTransformer() {
        super("Stringification", "Replace constants with a String.valueOf() call");
    }

    @Override
    public void transform(Apefuscator obfuscator) {
        obfuscator.classes().forEach(classNode -> {
            classNode.methods.forEach(methodNode -> {
                methodNode.instructions.forEach(instruction -> {
//                    if (instruction instanceof )
//                    LdcInsnNode
                });
            });
        });
    }

    public boolean test1() {
        return true;
    }
    public int test12() {
        return 8;
    }
    public float test123() {
        return 8.f;
    }
    public long test1234() {
        return 0x8080;
    }
    public double test12345() {
        return 80.D;
    }
    public short test123456() {
        return 0x1010;
    }
    public byte test123457() {
        return 127;
    }
}
