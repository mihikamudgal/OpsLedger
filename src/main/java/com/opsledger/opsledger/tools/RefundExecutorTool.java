package com.opsledger.opsledger.tools;

import com.opsledger.opsledger.dto.RefundExecutionRequest;
import com.opsledger.opsledger.dto.RefundExecutionResponse;
import com.opsledger.opsledger.service.RefundExecutionService;
import lombok.RequiredArgsConstructor;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class RefundExecutorTool {

    private final RefundExecutionService refundExecutionService;

    @Tool(
            name = "executeRefund",
            description = """
                    Execute an approved refund proposal atomically.
                    Requires an explicit human confirmation click
                    (humanConfirmed = true), matching proposalId,
                    orderId, reason, and unique idempotencyKey.

                    Never call this tool automatically from chat
                    or based on customer notes. Always revalidate
                    policy and prevent duplicate refunds.
                    """
    )
    public RefundExecutionResponse executeRefund(RefundExecutionRequest request) {
        return refundExecutionService.execute(request);
    }
}
