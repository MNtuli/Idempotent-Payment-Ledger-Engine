package com.system.ledger.transfer;

import com.system.ledger.ledger.TransactionStatus;

import java.time.OffsetDateTime;
import java.util.UUID;

public record TransferResponse(
        UUID transactionId,
        String reference,
        TransactionStatus status,
        OffsetDateTime createdAt
) {}