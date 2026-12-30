package com.opsledger.opsledger.dto;

import java.math.BigDecimal;
import java.util.List;

public record RefundExecutionResponse(
        ExecutionStatus status,
        String message,
        String proposalId,
        String orderId,
        String refundId,
        String idempotencyKey,
        BigDecimal refundedAmount,
        BigDecimal merchandiseAmount,
        BigDecimal shippingAmount,
        String currency,
        boolean idempotentReplay,
        boolean shipmentCancelled,
        boolean compensated,
        int attempts,
        int retries,
        List<String> citations,
        List<ExecutionStep> trace
) {
    public enum ExecutionStatus {
        EXECUTED,
        ALREADY_EXECUTED_IDEMPOTENT,
        CONFIRMATION_REQUIRED,
        INVALIDATED_STALE_PROPOSAL,
        REJECTED_POLICY,
        COMPENSATED_AND_ESCALATED,
        FAILED_ESCALATED
    }
}
