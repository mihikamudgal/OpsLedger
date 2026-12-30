package com.opsledger.opsledger.dto;

import com.opsledger.opsledger.entity.enums.RefundReason;
import org.springframework.ai.tool.annotation.ToolParam;

public record EligibilityRequest(

        @ToolParam(
                description = "Order ID provided by the user",
                required = true
        )
        String orderId,

        @ToolParam(
                description = "Reason for the requested refund",
                required = true
        )
        RefundReason reason

) {
}