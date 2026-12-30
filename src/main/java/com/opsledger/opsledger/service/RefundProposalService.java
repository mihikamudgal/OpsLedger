package com.opsledger.opsledger.service;

import com.opsledger.opsledger.dto.EligibilityResponse;
import com.opsledger.opsledger.entity.Order;
import com.opsledger.opsledger.entity.RefundProposal;
import com.opsledger.opsledger.entity.Shipment;
import com.opsledger.opsledger.entity.enums.ProposalStatus;
import com.opsledger.opsledger.repo.OrderRepository;
import com.opsledger.opsledger.repo.RefundProposalRepository;
import com.opsledger.opsledger.repo.ShipmentRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class RefundProposalService {

    private static final ZoneId IST = ZoneId.of("Asia/Kolkata");

    private final RefundProposalRepository proposalRepository;
    private final OrderRepository orderRepository;
    private final ShipmentRepository shipmentRepository;

    @Transactional
    public RefundProposal createPendingProposal(String conversationId, EligibilityResponse eligibility) {
        if (eligibility.status() != EligibilityResponse.EligibilityStatus.ELIGIBLE) {
            throw new IllegalArgumentException("Cannot create proposal for non-eligible decision: " + eligibility.status());
        }

        // Invalidate any previous pending proposals for this conversation
        invalidatePendingForConversation(conversationId, "Replaced by a newer refund proposal.");

        Order order = orderRepository.findById(eligibility.orderId())
                .orElseThrow(() -> new IllegalArgumentException("Order not found: " + eligibility.orderId()));
        Shipment shipment = shipmentRepository.findByOrder_Id(order.getId()).orElse(null);

        LocalDateTime now = LocalDateTime.now(IST).withNano(0);
        String proposalId = "PROP-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        String idempotencyKey = "IDEM-" + order.getId() + "-" + UUID.randomUUID().toString().substring(0, 12).toUpperCase();

        RefundProposal proposal = RefundProposal.builder()
                .id(proposalId)
                .conversationId(conversationId)
                .orderId(order.getId())
                .orderVersion(order.getVersion() == null ? 0L : order.getVersion())
                .shipmentVersion(shipment == null || shipment.getVersion() == null ? null : shipment.getVersion())
                .reason(eligibility.reason())
                .paidAmount(eligibility.paidAmount())
                .restockingFee(eligibility.restockingFee())
                .previouslyRefunded(eligibility.previouslyRefunded())
                .merchandiseRefund(eligibility.merchandiseRefund())
                .shippingRefund(eligibility.shippingRefund())
                .refundableAmount(eligibility.refundableAmount())
                .currency(eligibility.currency() == null ? "INR" : eligibility.currency())
                .shipmentCancellationRequired(eligibility.shipmentCancellationRequired())
                .idempotencyKey(idempotencyKey)
                .status(ProposalStatus.PENDING)
                .citations(String.join(",", eligibility.citations()))
                .createdAt(now)
                .updatedAt(now)
                .build();

        RefundProposal saved = proposalRepository.save(proposal);
        log.info("Created pending proposal {} for order {} amount {} key {}",
                saved.getId(), saved.getOrderId(), saved.getRefundableAmount(), saved.getIdempotencyKey());
        return saved;
    }

    @Transactional
    public int invalidatePendingForConversation(String conversationId, String reason) {
        List<RefundProposal> pending = proposalRepository.findByConversationIdAndStatus(
                conversationId, ProposalStatus.PENDING
        );
        LocalDateTime now = LocalDateTime.now(IST).withNano(0);
        for (RefundProposal p : pending) {
            p.setStatus(ProposalStatus.INVALIDATED);
            p.setResultMessage(reason);
            p.setUpdatedAt(now);
        }
        return pending.size();
    }

    @Transactional
    public RefundProposal rejectProposal(String proposalId, String reason) {
        RefundProposal proposal = proposalRepository.findById(proposalId)
                .orElseThrow(() -> new IllegalArgumentException("Proposal not found: " + proposalId));
        if (proposal.getStatus() == ProposalStatus.PENDING) {
            proposal.setStatus(ProposalStatus.REJECTED);
            proposal.setResultMessage(reason == null || reason.isBlank()
                    ? "Rejected by human operator."
                    : reason);
            proposal.setUpdatedAt(LocalDateTime.now(IST).withNano(0));
            return proposalRepository.save(proposal);
        }
        return proposal;
    }
}
