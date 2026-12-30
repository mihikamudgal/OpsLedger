package com.opsledger.opsledger.dto;

import java.util.Map;

public record ExecutionStep(
        String stepName,
        String status,
        int attempt,
        long durationMs,
        String detail,
        Map<String, Object> metadata
) {
}
