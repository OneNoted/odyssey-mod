package odyssey.play;

import java.lang.reflect.Method;
import java.util.Arrays;

public final class Secret {
    private Secret() {}

    public static Class<?> type(String name) {
        try {
            return Class.forName(name);
        } catch (ClassNotFoundException missing) {
            throw new AssertionError(missing);
        }
    }

    public static Object get(Class<?> type, Object on, String name) {
        try {
            var field = type.getDeclaredField(name);
            field.setAccessible(true);
            return field.get(on);
        } catch (ReflectiveOperationException missing) {
            throw new AssertionError(missing);
        }
    }

    public static void set(Class<?> type, String name, Object value) {
        try {
            var field = type.getDeclaredField(name);
            field.setAccessible(true);
            field.set(null, value);
        } catch (ReflectiveOperationException missing) {
            throw new AssertionError(missing);
        }
    }

    public static Object call(Class<?> type, Object on, String name, Object... with) {
        try {
            Method method = Arrays.stream(type.getDeclaredMethods()).filter(one -> one.getName().equals(name) && one.getParameterCount() == with.length).findFirst().orElseThrow(() -> new AssertionError(type + " has no " + name));
            method.setAccessible(true);
            return method.invoke(on, with);
        } catch (ReflectiveOperationException missing) {
            throw new AssertionError(missing);
        }
    }
}
