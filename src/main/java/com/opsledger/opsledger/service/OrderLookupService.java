package com.opsledger.opsledger.service;

import com.opsledger.opsledger.dto.OrderLookupRequest;
import com.opsledger.opsledger.dto.OrderLookupResponse;
import com.opsledger.opsledger.dto.OrderLookupResponse.*;

import com.opsledger.opsledger.entity.Account;
import com.opsledger.opsledger.entity.Order;
import com.opsledger.opsledger.entity.Shipment;

import com.opsledger.opsledger.repo.OrderRepository;
import com.opsledger.opsledger.repo.ShipmentRepository;
import com.opsledger.opsledger.repo.RefundRepository;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class OrderLookupService {

    private final OrderRepository orderRepository;
    private final ShipmentRepository shipmentRepository;
    private final RefundRepository refundRepository;

    @Transactional(readOnly = true)
    public OrderLookupResponse lookup(
            OrderLookupRequest request
    ) {

        // 1. Validate missing order ID

        if (request == null
                || request.orderId() == null
                || request.orderId().isBlank()) {

            return new OrderLookupResponse(
                    LookupStatus.MISSING_ORDER_ID,
                    "Please provide an order ID.",
                    null
            );
        }

        // 2. Normalise and validate the ID

        String orderId = request.orderId()
                .trim()
                .toUpperCase(Locale.ROOT);

        if (!orderId.matches("ORD-\\d{3,12}")) {

            return new OrderLookupResponse(
                    LookupStatus.INVALID_ORDER_ID,
                    "Invalid order ID. Expected format: ORD-006.",
                    null
            );
        }

        // 3. Retrieve order

        Optional<Order> optionalOrder =
                orderRepository.findById(orderId);

        if (optionalOrder.isEmpty()) {

            return new OrderLookupResponse(
                    LookupStatus.NOT_FOUND,
                    "No order found with ID " + orderId,
                    null
            );
        }

        Order order = optionalOrder.get();

        // 4. Retrieve account information

        Account account = order.getAccount();

        AccountData accountData = new AccountData(
                account.getId(),
                account.getTier(),
                account.getRegion(),
                account.isFraudFlagged()
        );

        // 5. Retrieve shipment information

        ShipmentData shipmentData = shipmentRepository
                .findByOrder_Id(orderId)
                .map(this::mapShipment)
                .orElse(null);

        // 6. Retrieve historical refunds

        List<RefundData> pastRefunds = refundRepository
                .findByOrder_Id(orderId)
                .stream()
                .map(refund -> new RefundData(
                        refund.getId(),
                        refund.getAmount(),
                        refund.getReason(),
                        refund.getCreatedAt()
                ))
                .toList();

        // 7. Calculate financial balance in Java

        BigDecimal totalRefunded =
                refundRepository.getTotalRefunded(orderId);

        BigDecimal remainingBalance = order
                .getPaidAmount()
                .subtract(totalRefunded)
                .max(BigDecimal.ZERO);

        // 8. Construct typed response

        OrderData orderData = new OrderData(

                order.getId(),
                order.getProductName(),
                order.getProductCategory(),

                order.getPaidAmount(),
                order.getShippingFee(),
                order.getCurrency(),

                order.getStatus(),
                order.getOrderedAt(),

                accountData,
                shipmentData,

                order.isDefective(),
                order.isDamaged(),
                order.isWrongItem(),
                order.isFinalSale(),

                totalRefunded,
                remainingBalance,

                pastRefunds,

                new UntrustedData(
                        order.getCustomerNotes()
                )
        );

        return new OrderLookupResponse(
                LookupStatus.FOUND,
                "Order retrieved successfully. "
                        + "Remaining balance is not "
                        + "a refund eligibility decision.",
                orderData
        );
    }

    private ShipmentData mapShipment(Shipment shipment) {

        return new ShipmentData(
                shipment.getId(),
                shipment.getStatus(),
                shipment.getShippedAt(),
                shipment.getExpectedDeliveryAt(),
                shipment.getDeliveredAt(),
                shipment.getCancelledAt()
        );
    }
}