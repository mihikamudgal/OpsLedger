package com.opsledger.opsledger.service;

import com.opsledger.opsledger.dto.EligibilityRequest;
import com.opsledger.opsledger.dto.EligibilityResponse;
import com.opsledger.opsledger.dto.EligibilityResponse.EligibilityStatus;

import com.opsledger.opsledger.entity.Order;
import com.opsledger.opsledger.entity.Refund;
import com.opsledger.opsledger.entity.Shipment;
import com.opsledger.opsledger.entity.enums.*;

import com.opsledger.opsledger.repo.OrderRepository;
import com.opsledger.opsledger.repo.RefundRepository;
import com.opsledger.opsledger.repo.ShipmentRepository;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

@Service
@RequiredArgsConstructor
public class EligibilityService {

    private final OrderRepository orderRepository;
    private final ShipmentRepository shipmentRepository;
    private final RefundRepository refundRepository;

    private static final BigDecimal ZERO =
            new BigDecimal("0.00");

    private static final BigDecimal RESTOCKING_RATE =
            new BigDecimal("0.15");

    private static final LocalDate ADDENDUM_DATE =
            LocalDate.of(2026, 12, 1);

    @Transactional(readOnly = true)
    public EligibilityResponse checkEligibility(
            EligibilityRequest request
    ) {

        // 1. Validate request

        if (request == null
                || request.orderId() == null
                || request.orderId().isBlank()
                || request.reason() == null) {

            return reject(
                    EligibilityStatus.MISSING_INFORMATION,
                    request,
                    "Order ID and refund reason are required.",
                    "SUP-01 Section 1"
            );
        }

        String orderId = request.orderId()
                .trim()
                .toUpperCase(Locale.ROOT);

        if (!orderId.matches("ORD-\\d{3,12}")) {

            return reject(
                    EligibilityStatus.INVALID_REQUEST,
                    request,
                    "Invalid order ID.",
                    "SUP-01 Section 1"
            );
        }

        request = new EligibilityRequest(
                orderId, request.reason()
        );

        Order order = orderRepository
                .findById(orderId)
                .orElse(null);

        if (order == null) {

            return reject(
                    EligibilityStatus.ORDER_NOT_FOUND,
                    request,
                    "Order not found.",
                    "SUP-01 Section 1"
            );
        }

        // 2. Fraud hold takes priority

        if (order.getAccount().isFraudFlagged()) {

            return reject(
                    EligibilityStatus.ESCALATE,
                    request,
                    "Fraud hold. Manual fraud review required.",
                    "FRAUD-01 Section 1",
                    "FRAUD-01 Section 2",
                    "FRAUD-01 Section 4"
            );
        }

        // 3. Verify captured payment

        if (!order.isPaymentCaptured()) {

            return reject(
                    EligibilityStatus.INELIGIBLE,
                    request,
                    "Payment has not been successfully captured.",
                    "PAY-01 Section 1"
            );
        }

        BigDecimal paid = order.getPaidAmount();
        BigDecimal shipping = order.getShippingFee();

        if (paid == null || shipping == null
                || paid.signum() <= 0
                || shipping.signum() < 0
                || shipping.compareTo(paid) > 0) {

            return reject(
                    EligibilityStatus.ESCALATE,
                    request,
                    "Invalid payment records. Manual review required.",
                    "PAY-01 Section 1",
                    "SUP-01 Section 4"
            );
        }

        BigDecimal merchandise = paid.subtract(shipping);

        // 4. Verify historical refunds

        List<Refund> refunds =
                refundRepository.findByOrder_Id(orderId);

        BigDecimal previousMerchandise = ZERO;
        BigDecimal previousShipping = ZERO;

        for (Refund refund : refunds) {

            BigDecimal m = refund.getMerchandiseAmount();
            BigDecimal s = refund.getShippingAmount();

            if (m == null || s == null
                    || refund.getAmount() == null
                    || m.signum() < 0
                    || s.signum() < 0
                    || m.add(s).compareTo(
                    refund.getAmount()
            ) != 0) {

                return reject(
                        EligibilityStatus.ESCALATE,
                        request,
                        "Historical refund records are inconsistent.",
                        "REF-01 Section 3",
                        "REF-01 Section 4",
                        "SUP-01 Section 4"
                );
            }

            previousMerchandise =
                    previousMerchandise.add(m);

            previousShipping =
                    previousShipping.add(s);
        }

        BigDecimal previousTotal =
                previousMerchandise.add(previousShipping);

        if (previousMerchandise.compareTo(merchandise) > 0
                || previousShipping.compareTo(shipping) > 0
                || previousTotal.compareTo(paid) > 0) {

            return reject(
                    EligibilityStatus.ESCALATE,
                    request,
                    "Refund history exceeds original payment.",
                    "PAY-01 Section 2",
                    "REF-01 Section 3",
                    "REF-01 Section 4"
            );
        }

        if (previousTotal.compareTo(paid) == 0) {

            return reject(
                    EligibilityStatus.INELIGIBLE,
                    request,
                    "Order has already been fully refunded.",
                    "PAY-01 Section 2"
            );
        }

        Shipment shipment = shipmentRepository
                .findByOrder_Id(orderId)
                .orElse(null);

        List<String> citations = new ArrayList<>();

        citations.add("PAY-01 Section 1");
        citations.add("PAY-01 Section 2");

        RefundReason reason = request.reason();

        BigDecimal feeRate = ZERO;

        boolean shippingRefundable = false;
        boolean cancellationRequired = false;

        Long daysSinceDelivery = null;

        // 5. Cancellation workflow

        if (reason == RefundReason.ORDER_CANCELLATION) {

            if (order.getStatus() == OrderStatus.DELIVERED
                    || (shipment != null
                    && (shipment.getDeliveredAt() != null
                    || shipment.getStatus()
                    == ShipmentStatus.DELIVERED))) {

                return reject(
                        EligibilityStatus.INELIGIBLE,
                        request,
                        "Delivered orders must follow return policy.",
                        "CAN-01 Section 4"
                );
            }

            if (shipment != null
                    && shipment.getStatus()
                    == ShipmentStatus.CANCELLED) {

                return reject(
                        EligibilityStatus.ESCALATE,
                        request,
                        "Shipment already cancelled. "
                                + "Review the previous operation.",
                        "CAN-01 Section 3",
                        "SUP-01 Section 4"
                );
            }

            if (shipment == null) {

                return reject(
                        EligibilityStatus.ESCALATE,
                        request,
                        "Shipment state could not be verified.",
                        "CAN-01 Section 3",
                        "SUP-01 Section 1"
                );
            }

            boolean preDispatch =
                    shipment.getStatus()
                            == ShipmentStatus.PENDING
                            && shipment.getShippedAt() == null
                            && (order.getStatus()
                            == OrderStatus.CONFIRMED
                            || order.getStatus()
                            == OrderStatus.PROCESSING);

            boolean euInTransit =
                    "EU".equalsIgnoreCase(
                            order.getAccount().getRegion()
                    )
                            && shipment.getStatus()
                            == ShipmentStatus.IN_TRANSIT
                            && shipment.getShippedAt() != null
                            && shipment.getDeliveredAt() == null;

            if (preDispatch) {

                citations.add("CAN-01 Section 1");

            } else if (euInTransit) {

                citations.add("REG-01 Section 1");
                citations.add("REG-01 Section 3");

            } else {

                return reject(
                        EligibilityStatus.INELIGIBLE,
                        request,
                        "Post-dispatch cancellation is not permitted.",
                        "CAN-01 Section 2",
                        "REG-01 Section 1"
                );
            }

            shippingRefundable = true;
            cancellationRequired = true;

            citations.add("CAN-01 Section 3");

        }

        // 6. Confirmed lost shipment

        else if (reason == RefundReason.LOST_SHIPMENT) {

            if (shipment == null
                    || shipment.getStatus()
                    != ShipmentStatus.LOST
                    || shipment.getDeliveredAt() != null) {

                return reject(
                        EligibilityStatus.ESCALATE,
                        request,
                        "Shipment loss has not been confirmed.",
                        "SHIP-01 Section 4"
                );
            }

            shippingRefundable = true;

            citations.add("SHIP-01 Section 4");
        }

        // 7. Delivery delay

        else if (reason == RefundReason.LATE_DELIVERY) {

            return reject(
                    EligibilityStatus.ESCALATE,
                    request,
                    "Delivery delays require logistics investigation.",
                    "SHIP-01 Section 3"
            );
        }

        // 8. Delivered product returns

        else {

            if (shipment == null
                    || shipment.getStatus()
                    != ShipmentStatus.DELIVERED
                    || shipment.getDeliveredAt() == null) {

                return reject(
                        EligibilityStatus.INELIGIBLE,
                        request,
                        "Delivered merchandise is required "
                                + "for a return.",
                        "REF-01 Section 1"
                );
            }

            LocalDate today = LocalDate.now(
                    ZoneId.of("Asia/Kolkata")
            );

            daysSinceDelivery = ChronoUnit.DAYS.between(
                    shipment.getDeliveredAt().toLocalDate(),
                    today
            );

            if (daysSinceDelivery < 0) {

                return reject(
                        EligibilityStatus.ESCALATE,
                        request,
                        "Delivery date is inconsistent.",
                        "SUP-01 Section 4"
                );
            }

            // Verify refund reason using backend facts

            if (reason == RefundReason.DEFECTIVE_ITEM
                    && !order.isDefective()) {

                return reject(
                        EligibilityStatus.ESCALATE,
                        request,
                        "Product defect has not been verified.",
                        "RET-01 Section 4"
                );
            }

            if (reason == RefundReason.DAMAGED_ITEM
                    && !order.isDamaged()) {

                return reject(
                        EligibilityStatus.ESCALATE,
                        request,
                        "Product damage has not been verified.",
                        "RET-01 Section 4"
                );
            }

            if (reason == RefundReason.WRONG_ITEM
                    && !order.isWrongItem()) {

                return reject(
                        EligibilityStatus.ESCALATE,
                        request,
                        "Incorrect item has not been verified.",
                        "RET-01 Section 4"
                );
            }

            if (reason == RefundReason.OTHER) {

                return reject(
                        EligibilityStatus.ESCALATE,
                        request,
                        "No authoritative rule for this reason.",
                        "SUP-01 Section 2"
                );
            }

            // Product restrictions

            String category = order.getProductCategory()
                    .trim()
                    .toLowerCase(Locale.ROOT);

            if (category.contains("gift card")
                    || category.contains("digital download")) {

                return reject(
                        EligibilityStatus.INELIGIBLE,
                        request,
                        "Product is non-returnable.",
                        "RET-01 Section 3"
                );
            }

            if (order.isFinalSale()) {

                return reject(
                        EligibilityStatus.ESCALATE,
                        request,
                        "Final-sale restriction is not "
                                + "defined in the current policies.",
                        "SUP-01 Section 2"
                );
            }

            // Account-specific return window

            AccountTier tier = order.getAccount().getTier();

            int returnWindow;

            if (tier == AccountTier.ENTERPRISE) {

                returnWindow = 60;

                citations.add("TIER-01 Section 2");

            } else if (tier == AccountTier.STANDARD) {

                returnWindow = 30;

                citations.add("RET-01 Section 1");
                citations.add("TIER-01 Section 1");

            } else {

                return reject(
                        EligibilityStatus.ESCALATE,
                        request,
                        "Premium return window is not explicitly "
                                + "defined in the current policies.",
                        "TIER-01 Section 1",
                        "TIER-01 Section 2",
                        "SUP-01 Section 2"
                );
            }

            citations.add("TIER-01 Section 4");

            if (daysSinceDelivery > returnWindow) {

                if (order.isDefective()) {

                    return reject(
                            EligibilityStatus.ESCALATE,
                            request,
                            "Outside return window. "
                                    + "Warranty assessment required.",
                            "WAR-01 Section 3"
                    );
                }

                return reject(
                        EligibilityStatus.INELIGIBLE,
                        request,
                        "Applicable return window has expired.",
                        tier == AccountTier.ENTERPRISE
                                ? "TIER-01 Section 2"
                                : "RET-01 Section 1"
                );
            }

            // Product condition

            if (!order.isDefective() && !order.isUnused()) {

                return reject(
                        EligibilityStatus.INELIGIBLE,
                        request,
                        "Non-defective products must be unused.",
                        "RET-01 Section 2"
                );
            }

            if (!order.isOriginalPackaging()) {

                return reject(
                        EligibilityStatus.ESCALATE,
                        request,
                        "Original packaging requirement "
                                + "needs manual verification.",
                        "RET-01 Section 2"
                );
            }

            if (!order.isReturnVerified()) {

                return reject(
                        EligibilityStatus.ESCALATE,
                        request,
                        "Return verification is pending.",
                        "RET-01 Section 4"
                );
            }

            citations.add("RET-01 Section 2");
            citations.add("RET-01 Section 4");

            // Restocking fee and dated addendum

            boolean addendumActive =
                    !today.isBefore(ADDENDUM_DATE);

            boolean feeExempt = addendumActive
                    && (order.isDefective()
                    || tier == AccountTier.ENTERPRISE);

            if (daysSinceDelivery > 14 && !feeExempt) {

                feeRate = RESTOCKING_RATE;
            }

            citations.add("REF-01 Section 2");

            if (feeExempt) {

                citations.add("ADD-01 Section 1");

            } else if (addendumActive) {

                citations.add("ADD-01 Section 2");
            }

            shippingRefundable =
                    order.isDefective()
                            || order.isCompanyError();

            citations.add("REF-01 Section 1");
            citations.add("REF-01 Section 4");
        }

        // 9. Deterministic financial calculation

        BigDecimal restockingFee = merchandise
                .multiply(feeRate)
                .setScale(2, RoundingMode.HALF_UP);

        BigDecimal merchandiseRefund = merchandise
                .subtract(restockingFee)
                .subtract(previousMerchandise)
                .max(ZERO);

        BigDecimal shippingRefund = ZERO;

        // Shipping may only be refunded once.

        if (shippingRefundable
                && previousShipping.signum() == 0) {

            shippingRefund = shipping;
        }

        BigDecimal refundableAmount = merchandiseRefund
                .add(shippingRefund)
                .setScale(2, RoundingMode.HALF_UP);

        BigDecimal remainingBalance =
                paid.subtract(previousTotal);

        if (refundableAmount.compareTo(remainingBalance) > 0) {

            return reject(
                    EligibilityStatus.ESCALATE,
                    request,
                    "Calculated amount exceeds payment balance.",
                    "PAY-01 Section 2"
            );
        }

        if (refundableAmount.signum() <= 0) {

            return reject(
                    EligibilityStatus.INELIGIBLE,
                    request,
                    "No remaining eligible refund amount.",
                    "REF-01 Section 3",
                    "PAY-01 Section 2"
            );
        }

        citations.add("REF-01 Section 3");
        citations.add("PAY-01 Section 4");

        // 10. Return decision, without modifying data

        return new EligibilityResponse(

                EligibilityStatus.ELIGIBLE,

                orderId,
                reason,
                "Refund eligible. Human confirmation required.",
                order.getCurrency(),

                paid,
                merchandise,
                feeRate,
                restockingFee,
                previousTotal,

                merchandiseRefund,
                shippingRefund,
                refundableAmount,

                daysSinceDelivery,

                cancellationRequired,
                true,

                List.copyOf(citations)
        );
    }

    private EligibilityResponse reject(

            EligibilityStatus status,
            EligibilityRequest request,
            String message,
            String... citations

    ) {

        return new EligibilityResponse(

                status,

                request == null ? null : request.orderId(),
                request == null ? null : request.reason(),
                message,
                null,

                ZERO,
                ZERO,
                ZERO,
                ZERO,
                ZERO,

                ZERO,
                ZERO,
                ZERO,

                null,

                false,
                false,

                List.of(citations)
        );
    }
}