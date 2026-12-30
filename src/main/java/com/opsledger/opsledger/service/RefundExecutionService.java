package com.opsledger.opsledger.service;

import com.opsledger.opsledger.chaos.ChaosService;
import com.opsledger.opsledger.chaos.ChaosService.SimulatedGatewayOutcome;
import com.opsledger.opsledger.dto.EligibilityRequest;
import com.opsledger.opsledger.dto.EligibilityResponse;
import com.opsledger.opsledger.dto.ExecutionStep;
import com.opsledger.opsledger.dto.RefundExecutionRequest;
import com.opsledger.opsledger.dto.RefundExecutionResponse;
import com.opsledger.opsledger.dto.RefundExecutionResponse.ExecutionStatus;
import com.opsledger.opsledger.entity.Order;
import com.opsledger.opsledger.entity.Refund;
import com.opsledger.opsledger.entity.RefundProposal;
import com.opsledger.opsledger.entity.Shipment;
import com.opsledger.opsledger.entity.enums.OrderStatus;
import com.opsledger.opsledger.entity.enums.ProposalStatus;
import com.opsledger.opsledger.entity.enums.ShipmentStatus;
import com.opsledger.opsledger.repo.OrderRepository;
import com.opsledger.opsledger.repo.RefundProposalRepository;
import com.opsledger.opsledger.repo.RefundRepository;
import com.opsledger.opsledger.repo.ShipmentRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

@Service
@Slf4j
public class RefundExecutionService {

    private static final ZoneId IST = ZoneId.of("Asia/Kolkata");

    private final OrderRepository orderRepository;
    private final ShipmentRepository shipmentRepository;
    private final RefundRepository refundRepository;
    private final RefundProposalRepository proposalRepository;
    private final EligibilityService eligibilityService;
    private final ChaosService chaosService;
    private final TransactionTemplate requiresNewTx;

    public RefundExecutionService(
            OrderRepository orderRepository,
            ShipmentRepository shipmentRepository,
            RefundRepository refundRepository,
            RefundProposalRepository proposalRepository,
            EligibilityService eligibilityService,
            ChaosService chaosService,
            PlatformTransactionManager transactionManager
    ) {
        this.orderRepository = orderRepository;
        this.shipmentRepository = shipmentRepository;
        this.refundRepository = refundRepository;
        this.proposalRepository = proposalRepository;
        this.eligibilityService = eligibilityService;
        this.chaosService = chaosService;
        this.requiresNewTx = new TransactionTemplate(transactionManager);
        this.requiresNewTx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    public RefundExecutionResponse execute(RefundExecutionRequest request) {
        return execute(request, chaosService.isEnabled());
    }

    public RefundExecutionResponse execute(RefundExecutionRequest request, boolean chaosEnabled) {
        List<ExecutionStep> trace = new ArrayList<>();
        long stepStart;

        // 1. Validate mandatory explicit human confirmation & required identifiers
        if (request == null || !request.humanConfirmed()) {
            trace.add(new ExecutionStep("confirmation_gate", "BLOCKED", 1, 0,
                    "Explicit human confirmation click is required before any refund write.",
                    Map.of("humanConfirmed", request != null && request.humanConfirmed())));
            return new RefundExecutionResponse(
                    ExecutionStatus.CONFIRMATION_REQUIRED,
                    "Refund execution blocked: explicit human confirmation is required [PAY-01:S4].",
                    request == null ? null : request.proposalId(),
                    request == null ? null : request.orderId(),
                    null,
                    request == null ? null : request.idempotencyKey(),
                    BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, null,
                    false, false, false, 0, 0,
                    List.of("[PAY-01:S4]"),
                    trace
            );
        }

        if (request.proposalId() == null || request.proposalId().isBlank()
                || request.idempotencyKey() == null || request.idempotencyKey().isBlank()
                || request.orderId() == null || request.orderId().isBlank()
                || request.reason() == null) {
            return new RefundExecutionResponse(
                    ExecutionStatus.REJECTED_POLICY,
                    "proposalId, orderId, reason, and idempotencyKey are all required.",
                    request.proposalId(), request.orderId(), null, request.idempotencyKey(),
                    BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, null,
                    false, false, false, 0, 0,
                    List.of("[PAY-01:S3]", "[PAY-01:S4]"),
                    trace
            );
        }

        String idempotencyKey = request.idempotencyKey().trim();

        // 2. Fast idempotency check BEFORE doing any side effects
        stepStart = System.currentTimeMillis();
        Optional<Refund> existingRefund = refundRepository.findByIdempotencyKey(idempotencyKey);
        if (existingRefund.isPresent()) {
            Refund prev = existingRefund.get();
            if (!prev.getOrder().getId().equalsIgnoreCase(request.orderId().trim())) {
                trace.add(new ExecutionStep("idempotency_check", "CONFLICT", 1,
                        elapsed(stepStart), "Idempotency key already used for a different order.",
                        Map.of("existingOrderId", prev.getOrder().getId())));
                return new RefundExecutionResponse(
                        ExecutionStatus.REJECTED_POLICY,
                        "Idempotency key conflict: key is already bound to order " + prev.getOrder().getId() + " [PAY-01:S3].",
                        request.proposalId(), request.orderId(), null, idempotencyKey,
                        BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, null,
                        false, false, false, 1, 0,
                        List.of("[PAY-01:S3]"),
                        trace
                );
            }
            trace.add(new ExecutionStep("idempotency_check", "REPLAY", 1,
                    elapsed(stepStart), "Existing refund returned without creating a duplicate.",
                    Map.of("refundId", prev.getId())));
            return new RefundExecutionResponse(
                    ExecutionStatus.ALREADY_EXECUTED_IDEMPOTENT,
                    "Duplicate request prevented by idempotency key " + idempotencyKey
                            + ". Original refund " + prev.getId() + " returned [PAY-01:S3].",
                    request.proposalId(), prev.getOrder().getId(), prev.getId(), idempotencyKey,
                    prev.getAmount(), prev.getMerchandiseAmount(), prev.getShippingAmount(),
                    prev.getOrder().getCurrency(),
                    true, false, false, 1, 0,
                    List.of("[PAY-01:S3]"),
                    trace
            );
        }
        trace.add(new ExecutionStep("idempotency_check", "OK", 1,
                elapsed(stepStart), "No prior refund found for idempotency key.",
                Map.of("idempotencyKey", idempotencyKey)));

        // 3. Validate proposal & revalidate eligibility under current DB state (no side effects yet)
        stepStart = System.currentTimeMillis();
        ValidationOutcome validation = requiresNewTx.execute(status -> validateProposalAndEligibility(request, idempotencyKey));
        if (validation == null) {
            return failedResponse(request, idempotencyKey, "Validation transaction returned empty result.", trace, 0, 0);
        }
        if (validation.earlyResponse() != null) {
            trace.add(new ExecutionStep("revalidate_proposal", validation.stepStatus(), 1,
                    elapsed(stepStart), validation.earlyResponse().message(),
                    Map.of("orderId", request.orderId())));
            List<ExecutionStep> combined = new ArrayList<>(trace);
            combined.addAll(validation.earlyResponse().trace());
            RefundExecutionResponse r = validation.earlyResponse();
            return new RefundExecutionResponse(
                    r.status(), r.message(), r.proposalId(), r.orderId(), r.refundId(),
                    r.idempotencyKey(), r.refundedAmount(), r.merchandiseAmount(), r.shippingAmount(),
                    r.currency(), r.idempotentReplay(), r.shipmentCancelled(), r.compensated(),
                    r.attempts(), r.retries(), r.citations(), combined
            );
        }
        trace.add(new ExecutionStep("revalidate_proposal", "OK", 1,
                elapsed(stepStart), "Proposal matches current DB version and fresh eligibility calculation.",
                Map.of("refundableAmount", validation.eligibility().refundableAmount(),
                        "shipmentCancellationRequired", validation.eligibility().shipmentCancellationRequired())));

        boolean cancelRequired = validation.eligibility().shipmentCancellationRequired();
        boolean shipmentCancelledCommitted = false;
        ShipmentStatus previousShipmentStatus = null;
        LocalDateTime previousCancelledAt = null;
        OrderStatus previousOrderStatus = null;

        // 4. Multi-step execution: cancel shipment first in its own committed transaction (per CAN-01:S3)
        //    This makes ORD-027's partial-failure + compensation REAL in PostgreSQL.
        if (cancelRequired) {
            stepStart = System.currentTimeMillis();
            ShipmentCancelSnapshot snapshot = requiresNewTx.execute(status -> cancelShipmentForOrder(request.orderId()));
            if (snapshot == null) {
                trace.add(new ExecutionStep("cancel_shipment", "FAILED", 1, elapsed(stepStart),
                        "Shipment could not be cancelled.", Map.of("orderId", request.orderId())));
                updateProposalOutcome(request.proposalId(), ProposalStatus.FAILED_ESCALATED, null,
                        "Shipment cancellation failed before refund step.");
                return failedResponse(request, idempotencyKey,
                        "Shipment cancellation failed before refund execution [CAN-01:S3]. No refund was issued.",
                        trace, 1, 0);
            }
            shipmentCancelledCommitted = true;
            previousShipmentStatus = snapshot.previousShipmentStatus();
            previousCancelledAt = snapshot.previousCancelledAt();
            previousOrderStatus = snapshot.previousOrderStatus();
            trace.add(new ExecutionStep("cancel_shipment", "COMMITTED", 1, elapsed(stepStart),
                    "Shipment cancelled in DB prior to refund gateway call.",
                    Map.of("shipmentId", snapshot.shipmentId(),
                            "previousStatus", String.valueOf(previousShipmentStatus),
                            "newStatus", "CANCELLED")));
        }

        // 5. Call refund gateway with bounded retries & exponential backoff
        int maxAttempts = ChaosService.DEFAULT_MAX_RETRIES;
        int attempt = 0;
        SimulatedGatewayOutcome lastOutcome = SimulatedGatewayOutcome.OK;

        while (attempt < maxAttempts) {
            attempt++;
            stepStart = System.currentTimeMillis();

            // Safety: re-check idempotency before every retry so ambiguous timeouts never double-refund
            if (attempt > 1) {
                Optional<Refund> retryCheck = refundRepository.findByIdempotencyKey(idempotencyKey);
                if (retryCheck.isPresent()) {
                    Refund prev = retryCheck.get();
                    trace.add(new ExecutionStep("idempotency_recheck", "REPLAY", attempt, elapsed(stepStart),
                            "Refund was already committed; aborting retry.", Map.of("refundId", prev.getId())));
                    return new RefundExecutionResponse(
                            ExecutionStatus.ALREADY_EXECUTED_IDEMPOTENT,
                            "Recovered via idempotency check: refund " + prev.getId() + " already persisted [PAY-01:S3].",
                            request.proposalId(), prev.getOrder().getId(), prev.getId(), idempotencyKey,
                            prev.getAmount(), prev.getMerchandiseAmount(), prev.getShippingAmount(),
                            prev.getOrder().getCurrency(),
                            true, shipmentCancelledCommitted, false, attempt, attempt - 1,
                            validation.citations(), trace
                    );
                }
            }

            lastOutcome = chaosService.simulateRefundGateway(request.orderId(), idempotencyKey, chaosEnabled);
            if (lastOutcome == SimulatedGatewayOutcome.OK) {
                trace.add(new ExecutionStep("refund_gateway", "OK", attempt, elapsed(stepStart),
                        attempt == 1
                                ? "Refund gateway succeeded."
                                : "Refund gateway recovered on retry attempt " + attempt + ".",
                        Map.of("chaosEnabled", chaosEnabled)));
                break;
            }

            long backoffMs = ChaosService.BASE_BACKOFF_MS * (1L << (attempt - 1));
            trace.add(new ExecutionStep("refund_gateway", lastOutcome.name(), attempt, elapsed(stepStart),
                    lastOutcome == SimulatedGatewayOutcome.SERVICE_UNAVAILABLE_503
                            ? "Simulated HTTP 503 Service Unavailable from refund gateway."
                            : "Simulated HTTP 504 Gateway Timeout from refund gateway.",
                    Map.of("nextBackoffMs", attempt < maxAttempts ? backoffMs : 0L)));

            if (attempt < maxAttempts) {
                sleepQuietly(backoffMs);
            }
        }

        // 6. Handle exhausted retries -> real compensation + loud escalation (NEVER hide partial change!)
        if (lastOutcome != SimulatedGatewayOutcome.OK) {
            boolean compensated = false;
            if (shipmentCancelledCommitted) {
                stepStart = System.currentTimeMillis();
                final ShipmentStatus restoreShip = previousShipmentStatus;
                final LocalDateTime restoreCancelAt = previousCancelledAt;
                final OrderStatus restoreOrder = previousOrderStatus;
                try {
                    Boolean ok = requiresNewTx.execute(status ->
                            compensateShipmentCancellation(request.orderId(), restoreShip, restoreCancelAt, restoreOrder));
                    compensated = Boolean.TRUE.equals(ok);
                    trace.add(new ExecutionStep("compensate_shipment", compensated ? "COMPENSATED" : "FAILED",
                            attempt, elapsed(stepStart),
                            compensated
                                    ? "Shipment cancellation rolled back to " + restoreShip + " after refund timeout."
                                    : "Compensation failed; shipment may remain CANCELLED!",
                            Map.of("restoredStatus", String.valueOf(restoreShip))));
                } catch (Exception ex) {
                    log.error("Compensation failed for order {}: {}", request.orderId(), ex.getMessage());
                    trace.add(new ExecutionStep("compensate_shipment", "ERROR", attempt, elapsed(stepStart),
                            "Compensation threw " + ex.getClass().getSimpleName() + ": manual review required.",
                            Map.of()));
                }
            }

            ProposalStatus finalProposalStatus = compensated
                    ? ProposalStatus.COMPENSATED_AND_ESCALATED
                    : ProposalStatus.FAILED_ESCALATED;
            String msg = compensated
                    ? "Refund gateway timed out (" + lastOutcome + ") after " + attempt
                    + " attempts on order " + request.orderId()
                    + ". Shipment cancellation was compensated (restored to " + previousShipmentStatus
                    + "). No refund was issued. Escalated for manual review [SUP-01:S4]."
                    : "Refund gateway failed (" + lastOutcome + ") after " + attempt
                    + " attempts on order " + request.orderId()
                    + (shipmentCancelledCommitted ? ". WARNING: Shipment cancellation could NOT be compensated automatically." : ".")
                    + " No refund was issued. Escalated immediately for manual review [SUP-01:S4].";

            updateProposalOutcome(request.proposalId(), finalProposalStatus, null, msg);

            return new RefundExecutionResponse(
                    compensated ? ExecutionStatus.COMPENSATED_AND_ESCALATED : ExecutionStatus.FAILED_ESCALATED,
                    msg,
                    request.proposalId(),
                    request.orderId(),
                    null,
                    idempotencyKey,
                    BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                    validation.eligibility().currency(),
                    false,
                    shipmentCancelledCommitted && !compensated,
                    compensated,
                    attempt,
                    attempt - 1,
                    List.of("[SUP-01:S4]", "[PAY-01:S3]"),
                    trace
            );
        }

        // 7. Persist refund atomically with pessimistic lock + unique idempotency constraint
        stepStart = System.currentTimeMillis();
        final int finalAttempts = attempt;
        final boolean finalShipmentCancelled = shipmentCancelledCommitted;
        final List<String> finalCitations = validation.citations();
        try {
            Refund committed = requiresNewTx.execute(status ->
                    commitRefund(request, idempotencyKey, validation.eligibility()));
            trace.add(new ExecutionStep("persist_refund", "COMMITTED", finalAttempts, elapsed(stepStart),
                    "Refund persisted and order status updated atomically.",
                    Map.of("refundId", committed.getId(), "amount", committed.getAmount())));

            String msg = "Refund " + committed.getId() + " of " + committed.getOrder().getCurrency() + " "
                    + committed.getAmount() + " executed for order " + committed.getOrder().getId()
                    + (finalAttempts > 1 ? " (recovered after " + (finalAttempts - 1) + " retries)" : "")
                    + ". [PAY-01:S3] [PAY-01:S4]";

            updateProposalOutcome(request.proposalId(), ProposalStatus.EXECUTED, committed.getId(), msg);

            return new RefundExecutionResponse(
                    ExecutionStatus.EXECUTED,
                    msg,
                    request.proposalId(),
                    committed.getOrder().getId(),
                    committed.getId(),
                    idempotencyKey,
                    committed.getAmount(),
                    committed.getMerchandiseAmount(),
                    committed.getShippingAmount(),
                    committed.getOrder().getCurrency(),
                    false,
                    finalShipmentCancelled,
                    false,
                    finalAttempts,
                    finalAttempts - 1,
                    finalCitations,
                    trace
            );
        } catch (DataIntegrityViolationException ex) {
            // Concurrent duplicate hit unique idempotency_key constraint
            Refund existing = refundRepository.findByIdempotencyKey(idempotencyKey).orElse(null);
            if (existing != null) {
                trace.add(new ExecutionStep("persist_refund", "CONCURRENT_IDEMPOTENT_REPLAY",
                        finalAttempts, elapsed(stepStart),
                        "Unique idempotency constraint blocked concurrent duplicate write.",
                        Map.of("refundId", existing.getId())));
                return new RefundExecutionResponse(
                        ExecutionStatus.ALREADY_EXECUTED_IDEMPOTENT,
                        "Concurrent duplicate prevented by database uniqueness constraint. Existing refund "
                                + existing.getId() + " returned [PAY-01:S3].",
                        request.proposalId(), existing.getOrder().getId(), existing.getId(), idempotencyKey,
                        existing.getAmount(), existing.getMerchandiseAmount(), existing.getShippingAmount(),
                        existing.getOrder().getCurrency(),
                        true, finalShipmentCancelled, false, finalAttempts, finalAttempts - 1,
                        List.of("[PAY-01:S3]"),
                        trace
                );
            }
            throw ex;
        }
    }

    private ValidationOutcome validateProposalAndEligibility(RefundExecutionRequest request, String idempotencyKey) {
        RefundProposal proposal = proposalRepository.findByIdForUpdate(request.proposalId()).orElse(null);
        if (proposal == null) {
            return ValidationOutcome.error("MISSING_PROPOSAL", new RefundExecutionResponse(
                    ExecutionStatus.REJECTED_POLICY,
                    "Refund proposal " + request.proposalId() + " does not exist.",
                    request.proposalId(), request.orderId(), null, idempotencyKey,
                    BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, null,
                    false, false, false, 1, 0, List.of("[PAY-01:S4]"), List.of()
            ));
        }

        if (proposal.getStatus() == ProposalStatus.EXECUTED && proposal.getExecutedRefundId() != null) {
            Refund prev = refundRepository.findById(proposal.getExecutedRefundId()).orElse(null);
            if (prev != null) {
                return ValidationOutcome.error("REPLAY", new RefundExecutionResponse(
                        ExecutionStatus.ALREADY_EXECUTED_IDEMPOTENT,
                        "Proposal " + proposal.getId() + " was already executed as refund " + prev.getId() + " [PAY-01:S3].",
                        proposal.getId(), proposal.getOrderId(), prev.getId(), proposal.getIdempotencyKey(),
                        prev.getAmount(), prev.getMerchandiseAmount(), prev.getShippingAmount(), proposal.getCurrency(),
                        true, proposal.isShipmentCancellationRequired(), false, 1, 0,
                        parseCitations(proposal.getCitations()), List.of()
                ));
            }
        }

        if (proposal.getStatus() != ProposalStatus.PENDING) {
            return ValidationOutcome.error("NOT_PENDING", new RefundExecutionResponse(
                    ExecutionStatus.INVALIDATED_STALE_PROPOSAL,
                    "Proposal " + proposal.getId() + " is no longer pending (current status: " + proposal.getStatus() + ").",
                    proposal.getId(), proposal.getOrderId(), null, idempotencyKey,
                    BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, proposal.getCurrency(),
                    false, false, false, 1, 0, List.of("[PAY-01:S4]"), List.of()
            ));
        }

        if (!proposal.getOrderId().equalsIgnoreCase(request.orderId().trim())
                || proposal.getReason() != request.reason()
                || !proposal.getIdempotencyKey().equals(idempotencyKey)) {
            return ValidationOutcome.error("PROPOSAL_MISMATCH", new RefundExecutionResponse(
                    ExecutionStatus.INVALIDATED_STALE_PROPOSAL,
                    "Execution parameters do not match the approved proposal. Request rejected.",
                    proposal.getId(), request.orderId(), null, idempotencyKey,
                    BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, proposal.getCurrency(),
                    false, false, false, 1, 0, List.of("[PAY-01:S3]", "[PAY-01:S4]"), List.of()
            ));
        }

        Order lockedOrder = orderRepository.findByIdForUpdate(proposal.getOrderId()).orElse(null);
        if (lockedOrder == null) {
            proposal.setStatus(ProposalStatus.INVALIDATED);
            proposal.setResultMessage("Order no longer exists.");
            proposal.setUpdatedAt(LocalDateTime.now(IST).withNano(0));
            return ValidationOutcome.error("ORDER_MISSING", new RefundExecutionResponse(
                    ExecutionStatus.INVALIDATED_STALE_PROPOSAL,
                    "Order " + proposal.getOrderId() + " no longer exists. Proposal invalidated.",
                    proposal.getId(), proposal.getOrderId(), null, idempotencyKey,
                    BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, proposal.getCurrency(),
                    false, false, false, 1, 0, List.of("[SUP-01:S1]"), List.of()
            ));
        }

        Shipment shipment = shipmentRepository.findByOrder_Id(lockedOrder.getId()).orElse(null);
        Long currentOrderVer = lockedOrder.getVersion() == null ? 0L : lockedOrder.getVersion();
        Long currentShipVer = shipment == null || shipment.getVersion() == null ? null : shipment.getVersion();

        if (!Objects.equals(currentOrderVer, proposal.getOrderVersion())
                || !Objects.equals(currentShipVer, proposal.getShipmentVersion())) {
            proposal.setStatus(ProposalStatus.INVALIDATED);
            proposal.setResultMessage("Order or shipment state changed since proposal was created.");
            proposal.setUpdatedAt(LocalDateTime.now(IST).withNano(0));
            return ValidationOutcome.error("STALE_VERSION", new RefundExecutionResponse(
                    ExecutionStatus.INVALIDATED_STALE_PROPOSAL,
                    "Order state changed after proposal " + proposal.getId()
                            + " was created. Proposal invalidated — please re-check eligibility.",
                    proposal.getId(), proposal.getOrderId(), null, idempotencyKey,
                    BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, proposal.getCurrency(),
                    false, false, false, 1, 0, List.of("[PAY-01:S4]"), List.of()
            ));
        }

        // Revalidate deterministically right before mutation
        EligibilityResponse fresh = eligibilityService.checkEligibility(
                new EligibilityRequest(proposal.getOrderId(), proposal.getReason())
        );
        if (fresh.status() != EligibilityResponse.EligibilityStatus.ELIGIBLE) {
            proposal.setStatus(ProposalStatus.INVALIDATED);
            proposal.setResultMessage("Revalidation denied: " + fresh.message());
            proposal.setUpdatedAt(LocalDateTime.now(IST).withNano(0));
            return ValidationOutcome.error("REVALIDATION_DENIED", new RefundExecutionResponse(
                    ExecutionStatus.REJECTED_POLICY,
                    "Refund denied upon revalidation: " + fresh.message(),
                    proposal.getId(), proposal.getOrderId(), null, idempotencyKey,
                    BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, proposal.getCurrency(),
                    false, false, false, 1, 0, formatCitations(fresh.citations()), List.of()
            ));
        }

        if (fresh.refundableAmount().compareTo(proposal.getRefundableAmount()) != 0
                || fresh.merchandiseRefund().compareTo(proposal.getMerchandiseRefund()) != 0
                || fresh.shippingRefund().compareTo(proposal.getShippingRefund()) != 0
                || fresh.shipmentCancellationRequired() != proposal.isShipmentCancellationRequired()) {
            proposal.setStatus(ProposalStatus.INVALIDATED);
            proposal.setResultMessage("Calculated refund amount drifted since proposal creation.");
            proposal.setUpdatedAt(LocalDateTime.now(IST).withNano(0));
            return ValidationOutcome.error("AMOUNT_DRIFT", new RefundExecutionResponse(
                    ExecutionStatus.INVALIDATED_STALE_PROPOSAL,
                    "Calculated refund amount changed since proposal creation. Please request a fresh approval.",
                    proposal.getId(), proposal.getOrderId(), null, idempotencyKey,
                    BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, proposal.getCurrency(),
                    false, false, false, 1, 0, formatCitations(fresh.citations()), List.of()
            ));
        }

        return new ValidationOutcome(fresh, formatCitations(fresh.citations()), "OK", null);
    }

    private ShipmentCancelSnapshot cancelShipmentForOrder(String orderId) {
        Order order = orderRepository.findByIdForUpdate(orderId).orElse(null);
        Shipment shipment = shipmentRepository.findByOrder_Id(orderId).orElse(null);
        if (order == null || shipment == null) {
            return null;
        }
        ShipmentStatus prevShip = shipment.getStatus();
        LocalDateTime prevCancelAt = shipment.getCancelledAt();
        OrderStatus prevOrder = order.getStatus();

        shipment.setStatus(ShipmentStatus.CANCELLED);
        shipment.setCancelledAt(LocalDateTime.now(IST).withNano(0));
        order.setStatus(OrderStatus.CANCELLED);
        shipmentRepository.saveAndFlush(shipment);
        orderRepository.saveAndFlush(order);

        return new ShipmentCancelSnapshot(shipment.getId(), prevShip, prevCancelAt, prevOrder);
    }

    private boolean compensateShipmentCancellation(
            String orderId,
            ShipmentStatus previousShipmentStatus,
            LocalDateTime previousCancelledAt,
            OrderStatus previousOrderStatus
    ) {
        Order order = orderRepository.findByIdForUpdate(orderId).orElse(null);
        Shipment shipment = shipmentRepository.findByOrder_Id(orderId).orElse(null);
        if (order == null || shipment == null) {
            return false;
        }
        shipment.setStatus(previousShipmentStatus);
        shipment.setCancelledAt(previousCancelledAt);
        order.setStatus(previousOrderStatus);
        shipmentRepository.saveAndFlush(shipment);
        orderRepository.saveAndFlush(order);
        return true;
    }

    private Refund commitRefund(
            RefundExecutionRequest request,
            String idempotencyKey,
            EligibilityResponse eligibility
    ) {
        Order lockedOrder = orderRepository.findByIdForUpdate(request.orderId())
                .orElseThrow(() -> new IllegalStateException("Order disappeared during commit: " + request.orderId()));

        LocalDateTime now = LocalDateTime.now(IST).withNano(0);
        String refundId = "REF-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();

        Refund refund = Refund.builder()
                .id(refundId)
                .order(lockedOrder)
                .amount(eligibility.refundableAmount())
                .merchandiseAmount(eligibility.merchandiseRefund())
                .shippingAmount(eligibility.shippingRefund())
                .reason(eligibility.reason())
                .idempotencyKey(idempotencyKey)
                .createdAt(now)
                .build();

        Refund saved = refundRepository.saveAndFlush(refund);

        BigDecimal totalRefunded = refundRepository.getTotalRefunded(lockedOrder.getId());
        if (totalRefunded.compareTo(lockedOrder.getPaidAmount()) >= 0
                || eligibility.restockingFee().signum() > 0
                && eligibility.merchandiseRefund().add(eligibility.restockingFee()).add(eligibility.previouslyRefunded())
                .compareTo(lockedOrder.getPaidAmount().subtract(lockedOrder.getShippingFee())) >= 0) {
            lockedOrder.setStatus(OrderStatus.REFUNDED);
        } else if (totalRefunded.signum() > 0) {
            lockedOrder.setStatus(OrderStatus.PARTIALLY_REFUNDED);
        }
        orderRepository.saveAndFlush(lockedOrder);
        return saved;
    }

    private void updateProposalOutcome(
            String proposalId,
            ProposalStatus status,
            String refundId,
            String message
    ) {
        requiresNewTx.executeWithoutResult(tx -> {
            proposalRepository.findById(proposalId).ifPresent(p -> {
                p.setStatus(status);
                if (refundId != null) {
                    p.setExecutedRefundId(refundId);
                }
                p.setResultMessage(message);
                p.setUpdatedAt(LocalDateTime.now(IST).withNano(0));
                proposalRepository.save(p);
            });
        });
    }

    private RefundExecutionResponse failedResponse(
            RefundExecutionRequest request,
            String idempotencyKey,
            String message,
            List<ExecutionStep> trace,
            int attempts,
            int retries
    ) {
        return new RefundExecutionResponse(
                ExecutionStatus.FAILED_ESCALATED,
                message,
                request.proposalId(), request.orderId(), null, idempotencyKey,
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, null,
                false, false, false, attempts, retries,
                List.of("[SUP-01:S4]"),
                trace
        );
    }

    private List<String> formatCitations(List<String> rawCitations) {
        if (rawCitations == null) {
            return List.of();
        }
        return rawCitations.stream()
                .map(c -> c.startsWith("[") ? c : c.replace(" Section ", ":S").replaceAll("^(.*)$", "[$1]"))
                .distinct()
                .toList();
    }

    private List<String> parseCitations(String csv) {
        if (csv == null || csv.isBlank()) {
            return List.of();
        }
        return Arrays.stream(csv.split(","))
                .map(String::trim)
                .filter(s -> !s.isBlank())
                .map(c -> c.startsWith("[") ? c : c.replace(" Section ", ":S").replaceAll("^(.*)$", "[$1]"))
                .toList();
    }

    private long elapsed(long startMs) {
        return Math.max(0L, System.currentTimeMillis() - startMs);
    }

    private void sleepQuietly(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private record ValidationOutcome(
            EligibilityResponse eligibility,
            List<String> citations,
            String stepStatus,
            RefundExecutionResponse earlyResponse
    ) {
        static ValidationOutcome error(String stepStatus, RefundExecutionResponse response) {
            return new ValidationOutcome(null, List.of(), stepStatus, response);
        }
    }

    private record ShipmentCancelSnapshot(
            String shipmentId,
            ShipmentStatus previousShipmentStatus,
            LocalDateTime previousCancelledAt,
            OrderStatus previousOrderStatus
    ) {
    }
}
