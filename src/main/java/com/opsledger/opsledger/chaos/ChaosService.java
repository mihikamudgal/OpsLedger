package com.opsledger.opsledger.chaos;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

@Service
@Slf4j
public class ChaosService {

    public static final String ORDER_TRANSIENT_503 = "ORD-026";
    public static final String ORDER_CANCEL_THEN_TIMEOUT = "ORD-027";
    public static final int DEFAULT_MAX_RETRIES = 3;
    public static final long BASE_BACKOFF_MS = 100L;

    private final AtomicBoolean chaosEnabled = new AtomicBoolean(false);
    private final Map<String, AtomicInteger> attemptCounters = new ConcurrentHashMap<>();

    public boolean isEnabled() {
        return chaosEnabled.get();
    }

    public boolean setEnabled(boolean enabled) {
        chaosEnabled.set(enabled);
        log.info("Chaos Mode set to: {}", enabled);
        return enabled;
    }

    public ChaosStatus status() {
        return new ChaosStatus(
                chaosEnabled.get(),
                ORDER_TRANSIENT_503,
                ORDER_CANCEL_THEN_TIMEOUT,
                DEFAULT_MAX_RETRIES,
                BASE_BACKOFF_MS,
                List.of(
                        ORDER_TRANSIENT_503 + ": Returns temporary HTTP 503 on attempts 1-2, succeeds on attempt 3 with backoff.",
                        ORDER_CANCEL_THEN_TIMEOUT + ": Cancels shipment in DB, then times out (504) on refund until retries exhaust; triggers compensation and escalation."
                )
        );
    }

    /**
     * Simulates refund gateway call behavior under Chaos Mode.
     * Returns OK, SERVICE_UNAVAILABLE_503, or GATEWAY_TIMEOUT_504.
     */
    public SimulatedGatewayOutcome simulateRefundGateway(
            String orderId,
            String idempotencyKey,
            boolean effectiveChaos
    ) {
        if (!effectiveChaos) {
            return SimulatedGatewayOutcome.OK;
        }

        String counterKey = orderId + "::" + idempotencyKey;
        int attempt = attemptCounters
                .computeIfAbsent(counterKey, k -> new AtomicInteger(0))
                .incrementAndGet();

        if (ORDER_TRANSIENT_503.equalsIgnoreCase(orderId)) {
            if (attempt <= 2) {
                log.warn("Chaos Mode [{}]: simulated 503 Service Unavailable (attempt {})", orderId, attempt);
                return SimulatedGatewayOutcome.SERVICE_UNAVAILABLE_503;
            }
            log.info("Chaos Mode [{}]: recovered on attempt {}", orderId, attempt);
            return SimulatedGatewayOutcome.OK;
        }

        if (ORDER_CANCEL_THEN_TIMEOUT.equalsIgnoreCase(orderId)) {
            log.warn("Chaos Mode [{}]: simulated 504 Gateway Timeout after shipment cancellation (attempt {})", orderId, attempt);
            return SimulatedGatewayOutcome.GATEWAY_TIMEOUT_504;
        }

        return SimulatedGatewayOutcome.OK;
    }

    public void resetCounters() {
        attemptCounters.clear();
        log.info("Chaos Mode attempt counters cleared.");
    }

    public enum SimulatedGatewayOutcome {
        OK,
        SERVICE_UNAVAILABLE_503,
        GATEWAY_TIMEOUT_504
    }

    public record ChaosStatus(
            boolean enabled,
            String transientFailureOrderId,
            String partialTimeoutOrderId,
            int maxRetries,
            long baseBackoffMs,
            List<String> scenarios
    ) {
    }
}
