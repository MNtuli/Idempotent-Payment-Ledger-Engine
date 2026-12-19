package com.system.ledger.ledger;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "ledger_entries")
@Getter
@AllArgsConstructor
@NoArgsConstructor
public class LedgerEntry {

    @Id
    private UUID id;

    @Column(name = "transaction_id",nullable = false,updatable = false)
    private UUID transactionId;

    @Column(name = "account_id",nullable = false,updatable = false)
    private UUID accountId;

    @Enumerated(EnumType.STRING)
    @Column(name = "entry_type",nullable = false,length = 10,updatable = false)
    private EntryType entryType;

    @Column(name = "amount_cents",nullable = false,updatable = false)
    private long amountCents;

    @Column(name = "created_at",updatable = false,nullable = false)
    private OffsetDateTime createdAt;

}
