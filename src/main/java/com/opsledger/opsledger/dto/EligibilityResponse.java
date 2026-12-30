package com.opsledger.opsledger.dto;

import com.opsledger.opsledger.entity.enums.RefundReason;

import java.math.BigDecimal;
import java.util.List;

public record EligibilityResponse(

        EligibilityStatus status,

        String orderId,
        RefundReason reason,
        String message,
        String currency,

        BigDecimal paidAmount,
        BigDecimal eligibleBaseAmount,
        BigDecimal restockingFeeRate,
        BigDecimal restockingFee,
        BigDecimal previouslyRefunded,

        BigDecimal merchandiseRefund,
        BigDecimal shippingRefund,
        BigDecimal refundableAmount,

        Long daysSinceDelivery,

        boolean shipmentCancellationRequired,
        boolean requiresConfirmation,

        List<String> citations

) {

    public enum EligibilityStatus {
        ELIGIBLE,
        INELIGIBLE,
        ESCALATE,
        MISSING_INFORMATION,
        INVALID_REQUEST,
        ORDER_NOT_FOUND
    }
}