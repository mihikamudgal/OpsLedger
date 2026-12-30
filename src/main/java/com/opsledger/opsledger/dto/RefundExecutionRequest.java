package com.opsledger.opsledger.dto;

import com.opsledger.opsledger.entity.enums.RefundReason;
import org.springframework.ai.tool.annotation.ToolParam;

public record RefundExecutionRequest(

        @ToolParam(description = "Pending proposal ID created after eligibility verification", required = true)
        String proposalId,

        @ToolParam(description = "Order ID matching the approved proposal", required = true)
        String orderId,

        @ToolParam(description = "Refund reason matching the approved proposal", required = true)
        RefundReason reason,

        @ToolParam(description = "Unique idempotency key bound to the approved proposal", required = true)
        String idempotencyKey,

        @ToolParam(description = "Must be explicitly true from a human confirmation click", required = true)
        boolean humanConfirmed

) {
}
