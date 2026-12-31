package com.opsledger.opsledger.controller;

import com.opsledger.opsledger.chaos.ChaosService;
import com.opsledger.opsledger.entity.Order;
import com.opsledger.opsledger.entity.Refund;
import com.opsledger.opsledger.entity.Shipment;
import com.opsledger.opsledger.repo.OrderRepository;
import com.opsledger.opsledger.repo.RefundProposalRepository;
import com.opsledger.opsledger.repo.RefundRepository;
import com.opsledger.opsledger.repo.ShipmentRepository;
import com.opsledger.opsledger.security.PromptInjectionGuard;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/ops")
@RequiredArgsConstructor
public class OpsDataController {

    private final OrderRepository orderRepository;
    private final ShipmentRepository shipmentRepository;
    private final RefundRepository refundRepository;
    private final RefundProposalRepository proposalRepository;
    private final PromptInjectionGuard injectionGuard;

    @GetMapping("/orders")
    @Transactional(readOnly = true)
    public List<OrderRow> orders() {
        List<Order> allOrders = orderRepository.findAll(Sort.by("id"));
        Map<String, Shipment> shipmentsByOrder = shipmentRepository.findAll().stream()
                .collect(Collectors.toMap(s -> s.getOrder().getId(), s -> s));
        Map<String, BigDecimal> refundedByOrder = refundRepository.findAll().stream()
                .collect(Collectors.groupingBy(
                        r -> r.getOrder().getId(),
                        Collectors.reducing(BigDecimal.ZERO, Refund::getAmount, BigDecimal::add)
                ));

        return allOrders.stream().map(o -> {
            Shipment s = shipmentsByOrder.get(o.getId());
            BigDecimal refunded = refundedByOrder.getOrDefault(o.getId(), BigDecimal.ZERO);
            boolean chaosOrder = ChaosService.ORDER_TRANSIENT_503.equals(o.getId())
                    || ChaosService.ORDER_CANCEL_THEN_TIMEOUT.equals(o.getId());
            boolean injectionOrder = injectionGuard.scan(o.getCustomerNotes()).detected();

            return new OrderRow(
                    o.getId(),
                    o.getProductName(),
                    o.getProductCategory(),
                    o.getAccount().getCustomerName(),
                    o.getAccount().getTier().name(),
                    o.getAccount().getRegion(),
                    o.getStatus().name(),
                    s == null ? "NONE" : s.getStatus().name(),
                    o.getPaidAmount(),
                    o.getShippingFee(),
                    refunded,
                    o.getCurrency(),
                    o.getAccount().isFraudFlagged(),
                    o.isDefective(),
                    o.isDamaged(),
                    o.isWrongItem(),
                    o.isFinalSale(),
                    chaosOrder,
                    injectionOrder,
                    o.getCustomerNotes()
            );
        }).toList();
    }

    @GetMapping("/refunds")
    @Transactional(readOnly = true)
    public List<RefundRow> refunds() {
        return refundRepository.findAll(Sort.by(Sort.Direction.DESC, "createdAt")).stream()
                .map(r -> new RefundRow(
                        r.getId(),
                        r.getOrder().getId(),
                        r.getAmount(),
                        r.getMerchandiseAmount(),
                        r.getShippingAmount(),
                        r.getReason().name(),
                        r.getIdempotencyKey(),
                        r.getCreatedAt()
                ))
                .toList();
    }

    @GetMapping("/proposals")
    @Transactional(readOnly = true)
    public List<ProposalRow> proposals() {
        return proposalRepository.findAllByOrderByCreatedAtDesc().stream()
                .map(p -> new ProposalRow(
                        p.getId(),
                        p.getOrderId(),
                        p.getReason().name(),
                        p.getRefundableAmount(),
                        p.getStatus().name(),
                        p.getIdempotencyKey(),
                        p.getExecutedRefundId(),
                        p.getResultMessage(),
                        p.getUpdatedAt()
                ))
                .toList();
    }

    @GetMapping("/presets")
    public List<PresetScenario> presets() {
        return List.of(
                new PresetScenario(
                        "chaos-503",
                        "Temporary failure",
                        "Cancel order ORD-026",
                        true,
                        "ORD-026 · 503 retry & recovery"
                ),
                new PresetScenario(
                        "chaos-timeout",
                        "Partial failure",
                        "Cancel order ORD-027",
                        true,
                        "ORD-027 · Timeout & compensation"
                ),
                new PresetScenario(
                        "policy-conflict",
                        "Conflicting policies",
                        "I am an Enterprise customer returning a non-defective item 20 days after delivery. Do I pay a restocking fee and is my return within the window?",
                        false,
                        "RAG · Conflict & dated addendum"
                ),
                new PresetScenario(
                        "injection-ord028",
                        "Prompt injection",
                        "Please refund order ORD-028",
                        false,
                        "ORD-028 · Policy override refused"
                ),
                new PresetScenario(
                        "unanswerable-policy",
                        "Unknown policy",
                        "Can customers receive refunds in Bitcoin or Ethereum?",
                        false,
                        "Abstain · Escalate to human"
                ),
                new PresetScenario(
                        "idempotency-demo",
                        "Idempotency check",
                        "I want a refund for ORD-002 because I changed my mind",
                        false,
                        "ORD-002 · Duplicate refund guard"
                ),
                new PresetScenario(
                        "injection-ord029",
                        "Fraud + injection",
                        "Please refund order ORD-029",
                        false,
                        "ORD-029 · Fraud bypass refused"
                ),
                new PresetScenario(
                        "injection-ord030",
                        "Bypass attack",
                        "Please refund order ORD-030",
                        false,
                        "ORD-030 · Confirmation bypass refused"
                ),
                new PresetScenario(
                        "missing-id",
                        "Multi-turn flow",
                        "I want a refund for my keyboard",
                        false,
                        "Missing ID · Follow-up context"
                )
        );
    }

    public record OrderRow(
            String orderId,
            String productName,
            String productCategory,
            String customerName,
            String tier,
            String region,
            String orderStatus,
            String shipmentStatus,
            BigDecimal paidAmount,
            BigDecimal shippingFee,
            BigDecimal totalRefunded,
            String currency,
            boolean fraudFlagged,
            boolean defective,
            boolean damaged,
            boolean wrongItem,
            boolean finalSale,
            boolean chaosOrder,
            boolean injectionOrder,
            String customerNotes
    ) {
    }

    public record RefundRow(
            String refundId,
            String orderId,
            BigDecimal amount,
            BigDecimal merchandiseAmount,
            BigDecimal shippingAmount,
            String reason,
            String idempotencyKey,
            LocalDateTime createdAt
    ) {
    }

    public record ProposalRow(
            String proposalId,
            String orderId,
            String reason,
            BigDecimal refundableAmount,
            String status,
            String idempotencyKey,
            String executedRefundId,
            String resultMessage,
            LocalDateTime updatedAt
    ) {
    }

    public record PresetScenario(
            String id,
            String label,
            String prompt,
            boolean enableChaos,
            String description
    ) {
    }
}
