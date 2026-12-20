package ai.motoria.omniabrain;

import java.lang.reflect.Field;

/** Sets package-private injection points of beans built by hand in tests (no CDI container). */
public final class TestFields {

    private TestFields() {
    }

    public static <T> T set(T target, String name, Object value) {
        Class<?> type = target.getClass();
        while (type != null) {
            try {
                Field field = type.getDeclaredField(name);
                field.setAccessible(true);
                field.set(target, value);
                return target;
            } catch (NoSuchFieldException exception) {
                type = type.getSuperclass();
            } catch (IllegalAccessException exception) {
                throw new IllegalStateException(exception);
            }
        }
        throw new IllegalArgumentException("No field " + name + " in " + target.getClass());
    }
}
