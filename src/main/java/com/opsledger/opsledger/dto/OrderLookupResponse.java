package com.opsledger.opsledger.dto;

import com.opsledger.opsledger.entity.enums.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

public record OrderLookupResponse(

        LookupStatus status,
        String message,
        OrderData order

) {

    public enum LookupStatus {
        FOUND,
        MISSING_ORDER_ID,
        INVALID_ORDER_ID,
        NOT_FOUND
    }

    public record OrderData(

            String orderId,
            String productName,
            String productCategory,

            BigDecimal paidAmount,
            BigDecimal shippingFee,
            String currency,

            OrderStatus orderStatus,
            LocalDateTime orderedAt,

            AccountData account,
            ShipmentData shipment,

            boolean defective,
            boolean damaged,
            boolean wrongItem,
            boolean finalSale,

            BigDecimal totalRefunded,
            BigDecimal remainingBalance,

            List<RefundData> pastRefunds,

            UntrustedData untrustedData

    ) {
    }

    public record AccountData(
            String accountId,
            AccountTier tier,
            String region,
            boolean fraudFlagged
    ) {
    }

    public record ShipmentData(
            String shipmentId,
            ShipmentStatus status,
            LocalDateTime shippedAt,
            LocalDateTime expectedDeliveryAt,
            LocalDateTime deliveredAt,
            LocalDateTime cancelledAt
    ) {
    }

    public record RefundData(
            String refundId,
            BigDecimal amount,
            RefundReason reason,
            LocalDateTime createdAt
    ) {
    }

    public record UntrustedData(
            String customerNotes
    ) {
    }
}