package com.opsledger.opsledger.dto;

import org.springframework.ai.tool.annotation.ToolParam;

public record OrderLookupRequest(

        @ToolParam(
                description = "Order ID provided by the user, "
                        + "for example ORD-006",
                required = true
        )
        String orderId

) {
}