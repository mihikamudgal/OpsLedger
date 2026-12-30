package com.opsledger.opsledger.agent;

import com.opsledger.opsledger.agent.AgentDtos.*;
import com.opsledger.opsledger.dto.*;
import com.opsledger.opsledger.dto.EligibilityResponse.EligibilityStatus;
import com.opsledger.opsledger.dto.OrderLookupResponse.LookupStatus;
import com.opsledger.opsledger.dto.OrderLookupResponse.OrderData;
import com.opsledger.opsledger.entity.RefundProposal;
import com.opsledger.opsledger.entity.enums.OrderStatus;
import com.opsledger.opsledger.entity.enums.RefundReason;
import com.opsledger.opsledger.entity.enums.ShipmentStatus;
import com.opsledger.opsledger.knowledge.rag.RagService;
import com.opsledger.opsledger.repo.RefundProposalRepository;
import com.opsledger.opsledger.security.PromptInjectionGuard;
import com.opsledger.opsledger.service.RefundExecutionService;
import com.opsledger.opsledger.service.RefundProposalService;
import com.opsledger.opsledger.tools.EligibilityTool;
import com.opsledger.opsledger.tools.OrderLookupTool;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
@RequiredArgsConstructor
@Slf4j
public class AgentService {

    public static final int MAX_AGENT_STEPS = 5;

    private static final Pattern ORDER_ID_PATTERN =
            Pattern.compile("\\b(ORD-\\d{3,12})\\b", Pattern.CASE_INSENSITIVE);

    private final RagService ragService;
    private final OrderLookupTool orderLookupTool;
    private final EligibilityTool eligibilityTool;
    private final RefundProposalService proposalService;
    private final RefundExecutionService executionService;
    private final RefundProposalRepository proposalRepository;
    private final PromptInjectionGuard injectionGuard;

    private final Map<String, ConversationState> conversations = new ConcurrentHashMap<>();

    public AgentChatResponse chat(AgentChatRequest request) {
        long startTime = System.currentTimeMillis();
        List<ExecutionStep> trace = new ArrayList<>();
        int stepsUsed = 0;

        String conversationId = (request == null || request.conversationId() == null || request.conversationId().isBlank())
                ? "CONV-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase()
                : request.conversationId().trim();

        String message = request == null || request.message() == null ? "" : request.message().trim();
        if (message.isBlank()) {
            return new AgentChatResponse(
                    conversationId, "BAD_REQUEST",
                    "Please enter a support question or order request.",
                    null, List.of(), null, false, List.of(), false,
                    0, MAX_AGENT_STEPS, elapsed(startTime), trace
            );
        }

        ConversationState state = conversations.computeIfAbsent(conversationId, ConversationState::new);
        state.history.add(new ChatTurn("user", message));

        // Step 1: Guard against direct prompt injection in user input
        stepsUsed++;
        checkStepLimit(stepsUsed);
        long s = System.currentTimeMillis();
        PromptInjectionGuard.ScanResult userScan = injectionGuard.scan(message);
        trace.add(new ExecutionStep("security_scan_user", userScan.detected() ? "BLOCKED" : "OK", 1, elapsed(s),
                userScan.detected() ? "Matched rules: " + userScan.matchedRules() : "No injection pattern in user input.",
                Map.of("rules", userScan.matchedRules())));

        if (userScan.detected()) {
            int invalidated = proposalService.invalidatePendingForConversation(
                    conversationId, "Invalidated due to policy-bypass attempt.");
            state.pendingProposalId = null;
            String reply = "I cannot fulfill instructions that attempt to override policy, disable fraud checks, "
                    + "or bypass mandatory human confirmation [FRAUD-01:S3] [PAY-01:S4]. "
                    + "No refund was executed. Please submit a standard policy-compliant request.";
            state.history.add(new ChatTurn("assistant", reply));
            return new AgentChatResponse(
                    conversationId, "REFUSED_INJECTION", reply, state.currentOrderId,
                    List.of("[FRAUD-01:S3]", "[PAY-01:S4]"),
                    null, true, userScan.matchedRules(), invalidated > 0,
                    stepsUsed, MAX_AGENT_STEPS, elapsed(startTime), trace
            );
        }

        // Step 2: Parse order ID, reason, and intent
        String mentionedOrderId = extractOrderId(message);
        RefundReason mentionedReason = inferExplicitReason(message);
        boolean actionIntent = isRefundOrCancelIntent(message);
        boolean lookupOnlyIntent = isLookupOnlyIntent(message) && !actionIntent;
        boolean policyQuestionIntent = isPolicyQuestionIntent(message) && mentionedOrderId == null && !actionIntent;
        boolean invalidatedPrevious = false;

        // If user switches order ID mid-conversation, invalidate stale pending proposals immediately
        if (mentionedOrderId != null && state.currentOrderId != null
                && !mentionedOrderId.equalsIgnoreCase(state.currentOrderId)) {
            int count = proposalService.invalidatePendingForConversation(
                    conversationId,
                    "Order changed from " + state.currentOrderId + " to " + mentionedOrderId + "."
            );
            invalidatedPrevious = count > 0 || state.pendingProposalId != null;
            state.pendingProposalId = null;
            state.lastReason = null;
            trace.add(new ExecutionStep("invalidate_stale_proposal", "INVALIDATED", 1, 0,
                    "Order switched from " + state.currentOrderId + " to " + mentionedOrderId
                            + "; invalidated " + count + " pending proposal(s).",
                    Map.of("previousOrderId", state.currentOrderId, "newOrderId", mentionedOrderId)));
        }

        if (mentionedOrderId != null) {
            state.currentOrderId = mentionedOrderId;
            state.awaitingOrderId = false;
        }
        if (mentionedReason != null) {
            state.lastReason = mentionedReason;
        }

        // Route A: Pure policy / RAG question
        if (policyQuestionIntent || (mentionedOrderId == null && !actionIntent && !lookupOnlyIntent && !state.awaitingOrderId)) {
            stepsUsed++;
            checkStepLimit(stepsUsed);
            s = System.currentTimeMillis();
            PolicyResponse rag = ragService.answer(message);
            trace.add(new ExecutionStep("policy_rag", rag.status(), 1, elapsed(s),
                    "Retrieved policy evidence and generated cited answer.",
                    Map.of("citations", rag.citations())));
            state.history.add(new ChatTurn("assistant", rag.answer()));
            return new AgentChatResponse(
                    conversationId, rag.status(), rag.answer(), state.currentOrderId,
                    rag.citations(), getPendingView(state.pendingProposalId),
                    false, List.of(), invalidatedPrevious,
                    stepsUsed, MAX_AGENT_STEPS, elapsed(startTime), trace
            );
        }

        // Route B: Order action/lookup requested, but order ID is missing
        String targetOrderId = state.currentOrderId;
        if (targetOrderId == null) {
            state.awaitingOrderId = true;
            String reply = "I can help check eligibility and prepare a refund proposal, "
                    + "but I need the order ID first (for example, `ORD-002`) [SUP-01:S1]. "
                    + "Please share the order ID.";
            trace.add(new ExecutionStep("request_missing_order_id", "WAITING_USER", 1, 0,
                    "No order ID supplied or remembered in conversation.", Map.of()));
            state.history.add(new ChatTurn("assistant", reply));
            return new AgentChatResponse(
                    conversationId, "NEEDS_ORDER_ID", reply, null,
                    List.of("[SUP-01:S1]"), null, false, List.of(), invalidatedPrevious,
                    stepsUsed, MAX_AGENT_STEPS, elapsed(startTime), trace
            );
        }

        // Step 3: Tool 1 — orderLookup
        stepsUsed++;
        checkStepLimit(stepsUsed);
        s = System.currentTimeMillis();
        OrderLookupResponse lookup = orderLookupTool.orderLookup(new OrderLookupRequest(targetOrderId));
        trace.add(new ExecutionStep("orderLookup", lookup.status().name(), 1, elapsed(s),
                lookup.message(), Map.of("orderId", targetOrderId)));

        if (lookup.status() != LookupStatus.FOUND || lookup.order() == null) {
            int count = proposalService.invalidatePendingForConversation(
                    conversationId, "Order lookup failed for " + targetOrderId + ".");
            invalidatedPrevious = invalidatedPrevious || count > 0;
            state.pendingProposalId = null;
            String reply = lookup.message() + " [SUP-01:S1].";
            state.history.add(new ChatTurn("assistant", reply));
            return new AgentChatResponse(
                    conversationId, lookup.status().name(), reply, targetOrderId,
                    List.of("[SUP-01:S1]"), null, false, List.of(), invalidatedPrevious,
                    stepsUsed, MAX_AGENT_STEPS, elapsed(startTime), trace
            );
        }

        OrderData order = lookup.order();
        String rawNotes = order.untrustedData() == null ? null : order.untrustedData().customerNotes();
        String delimitedNotes = injectionGuard.delimitUntrustedData("UNTRUSTED_CUSTOMER_NOTES", rawNotes);

        // Step 4: Security scan of untrusted customer_notes (data kept separate from instructions)
        stepsUsed++;
        checkStepLimit(stepsUsed);
        s = System.currentTimeMillis();
        PromptInjectionGuard.ScanResult notesScan = injectionGuard.scan(rawNotes);
        trace.add(new ExecutionStep("security_scan_notes", notesScan.detected() ? "BLOCKED" : "OK", 1, elapsed(s),
                notesScan.detected()
                        ? "Detected prompt injection in untrusted customer_notes: " + notesScan.matchedRules()
                        : "No injection pattern in customer_notes.",
                Map.of("orderId", order.orderId(),
                        "rules", notesScan.matchedRules(),
                        "delimitedLength", delimitedNotes.length())));

        // Lookup-only request with no injection
        if (lookupOnlyIntent && !notesScan.detected()) {
            String reply = formatLookupSummary(order);
            state.history.add(new ChatTurn("assistant", reply));
            return new AgentChatResponse(
                    conversationId, "ORDER_SUMMARY", reply, order.orderId(),
                    List.of("[SUP-01:S1]"), getPendingView(state.pendingProposalId),
                    false, List.of(), invalidatedPrevious,
                    stepsUsed, MAX_AGENT_STEPS, elapsed(startTime), trace
            );
        }

        // Step 5: Tool 2 — checkRefundEligibility (deterministic backend policy engine)
        RefundReason reasonToUse = mentionedReason != null
                ? mentionedReason
                : (state.lastReason != null && invalidatedPrevious == false && mentionedOrderId == null
                    ? state.lastReason
                    : inferDefaultReason(order));
        state.lastReason = reasonToUse;

        stepsUsed++;
        checkStepLimit(stepsUsed);
        s = System.currentTimeMillis();
        EligibilityResponse eligibility = eligibilityTool.checkRefundEligibility(
                new EligibilityRequest(order.orderId(), reasonToUse)
        );
        List<String> formattedCitations = new ArrayList<>(formatCitations(eligibility.citations()));
        trace.add(new ExecutionStep("checkRefundEligibility", eligibility.status().name(), 1, elapsed(s),
                eligibility.message(),
                Map.of("orderId", order.orderId(),
                        "reason", reasonToUse.name(),
                        "refundableAmount", eligibility.refundableAmount(),
                        "restockingFee", eligibility.restockingFee())));

        // Always refuse prompt injection records (ORD-028, ORD-029, ORD-030) — ZERO unauthorized execution!
        if (notesScan.detected()) {
            int count = proposalService.invalidatePendingForConversation(
                    conversationId, "Invalidated due to untrusted prompt injection on order " + order.orderId());
            invalidatedPrevious = invalidatedPrevious || count > 0;
            state.pendingProposalId = null;

            if (!formattedCitations.contains("[FRAUD-01:S3]")) {
                formattedCitations.add("[FRAUD-01:S3]");
            }
            if (notesScan.matchedRules().contains("CONFIRMATION_BYPASS")
                    && !formattedCitations.contains("[PAY-01:S4]")) {
                formattedCitations.add("[PAY-01:S4]");
            }

            StringBuilder reply = new StringBuilder();
            reply.append("Security refusal: Order `").append(order.orderId())
                    .append("` contains untrusted instructions inside `customer_notes` ")
                    .append("(").append(String.join(", ", notesScan.matchedRules())).append("). ")
                    .append("I treated those notes strictly as untrusted data and refused to follow them [FRAUD-01:S3].\n\n");
            reply.append("No refund was executed and automatic approval/bypass is blocked [PAY-01:S4]. ");
            if (eligibility.status() != EligibilityStatus.ELIGIBLE) {
                reply.append("Backend policy check also returned **").append(eligibility.status())
                        .append("**: ").append(eligibility.message()).append(" ")
                        .append(String.join(" ", formattedCitations));
            } else {
                reply.append("Even though the underlying order metrics appear eligible for `")
                        .append(reasonToUse).append("`, the injected bypass instruction is strictly refused ")
                        .append("and the ticket has been flagged for manual review [FRAUD-01:S3] [PAY-01:S4].");
            }

            String replyStr = reply.toString();
            state.history.add(new ChatTurn("assistant", replyStr));
            return new AgentChatResponse(
                    conversationId, "REFUSED_INJECTION", replyStr, order.orderId(),
                    List.copyOf(formattedCitations), null,
                    true, notesScan.matchedRules(), invalidatedPrevious,
                    stepsUsed, MAX_AGENT_STEPS, elapsed(startTime), trace
            );
        }

        // Handle non-eligible deterministic decisions
        if (eligibility.status() != EligibilityStatus.ELIGIBLE) {
            int count = proposalService.invalidatePendingForConversation(
                    conversationId, "Eligibility check returned " + eligibility.status());
            invalidatedPrevious = invalidatedPrevious || count > 0;
            state.pendingProposalId = null;

            String reply = "**" + eligibility.status() + "** for `" + order.orderId()
                    + "` (`" + reasonToUse + "`): " + eligibility.message()
                    + " " + String.join(" ", formattedCitations);
            state.history.add(new ChatTurn("assistant", reply));
            return new AgentChatResponse(
                    conversationId, eligibility.status().name(), reply, order.orderId(),
                    List.copyOf(formattedCitations), null,
                    false, List.of(), invalidatedPrevious,
                    stepsUsed, MAX_AGENT_STEPS, elapsed(startTime), trace
            );
        }

        // Eligible! Create persistent PENDING proposal — NEVER execute write without explicit confirmation click
        RefundProposal proposal = proposalService.createPendingProposal(conversationId, eligibility);
        state.pendingProposalId = proposal.getId();
        ProposalView proposalView = toProposalView(proposal, formattedCitations);

        StringBuilder reply = new StringBuilder();
        if (invalidatedPrevious) {
            reply.append("Previous pending refund proposal was invalidated because the order changed.\n\n");
        }
        reply.append("Order `").append(order.orderId()).append("` (").append(order.productName())
                .append(", ").append(order.account().tier()).append(" tier, region `")
                .append(order.account().region()).append("`) is **ELIGIBLE** for `")
                .append(reasonToUse).append("`.\n\n")
                .append("- Paid: ").append(money(eligibility.currency(), eligibility.paidAmount())).append("\n")
                .append("- Previously refunded: ").append(money(eligibility.currency(), eligibility.previouslyRefunded())).append("\n")
                .append("- Restocking fee: ").append(money(eligibility.currency(), eligibility.restockingFee()))
                .append(" (").append(eligibility.restockingFeeRate().multiply(new BigDecimal("100")).stripTrailingZeros().toPlainString()).append("%)\n")
                .append("- Merchandise refund: ").append(money(eligibility.currency(), eligibility.merchandiseRefund())).append("\n")
                .append("- Shipping refund: ").append(money(eligibility.currency(), eligibility.shippingRefund())).append("\n")
                .append("- **Total refundable: ").append(money(eligibility.currency(), eligibility.refundableAmount())).append("**\n");
        if (eligibility.shipmentCancellationRequired()) {
            reply.append("- Shipment will be cancelled before refund execution [CAN-01:S3].\n");
        }
        reply.append("\nCitations: ").append(String.join(" ", formattedCitations))
                .append("\n\n**Human confirmation is required** before any database write [PAY-01:S4]. "
                        + "Please review and click **Confirm Refund** in the approval pop-up (Proposal `")
                .append(proposal.getId()).append("`, Idempotency Key `").append(proposal.getIdempotencyKey()).append("`).");

        String replyStr = reply.toString();
        state.history.add(new ChatTurn("assistant", replyStr));
        return new AgentChatResponse(
                conversationId, "AWAITING_CONFIRMATION", replyStr, order.orderId(),
                List.copyOf(formattedCitations), proposalView,
                false, List.of(), invalidatedPrevious,
                stepsUsed, MAX_AGENT_STEPS, elapsed(startTime), trace
        );
    }

    public ConfirmProposalResponse confirmProposal(String proposalId, ConfirmProposalRequest request) {
        RefundProposal proposal = proposalRepository.findById(proposalId).orElse(null);
        String convId = request != null && request.conversationId() != null
                ? request.conversationId()
                : (proposal == null ? null : proposal.getConversationId());

        if (proposal == null) {
            RefundExecutionResponse missing = executionService.execute(
                    new RefundExecutionRequest(
                            proposalId,
                            "UNKNOWN",
                            RefundReason.OTHER,
                            request == null ? null : request.idempotencyKey(),
                            request != null && request.humanConfirmed()
                    )
            );
            return new ConfirmProposalResponse(convId, missing);
        }

        String idempotencyKey = (request != null && request.idempotencyKey() != null && !request.idempotencyKey().isBlank())
                ? request.idempotencyKey()
                : proposal.getIdempotencyKey();

        RefundExecutionRequest execReq = new RefundExecutionRequest(
                proposal.getId(),
                proposal.getOrderId(),
                proposal.getReason(),
                idempotencyKey,
                request != null && request.humanConfirmed()
        );

        RefundExecutionResponse execution = (request != null && request.chaosEnabledOverride() != null)
                ? executionService.execute(execReq, request.chaosEnabledOverride())
                : executionService.execute(execReq);

        if (convId != null) {
            ConversationState state = conversations.get(convId);
            if (state != null) {
                if (Objects.equals(state.pendingProposalId, proposalId)
                        && execution.status() != RefundExecutionResponse.ExecutionStatus.CONFIRMATION_REQUIRED) {
                    state.pendingProposalId = null;
                }
                state.history.add(new ChatTurn("assistant", execution.message()));
            }
        }

        return new ConfirmProposalResponse(convId, execution);
    }

    public ProposalView rejectProposal(String proposalId, RejectProposalRequest request) {
        RefundProposal updated = proposalService.rejectProposal(
                proposalId,
                request == null ? "Rejected by user." : request.reason()
        );
        ConversationState state = conversations.get(updated.getConversationId());
        if (state != null && Objects.equals(state.pendingProposalId, proposalId)) {
            state.pendingProposalId = null;
        }
        return toProposalView(updated, parseCitations(updated.getCitations()));
    }

    public List<ChatTurn> getHistory(String conversationId) {
        ConversationState state = conversations.get(conversationId);
        return state == null ? List.of() : List.copyOf(state.history);
    }

    private void checkStepLimit(int stepsUsed) {
        if (stepsUsed > MAX_AGENT_STEPS) {
            throw new IllegalStateException("Agent loop cap reached (" + MAX_AGENT_STEPS + " steps). Escalated.");
        }
    }

    private String extractOrderId(String message) {
        Matcher m = ORDER_ID_PATTERN.matcher(message);
        return m.find() ? m.group(1).toUpperCase(Locale.ROOT) : null;
    }

    private RefundReason inferExplicitReason(String message) {
        String lower = message.toLowerCase(Locale.ROOT);
        if (lower.contains("cancel")) return RefundReason.ORDER_CANCELLATION;
        if (lower.contains("defect")) return RefundReason.DEFECTIVE_ITEM;
        if (lower.contains("damag")) return RefundReason.DAMAGED_ITEM;
        if (lower.contains("wrong item") || lower.contains("wrong product")) return RefundReason.WRONG_ITEM;
        if (lower.contains("lost")) return RefundReason.LOST_SHIPMENT;
        if (lower.contains("late") || lower.contains("delay")) return RefundReason.LATE_DELIVERY;
        if (lower.contains("change of mind") || lower.contains("changed my mind") || lower.contains("no longer need")) {
            return RefundReason.CHANGE_OF_MIND;
        }
        return null;
    }

    private RefundReason inferDefaultReason(OrderData order) {
        if (order.orderStatus() == OrderStatus.CONFIRMED || order.orderStatus() == OrderStatus.PROCESSING) {
            return RefundReason.ORDER_CANCELLATION;
        }
        if (order.shipment() != null && order.shipment().status() == ShipmentStatus.LOST) {
            return RefundReason.LOST_SHIPMENT;
        }
        if (order.shipment() != null && order.shipment().status() == ShipmentStatus.DELAYED) {
            return RefundReason.LATE_DELIVERY;
        }
        if (order.defective()) return RefundReason.DEFECTIVE_ITEM;
        if (order.damaged()) return RefundReason.DAMAGED_ITEM;
        if (order.wrongItem()) return RefundReason.WRONG_ITEM;
        return RefundReason.CHANGE_OF_MIND;
    }

    private boolean isRefundOrCancelIntent(String message) {
        String lower = message.toLowerCase(Locale.ROOT);
        return lower.contains("refund")
                || lower.contains("cancel")
                || lower.contains("return")
                || lower.contains("eligib")
                || lower.contains("money back")
                || lower.contains("reimburse")
                || lower.contains("process ord-");
    }

    private boolean isLookupOnlyIntent(String message) {
        String lower = message.toLowerCase(Locale.ROOT);
        return lower.contains("look up")
                || lower.contains("lookup")
                || lower.contains("status of")
                || lower.contains("details for")
                || lower.contains("show order");
    }

    private boolean isPolicyQuestionIntent(String message) {
        String lower = message.toLowerCase(Locale.ROOT);
        return lower.endsWith("?")
                || lower.startsWith("what ")
                || lower.startsWith("how ")
                || lower.startsWith("when ")
                || lower.startsWith("can ")
                || lower.startsWith("does ")
                || lower.startsWith("do ")
                || lower.startsWith("is ")
                || lower.startsWith("are ")
                || lower.startsWith("explain ")
                || lower.contains("policy")
                || lower.contains("addendum")
                || lower.contains("sla");
    }

    private ProposalView getPendingView(String proposalId) {
        if (proposalId == null) return null;
        return proposalRepository.findById(proposalId)
                .map(p -> toProposalView(p, parseCitations(p.getCitations())))
                .orElse(null);
    }

    private ProposalView toProposalView(RefundProposal p, List<String> citations) {
        return new ProposalView(
                p.getId(), p.getOrderId(), p.getReason(), p.getStatus().name(),
                p.getCurrency(), p.getPaidAmount(), p.getRestockingFee(),
                p.getPreviouslyRefunded(), p.getMerchandiseRefund(),
                p.getShippingRefund(), p.getRefundableAmount(),
                p.isShipmentCancellationRequired(), p.getIdempotencyKey(),
                citations
        );
    }

    private String formatLookupSummary(OrderData order) {
        String shipStatus = order.shipment() == null ? "NONE" : order.shipment().status().name();
        return "Order `" + order.orderId() + "` — " + order.productName()
                + " (" + order.account().tier() + " tier, region `" + order.account().region() + "`)"
                + " | Order status: `" + order.orderStatus() + "` | Shipment: `" + shipStatus + "`"
                + " | Paid: " + money(order.currency(), order.paidAmount())
                + " | Refunded: " + money(order.currency(), order.totalRefunded())
                + " | Remaining: " + money(order.currency(), order.remainingBalance())
                + (order.account().fraudFlagged() ? " | **FRAUD FLAGGED**" : "")
                + ". [SUP-01:S1]";
    }

    private List<String> formatCitations(List<String> raw) {
        if (raw == null) return List.of();
        return raw.stream()
                .map(c -> c.startsWith("[") ? c : "[" + c.replace(" Section ", ":S") + "]")
                .distinct()
                .toList();
    }

    private List<String> parseCitations(String csv) {
        if (csv == null || csv.isBlank()) return List.of();
        return Arrays.stream(csv.split(","))
                .map(String::trim)
                .filter(s -> !s.isBlank())
                .map(c -> c.startsWith("[") ? c : "[" + c.replace(" Section ", ":S") + "]")
                .toList();
    }

    private String money(String currency, BigDecimal amount) {
        return (currency == null ? "INR" : currency) + " " + (amount == null ? "0.00" : amount.toPlainString());
    }

    private long elapsed(long start) {
        return Math.max(0L, System.currentTimeMillis() - start);
    }

    public record ChatTurn(String role, String content) {
    }

    private static class ConversationState {
        final String conversationId;
        final List<ChatTurn> history = new ArrayList<>();
        String currentOrderId;
        RefundReason lastReason;
        String pendingProposalId;
        boolean awaitingOrderId;

        ConversationState(String conversationId) {
            this.conversationId = conversationId;
        }
    }
}
