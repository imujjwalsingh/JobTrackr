package com.jobtrackr.common.ratelimit;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marks an endpoint as rate limited by a named policy from {@code jobtrackr.rate-limit.policies}.
 * Authenticated requests are limited per user, anonymous ones per client IP.
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface RateLimited {

    String policy();
}
