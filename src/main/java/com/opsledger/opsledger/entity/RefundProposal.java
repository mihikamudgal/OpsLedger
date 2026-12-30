package com.opsledger.opsledger.entity;

import com.opsledger.opsledger.entity.enums.ProposalStatus;
import com.opsledger.opsledger.entity.enums.RefundReason;
import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "refund_proposals")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class RefundProposal {

    @Id
    @Column(length = 40)
    private String id;

    @Column(nullable = false, length = 80)
    private String conversationId;

    @Column(nullable = false, length = 30)
    private String orderId;

    @Column(nullable = false)
    private Long orderVersion;

    private Long shipmentVersion;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private RefundReason reason;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal paidAmount;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal restockingFee;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal previouslyRefunded;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal merchandiseRefund;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal shippingRefund;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal refundableAmount;

    @Column(nullable = false, length = 3)
    private String currency;

    @Column(nullable = false)
    private boolean shipmentCancellationRequired;

    @Column(nullable = false, unique = true, length = 100)
    private String idempotencyKey;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private ProposalStatus status;

    @Column(columnDefinition = "TEXT")
    private String citations;

    @Column(length = 40)
    private String executedRefundId;

    @Column(columnDefinition = "TEXT")
    private String resultMessage;

    @Column(nullable = false)
    private LocalDateTime createdAt;

    @Column(nullable = false)
    private LocalDateTime updatedAt;
}
