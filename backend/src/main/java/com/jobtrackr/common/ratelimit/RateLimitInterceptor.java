package com.jobtrackr.common.ratelimit;

import com.jobtrackr.common.error.RateLimitExceededException;
import com.jobtrackr.common.security.CurrentUserIdArgumentResolver;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;

/** Applies {@link RateLimited} policies before the controller runs. Exceptions go to GlobalExceptionHandler (429). */
@Component
public class RateLimitInterceptor implements HandlerInterceptor {

    private final RedisRateLimiter rateLimiter;
    private final RateLimitProperties properties;

    public RateLimitInterceptor(RedisRateLimiter rateLimiter, RateLimitProperties properties) {
        this.rateLimiter = rateLimiter;
        this.properties = properties;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        if (!(handler instanceof HandlerMethod method)) {
            return true;
        }
        RateLimited annotation = method.getMethodAnnotation(RateLimited.class);
        if (annotation == null) {
            return true;
        }
        RateLimitProperties.Policy policy = properties.policy(annotation.policy());
        String subject = CurrentUserIdArgumentResolver.currentUserId()
                .map(id -> "user:" + id)
                .orElseGet(() -> "ip:" + request.getRemoteAddr());
        String key = "rl:" + annotation.policy() + ":" + subject;

        RedisRateLimiter.Decision decision = rateLimiter.tryAcquire(key, policy);
        response.setHeader("X-RateLimit-Limit", String.valueOf(policy.limit()));
        response.setHeader("X-RateLimit-Remaining", String.valueOf(decision.remaining()));
        if (!decision.allowed()) {
            throw new RateLimitExceededException(decision.retryAfter());
        }
        return true;
    }
}
