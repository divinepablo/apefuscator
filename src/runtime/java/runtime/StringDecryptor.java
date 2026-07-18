package runtime;

/**
 * Runtime string decryptor injected into obfuscated output by the
 * String Encryption transformer.
 *
 * <p>This lives in the {@code runtime} source set and is compiled in isolation
 * into {@code runtime.jar}, which is embedded as a resource of the obfuscator.
 * At obfuscation time the class is loaded from that jar and dropped into the
 * target's class map (see {@code RuntimeInjector}), so it ends up in the output
 * jar and is obfuscated alongside everything else.
 *
 * <p>It must stay JDK-only and self-contained: it runs inside the victim jar,
 * where none of the obfuscator's dependencies are present.
 */
public final class StringDecryptor {

    private StringDecryptor() {
    }

    /**
     * Inverse of {@code StringEncryptionTransformer#encrypt}: shifts each char
     * back down by a byte to recover the original string.
     *
     * <p>Used by {@code Bootstrapper} to decode invokedynamic owner/name
     * constants. Kept as the keyless transform for that path.
     */
    public static String monkey(String input) {
        char[] chars = input.toCharArray();
        for (int i = 0; i < chars.length; i++) {
            chars[i] = (char) (chars[i] >>> 8);
        }
        return new String(chars);
    }

    /**
     * Inverse of {@code StringEncryptionTransformer#encrypt(String,int)}:
     * XORs each char with a per-call-site keystream seeded by {@code key}.
     *
     * <p>XOR is self-inverse and operates on the full 16-bit char, so unlike
     * {@link #monkey} it round-trips any string (including non-ASCII and code
     * units above {@code 0xFF}) without loss. Each call site is emitted with a
     * distinct {@code key}, so there is no single fixed transform to invert.
     */
    public static String decrypt(String input, int key) {
        char[] chars = input.toCharArray();
        int k = key;
        for (int i = 0; i < chars.length; i++) {
            k = k * 0x9E3779B1 + 0x6D2B79F5; // advance the keystream
            chars[i] = (char) (chars[i] ^ (k >>> 16));
        }
        return new String(chars);
    }
}
