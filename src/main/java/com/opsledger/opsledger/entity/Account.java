package com.opsledger.opsledger.entity;


import com.opsledger.opsledger.entity.enums.AccountTier;
import jakarta.persistence.*;
import lombok.*;

@Entity
@Table(name = "accounts")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Account {

    @Id
    @Column(length = 30)
    private String id;

    @Column(nullable = false)
    private String customerName;

    @Column(nullable = false, unique = true)
    private String email;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private AccountTier tier;

    @Column(nullable = false)
    private String region;

    @Column(nullable = false)
    private boolean fraudFlagged;
}
