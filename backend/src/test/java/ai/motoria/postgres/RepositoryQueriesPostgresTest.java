package ai.motoria.postgres;

import io.quarkus.arc.Arc;
import io.quarkus.arc.InstanceHandle;
import io.quarkus.hibernate.orm.panache.PanacheQuery;
import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.panache.common.Page;
import io.quarkus.panache.common.Sort;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.TestProfile;
import jakarta.enterprise.inject.Any;
import jakarta.enterprise.inject.spi.Bean;
import jakarta.persistence.LockModeType;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Constructor;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.RecordComponent;
import java.lang.reflect.Type;
import java.math.BigDecimal;
import java.sql.SQLException;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.UUID;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Every query of every repository runs against the real PostgreSQL (audit finding 9). The unit tests mock the
 * repositories, so a JPQL with a property that does not exist, a native SQL with a column that no migration creates or
 * a comparison between types that PostgreSQL rejects only showed up when the demo was started.
 * <p>
 * Each method declared by a Panache repository (and by the classes of {@link #QUERY_CLASSES}, which build their SQL by
 * hand) is called once with made-up arguments of its parameter types, inside a transaction that is always rolled
 * back. The call may find nothing: what is checked is that Hibernate accepts the query and PostgreSQL parses, plans and
 * runs it. A method fails the test when the error is of the query itself (grammar, unknown path, wrong argument type,
 * SQLSTATE class 42); an error that only comes from the made-up values (22: invalid value, 23: constraint) or from a
 * precondition of the method does not.
 */
@QuarkusTest
@TestProfile(PostgresIt.Profile.class)
@Tag(PostgresIt.TAG)
class RepositoryQueriesPostgresTest {

    /** Classes outside the repositories that run JPQL or native SQL of their own (read only). */
    static final List<String> QUERY_CLASSES = List.of(
            "ai.motoria.listing.repository.ListingBluebookQueries",
            "ai.motoria.listing.repository.ListingSeoQueries",
            "ai.motoria.listing.service.ListingPriceSampleAdapter",
            "ai.motoria.listing.service.ListingSegmentPortAdapter",
            "ai.motoria.listing.service.VehicleListingHistoryPortAdapter",
            "ai.motoria.notary.service.NotaryPriceSampleAdapter",
            "ai.motoria.ai.service.ReferencePricePortAdapter",
            "ai.motoria.ai.service.ReferencePriceSampleAdapter",
            "ai.motoria.assistedsale.service.AssistedSalePriceSampleAdapter",
            "ai.motoria.user.service.UserLookupQueryService",
            "ai.motoria.common.outbox.OutboxEventRepository");

    /** Floor of the methods that must really reach the database, so the net cannot shrink without notice. */
    static final int MIN_EXECUTED = 400;

    private record Outcome(String method, String error) {
    }

    @Test
    void everyRepositoryQueryIsAcceptedByHibernateAndPostgres() throws Exception {
        List<Outcome> broken = new ArrayList<>();
        Map<String, String> notExercised = new TreeMap<>();
        int executed = 0;
        Set<Class<?>> classes = new TreeSet<>(Comparator.comparing(Class::getName));
        for (Bean<?> bean : Arc.container().beanManager().getBeans(Object.class, Any.Literal.INSTANCE)) {
            Class<?> type = bean.getBeanClass();
            if (type.getName().startsWith("ai.motoria.") && PanacheRepositoryBase.class.isAssignableFrom(type)) {
                classes.add(type);
            }
        }
        int repositories = classes.size();
        for (String name : QUERY_CLASSES) {
            classes.add(Class.forName(name));
        }
        for (Class<?> type : classes) {
            try (InstanceHandle<?> handle = Arc.container().instance(type)) {
                Object target = handle.get();
                for (Method method : methodsOf(type)) {
                    String name = type.getSimpleName() + "." + method.getName() + "/" + method.getParameterCount();
                    Object[] arguments;
                    try {
                        arguments = arguments(method);
                    } catch (UnsupportedOperationException noValue) {
                        notExercised.put(name, "no made-up value for " + noValue.getMessage());
                        continue;
                    }
                    Throwable error = call(target, method, arguments);
                    if (error == null) {
                        executed++;
                    } else if (queryError(error) != null) {
                        broken.add(new Outcome(name, queryError(error)));
                    } else if (reachedTheDatabase(error)) {
                        // The query ran; PostgreSQL only rejected the made-up values.
                        executed++;
                    } else {
                        notExercised.put(name, root(error).toString());
                    }
                }
            }
        }
        System.out.println("[it-postgres] repositories=" + repositories + " classes=" + classes.size() + " executed="
                + executed + " broken=" + broken.size() + " notExercised=" + notExercised.size());
        notExercised.forEach((method, reason) -> System.out.println("[it-postgres] not exercised: " + method + " -> "
                + reason.lines().findFirst().orElse("")));
        StringBuilder report = new StringBuilder();
        broken.forEach(outcome -> report.append('\n').append(outcome.method()).append(" -> ").append(outcome.error()));
        assertEquals("", report.toString(), "queries that Hibernate or PostgreSQL reject");
        assertTrue(repositories > 100, "every repository is a bean: " + repositories);
        assertTrue(executed >= MIN_EXECUTED, "queries really executed: " + executed + " (floor " + MIN_EXECUTED + ")");
    }

    /** The net itself: a JPQL with an unknown property and a native SQL with an unknown column are told apart. */
    @Test
    void aBrokenQueryIsRecognizedAsSuch() {
        jakarta.persistence.EntityManager entityManager =
                Arc.container().instance(jakarta.persistence.EntityManager.class).get();
        Throwable jpql = failure(() -> entityManager
                .createQuery("select l from Listing l where l.noSuchProperty = 1").getResultList());
        Throwable sql = failure(() -> entityManager
                .createNativeQuery("SELECT l.no_such_column FROM listing.listing l").getResultList());
        Throwable value = failure(() -> entityManager
                .createNativeQuery("SELECT CAST('it' AS uuid)").getResultList());
        assertTrue(queryError(jpql) != null, String.valueOf(jpql));
        assertTrue(queryError(sql) != null && queryError(sql).startsWith("SQLSTATE 42703"), String.valueOf(sql));
        assertTrue(queryError(value) == null && reachedTheDatabase(value), "a bad value is not a broken query");
    }

    private static Throwable failure(Runnable query) {
        QuarkusTransaction.begin();
        try {
            query.run();
            throw new AssertionError("the query was expected to fail");
        } catch (RuntimeException exception) {
            return exception;
        } finally {
            QuarkusTransaction.rollback();
        }
    }

    /** The methods the class declares itself (not the ones inherited from Panache), in a stable order. */
    private static List<Method> methodsOf(Class<?> type) {
        return Stream.of(type.getDeclaredMethods())
                .filter(method -> !method.isSynthetic() && !method.isBridge())
                .filter(method -> !Modifier.isStatic(method.getModifiers()) && !Modifier.isPrivate(method.getModifiers()))
                .filter(method -> !generatedByPanache(method))
                .sorted(Comparator.comparing(Method::getName).thenComparing(Method::getParameterCount))
                .toList();
    }

    /**
     * Quarkus copies the generic operations of Panache (find, list, count...) into every repository class at build
     * time: they take the query as text, so they are not queries of the project.
     */
    private static boolean generatedByPanache(Method method) {
        for (Method generic : PanacheRepositoryBase.class.getMethods()) {
            if (generic.getName().equals(method.getName()) && generic.getParameterCount() == method.getParameterCount()) {
                boolean same = true;
                for (int index = 0; index < generic.getParameterCount() && same; index++) {
                    same = generic.getParameterTypes()[index].isAssignableFrom(method.getParameterTypes()[index]);
                }
                if (same) {
                    return true;
                }
            }
        }
        return false;
    }

    private static Throwable call(Object target, Method method, Object[] arguments) {
        QuarkusTransaction.begin();
        try {
            method.setAccessible(true);
            run(method.invoke(target, arguments));
            return null;
        } catch (InvocationTargetException exception) {
            return exception.getCause();
        } catch (Throwable throwable) {
            return throwable;
        } finally {
            QuarkusTransaction.rollback();
        }
    }

    /** A lazy result is not a query yet: run it. */
    private static void run(Object result) {
        if (result instanceof PanacheQuery<?> query) {
            query.page(Page.ofSize(5)).list();
            query.count();
        } else if (result instanceof Stream<?> stream) {
            try (stream) {
                stream.limit(5).forEach(row -> { });
            }
        }
    }

    /** The message when the error is of the query itself; null otherwise. */
    private static String queryError(Throwable error) {
        for (Throwable cause = error; cause != null; cause = cause.getCause() == cause ? null : cause.getCause()) {
            String type = cause.getClass().getName();
            if (cause instanceof SQLException sql && sql.getSQLState() != null && sql.getSQLState().startsWith("42")) {
                return "SQLSTATE " + sql.getSQLState() + ": " + firstLine(cause.getMessage());
            }
            if (type.equals("org.hibernate.exception.SQLGrammarException")) {
                continue;
            }
            if (type.startsWith("org.hibernate.query.") || type.startsWith("org.hibernate.QueryException")
                    || type.equals("org.hibernate.query.sqm.UnknownPathException")
                    || type.equals("org.hibernate.type.descriptor.java.CoercionException")) {
                return cause.getClass().getSimpleName() + ": " + firstLine(cause.getMessage());
            }
        }
        return null;
    }

    private static boolean reachedTheDatabase(Throwable error) {
        for (Throwable cause = error; cause != null; cause = cause.getCause() == cause ? null : cause.getCause()) {
            if (cause instanceof SQLException) {
                return true;
            }
        }
        return false;
    }

    private static Throwable root(Throwable error) {
        Throwable cause = error;
        while (cause.getCause() != null && cause.getCause() != cause) {
            cause = cause.getCause();
        }
        return cause;
    }

    private static String firstLine(String message) {
        return message == null ? "" : message.lines().findFirst().orElse("");
    }

    // ---------- Made-up arguments ----------

    private static Object[] arguments(Method method) {
        Type[] types = method.getGenericParameterTypes();
        Object[] values = new Object[types.length];
        for (int index = 0; index < types.length; index++) {
            values[index] = value(types[index], 0);
        }
        return values;
    }

    private static Object value(Type type, int depth) {
        if (type instanceof ParameterizedType parameterized) {
            Class<?> raw = (Class<?>) parameterized.getRawType();
            Type[] arguments = parameterized.getActualTypeArguments();
            if (Collection.class.isAssignableFrom(raw) || raw == Iterable.class) {
                Object element = value(arguments[0], depth + 1);
                return Set.class.isAssignableFrom(raw) ? Set.of(element) : List.of(element);
            }
            if (raw == Optional.class) {
                return Optional.of(value(arguments[0], depth + 1));
            }
            if (raw == Map.class) {
                return Map.of(value(arguments[0], depth + 1), value(arguments[1], depth + 1));
            }
            return value(raw, depth);
        }
        if (!(type instanceof Class<?> raw)) {
            throw new UnsupportedOperationException(String.valueOf(type));
        }
        if (raw == UUID.class) {
            return UUID.randomUUID();
        }
        if (raw == String.class || raw == CharSequence.class || raw == Object.class) {
            return "it";
        }
        if (raw == int.class || raw == Integer.class) {
            return 1;
        }
        if (raw == long.class || raw == Long.class) {
            return 1L;
        }
        if (raw == short.class || raw == Short.class) {
            return (short) 1;
        }
        if (raw == double.class || raw == Double.class) {
            return 1.0;
        }
        if (raw == boolean.class || raw == Boolean.class) {
            return true;
        }
        if (raw == BigDecimal.class) {
            return BigDecimal.ONE;
        }
        if (raw == Instant.class) {
            return Instant.now();
        }
        if (raw == LocalDate.class) {
            return LocalDate.now();
        }
        if (raw == LocalDateTime.class) {
            return LocalDateTime.now();
        }
        if (raw == LocalTime.class) {
            return LocalTime.NOON;
        }
        if (raw == YearMonth.class) {
            return YearMonth.now();
        }
        if (raw == Duration.class) {
            return Duration.ofDays(1);
        }
        if (raw == ZoneId.class) {
            return ZoneId.of("America/Costa_Rica");
        }
        if (raw == Page.class) {
            return Page.ofSize(5);
        }
        if (raw == Sort.class) {
            return Sort.by("id");
        }
        if (raw == LockModeType.class) {
            return LockModeType.NONE;
        }
        if (raw.isEnum()) {
            return raw.getEnumConstants()[0];
        }
        if (raw.isArray()) {
            Object array = java.lang.reflect.Array.newInstance(raw.getComponentType(), 1);
            java.lang.reflect.Array.set(array, 0, value(raw.getComponentType(), depth + 1));
            return array;
        }
        if (Collection.class.isAssignableFrom(raw)) {
            return Set.class.isAssignableFrom(raw) ? Set.of("it") : List.of("it");
        }
        if (raw.getSimpleName().equals("Statement")) {
            // SQL text built by ListingSearchSql: its statements run with rows in RiskyQueriesPostgresTest.
            throw new UnsupportedOperationException("ListingSearchSql.Statement");
        }
        if (raw.isRecord() && depth < 3) {
            try {
                RecordComponent[] components = raw.getRecordComponents();
                Class<?>[] parameterTypes = new Class<?>[components.length];
                Object[] values = new Object[components.length];
                for (int index = 0; index < components.length; index++) {
                    parameterTypes[index] = components[index].getType();
                    values[index] = value(components[index].getGenericType(), depth + 1);
                }
                Constructor<?> constructor = raw.getDeclaredConstructor(parameterTypes);
                constructor.setAccessible(true);
                return constructor.newInstance(values);
            } catch (ReflectiveOperationException | RuntimeException exception) {
                throw new UnsupportedOperationException(raw.getSimpleName());
            }
        }
        throw new UnsupportedOperationException(raw.getSimpleName());
    }
}
