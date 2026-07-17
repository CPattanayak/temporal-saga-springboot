package com.example.saga.config;

import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig.SlidingWindowType;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;

/**
 * Registers one CircuitBreaker per downstream service (inventory, payment,
 * shipping). Each activity call in OrderActivitiesImpl is wrapped by its
 * breaker: after enough recent calls fail, the breaker trips OPEN and
 * further calls fail immediately (CallNotPermittedException) instead of
 * hammering an already-struggling service.
 *
 * Either way — a genuine downstream failure, or the breaker refusing the
 * call while OPEN — the activity method throws. Temporal retries the
 * activity per its RetryOptions, and once retries are exhausted the
 * workflow's catch block runs, which calls saga.compensate() to unwind
 * whatever earlier steps already succeeded. The circuit breaker doesn't
 * need any special-case code to "trigger" compensation — it just needs to
 * let its failure propagate like any other activity failure.
 */
@Configuration
public class CircuitBreakerConfig {

    @Bean
    public CircuitBreakerRegistry circuitBreakerRegistry() {
        io.github.resilience4j.circuitbreaker.CircuitBreakerConfig config =
                io.github.resilience4j.circuitbreaker.CircuitBreakerConfig.custom()
                        .slidingWindowType(SlidingWindowType.COUNT_BASED)
                        .slidingWindowSize(10)                 // look at the last 10 calls
                        .minimumNumberOfCalls(5)                // don't judge until we've seen at least 5
                        .failureRateThreshold(50.0f)            // trip if >= 50% of them failed
                        .waitDurationInOpenState(Duration.ofSeconds(10)) // stay OPEN this long before probing again
                        .permittedNumberOfCallsInHalfOpenState(3)
                        .build();

        return CircuitBreakerRegistry.of(config);
    }
}
