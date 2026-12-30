package com.opsledger.opsledger.agent;

import com.opsledger.opsledger.dto.ExecutionStep;
import com.opsledger.opsledger.dto.RefundExecutionResponse;
import com.opsledger.opsledger.entity.enums.RefundReason;

import java.math.BigDecimal;
import java.util.List;

public final class AgentDtos {

    private AgentDtos() {
    }

    public record AgentChatRequest(
            String conversationId,
            String message
    ) {
    }

    public record AgentChatResponse(
            String conversationId,
            String status,
            String reply,
            String activeOrderId,
            List<String> citations,
            ProposalView pendingProposal,
            boolean injectionDetected,
            List<String> injectionRules,
            boolean invalidatedPreviousProposal,
            int stepsUsed,
            int maxSteps,
            long latencyMs,
            List<ExecutionStep> trace
    ) {
    }

    public record ProposalView(
            String proposalId,
            String orderId,
            RefundReason reason,
            String status,
            String currency,
            BigDecimal paidAmount,
            BigDecimal restockingFee,
            BigDecimal previouslyRefunded,
            BigDecimal merchandiseRefund,
            BigDecimal shippingRefund,
            BigDecimal refundableAmount,
            boolean shipmentCancellationRequired,
            String idempotencyKey,
            List<String> citations
    ) {
    }

    public record ConfirmProposalRequest(
            String conversationId,
            String idempotencyKey,
            boolean humanConfirmed,
            Boolean chaosEnabledOverride
    ) {
    }

    public record ConfirmProposalResponse(
            String conversationId,
            RefundExecutionResponse execution
    ) {
    }

    public record RejectProposalRequest(
            String conversationId,
            String reason
    ) {
    }
}
