package ai.motoria.common.security;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Daily quota per user (token subject, or client address for anonymous calls) of an expensive endpoint: LLM calls,
 * paid registry lookups (Credid), public questions, credit applications. {@link RateLimitingFilter} counts the calls
 * in Redis per day (America/Costa_Rica) and answers 429 DAILY_QUOTA_EXCEEDED past the limit. The limit is
 * {@code motoria.rate-limit.daily.<name>} (0 or less turns the quota off), or {@link #defaultLimit()}.
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface DailyQuota {

    /** Name of the quota: key in Redis and suffix of the configuration property. */
    String value();

    int defaultLimit();
}
