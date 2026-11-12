package dev.pengdeng.locationlab;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.util.function.Supplier;
import java.util.function.Consumer;

/** Replace only a successful miniapp response at delivery, after the host's permission and hash logic. */
public final class MiniappDeviceIdProxy {
    private MiniappDeviceIdProxy() {}

    public static boolean valid(String value) {
        return value != null && value.matches("[0-9a-fA-F]{64}");
    }

    public static Object wrap(Class<?> contract, Object delegate, String responseName,
            Supplier<String> target, Runnable rewritten) {
        return wrap(contract,delegate,responseName,target,rewritten,()->{},error->{});
    }
    public static Object wrap(Class<?> contract,Object delegate,String responseName,Supplier<String> target,
            Runnable rewritten,Runnable observed,Consumer<String> error) {
        java.lang.reflect.Method delivery=DeviceCompatibilityPolicy.deliveryMethod(contract);
        if (!contract.isInterface() || !contract.isInstance(delegate))
            throw new IllegalArgumentException("Unexpected callback contract");
        return Proxy.newProxyInstance(contract.getClassLoader(), new Class<?>[]{contract}, (proxy, method, args) -> {
            if (method.getDeclaringClass() == Object.class) {
                if ("equals".equals(method.getName())) return proxy == args[0];
                if ("hashCode".equals(method.getName())) return System.identityHashCode(proxy);
                if ("toString".equals(method.getName())) return "LocationLab miniapp callback";
            }
            if (delivery.equals(method) && method.getReturnType() == void.class
                    && method.getParameterTypes().length == 1 && method.getParameterTypes()[0] == Object.class
                    && args != null && args.length == 1 && args[0] != null
                    && responseName.equals(args[0].getClass().getName())) {
                // Unknown/error/empty responses retain the host's original behavior.
                try { observed.run(); } catch(RuntimeException ignored) {}
                try {
                    String replacement = target.get();
                    Field field = args[0].getClass().getDeclaredField("mDeviceId");
                    if (field.getType() == String.class && valid(replacement)) {
                        field.setAccessible(true);
                        if (valid((String)field.get(args[0]))) {
                            field.set(args[0], replacement);
                            rewritten.run();
                        }
                    }
                } catch (ReflectiveOperationException | RuntimeException failure) {
                    try { error.accept(failure.getClass().getSimpleName()); } catch(RuntimeException ignored) {}
                }
            }
            try { return (delivery.equals(method)?delivery:method).invoke(delegate, args); }
            catch (InvocationTargetException original) { throw original.getCause(); }
        });
    }
}
