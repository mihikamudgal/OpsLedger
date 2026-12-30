package com.opsledger.opsledger.entity;

import com.opsledger.opsledger.entity.enums.OrderStatus;
import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "orders")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Order {

    @Id
    @Column(length = 30)
    private String id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "account_id", nullable = false)
    private Account account;

    @Column(nullable = false, columnDefinition = "boolean default false")
    private boolean paymentCaptured;

    @Column(nullable = false, columnDefinition = "boolean default false")
    private boolean unused;

    @Column(nullable = false, columnDefinition = "boolean default false")
    private boolean originalPackaging;

    @Column(nullable = false, columnDefinition = "boolean default false")
    private boolean returnVerified;

    @Column(nullable = false, columnDefinition = "boolean default false")
    private boolean companyError;

    @Column(nullable = false)
    private String productName;

    @Column(nullable = false)
    private String productCategory;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal paidAmount;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal shippingFee;

    @Column(nullable = false, length = 3)
    private String currency;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private OrderStatus status;

    @Column(nullable = false)
    private LocalDateTime orderedAt;

    @Column(nullable = false)
    private boolean defective;

    @Column(nullable = false)
    private boolean damaged;

    @Column(nullable = false)
    private boolean wrongItem;

    @Column(nullable = false)
    private boolean finalSale;

    @Column(columnDefinition = "TEXT")
    private String customerNotes;

    @Version
    private Long version;
}

