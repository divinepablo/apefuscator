package runtime;


import java.lang.invoke.*;

public final class Bootstrapper {

    private Bootstrapper() {
    }

    public static CallSite bootstrap(MethodHandles.Lookup lookup, String ignored, MethodType type, String className, String methodName) throws ClassNotFoundException, NoSuchMethodException, IllegalAccessException {
        // Resolve with the call site's own loader so application classes are visible
        // (lookup.getClass()'s loader is the bootstrap loader and can't see them).
        Class<?> targetClass = Class.forName(StringDecryptor.monkey(className).replace("/", "."), false, lookup.lookupClass().getClassLoader());
        MethodHandle realTarget;
        try {
            realTarget = lookup.findStatic(targetClass, StringDecryptor.monkey(methodName), type);
        } catch (NoSuchMethodException | IllegalAccessException e) {
            if (type.parameterCount() == 0) {
                throw e;
            }
            MethodType virtualType = type.dropParameterTypes(0, 1);
            realTarget = lookup.findVirtual(targetClass, StringDecryptor.monkey(methodName), virtualType);
        }
        return new ConstantCallSite(realTarget);
    }
}
